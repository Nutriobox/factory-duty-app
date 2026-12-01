package com.nutriobox.dutyallocation.data.stock

import com.nutriobox.dutyallocation.data.auth.SupabaseConfig
import com.nutriobox.dutyallocation.data.remote.SupabaseRest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * In-memory Stock Issue store. Self-contained (seed data, no backend) so the module is
 * usable on-device immediately — the clearly-marked seam where a real PACT pending-PMR /
 * batch feed + a posting worker would plug in later.
 */
class StockRepository {

    private val day = StockCore.today()

    private val pmrs = StockSeed.pmrs(day).toMutableList()
    private val lots = StockSeed.batchCodes(day).toMutableList()
    private val wip = StockSeed.wipBatches(day).toMutableList()
    private val entries = mutableListOf<StockEntry>()
    private var challanSeq = 5000

    private val _config = MutableStateFlow(ValidationConfig())
    val config: StateFlow<ValidationConfig> = _config

    fun setConfig(cfg: ValidationConfig) { _config.value = cfg }

    /**
     * Pending PMRs for a production date, from the PACT **Process Flow Report** synced into
     * Supabase (table `stock_pending_pmr`) when configured; otherwise the local seed. Posted
     * issues are filtered out. See supabase/stock-process-flow.sql for the sync target shape.
     */
    suspend fun pendingPmrs(date: String): List<StockPmr> = withContext(Dispatchers.IO) {
        val fetched = if (SupabaseConfig.isConfigured) runCatching { fetchProcessFlow(date) }.getOrNull() else null
        val base = fetched ?: pmrs.filter { it.productionDate == date }
        val done = entries.filter { it.kind == StockEntryKind.ISSUE }.map { "${it.bomCode}:${it.batchNo}" }.toSet()
        base.filter { "${it.bomCode}:${it.batchNo}" !in done }
    }

    /** Dates that have pending PMRs locally (used to seed the date picker in offline mode). */
    fun seededDates(): List<String> = pmrs.map { it.productionDate }.distinct().sortedDescending()

    private fun fetchProcessFlow(date: String): List<StockPmr> {
        val path = "stock_pending_pmr?production_date=eq.$date&order=job_name,batch_no" +
            "&select=pmr_no,job_name,bom_code,bom_name,batch_no,production_date,items"
        val arr = JSONArray(SupabaseRest.get(path))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val items = o.optJSONArray("items") ?: JSONArray()
            StockPmr(
                pmrNo = o.optString("pmr_no"),
                jobName = o.optString("job_name"),
                bomCode = o.optString("bom_code"),
                bomName = o.optString("bom_name"),
                batchNo = o.optInt("batch_no"),
                productionDate = o.optString("production_date"),
                items = (0 until items.length()).map { j ->
                    val it = items.getJSONObject(j)
                    StockPmrItem(
                        it.optString("materialCode"), it.optString("materialName"),
                        it.optString("uom", "KG"), it.optDouble("pmrQty", 0.0), it.optDouble("issuedQty", 0.0),
                    )
                },
            )
        }
    }

    fun batchCodesFor(material: String): List<BatchCode> =
        lots.filter { it.materialCode == material && it.availableQty > 0 }

    fun pendingWip(): List<WipBatch> {
        val done = entries.filter { it.kind == StockEntryKind.WIP }.map { "${it.bomCode}:${it.batchNo}" }.toSet()
        return wip.filter { "${it.bomCode}:${it.batchNo}" !in done }
    }

    fun reportFor(date: String): List<StockEntry> = entries.filter { it.date == date }

    fun reportDates(): List<String> = entries.map { it.date }.distinct().sortedDescending()

    fun post(
        kind: StockEntryKind,
        bomCode: String,
        batchNo: Int,
        jobName: String,
        date: String,
        pmrNo: String? = null,
        lines: List<StockEntryLine> = emptyList(),
        idealWipQty: Double? = null,
        punchedQty: Double? = null,
        createdBy: String = "unknown",
    ): StockEntry {
        val challanNo = StockCore.formatChallanNo(++challanSeq, date)
        val entry = StockEntry(
            id = "${System.currentTimeMillis()}-$challanSeq",
            kind = kind, challanNo = challanNo, date = date, jobName = jobName,
            bomCode = bomCode, batchNo = batchNo, pmrNo = pmrNo, lines = lines,
            idealWipQty = idealWipQty, punchedQty = punchedQty, createdBy = createdBy,
        )
        entries.removeAll { it.kind == kind && it.bomCode == bomCode && it.batchNo == batchNo }
        entries.add(entry)
        // Decrement issued lot quantities.
        for (l in lines) {
            val idx = lots.indexOfFirst { it.batchCode == l.batchCode }
            if (idx >= 0) {
                val cur = lots[idx]
                lots[idx] = cur.copy(availableQty = maxOf(0.0, Math.round((cur.availableQty - l.qty) * 1000.0) / 1000.0))
            }
        }
        return entry
    }
}
