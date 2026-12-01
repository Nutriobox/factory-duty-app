package com.nutriobox.dutyallocation.data.stock

import java.time.LocalDate

/** Pure Stock Issue logic, ported from app/src/stock-core.ts (kept behaviour-identical). */
object StockCore {

    const val EXPIRY_MARGIN_DAYS = 1

    val DEFAULT_CONFIG = ValidationConfig()

    private fun r3(x: Double): Double = Math.round(x * 1000.0) / 1000.0

    fun today(): String = LocalDate.now().toString()

    fun addDays(iso: String, d: Int): String = LocalDate.parse(iso).plusDays(d.toLong()).toString()

    fun isNearExpiry(expiry: String, todayIso: String, days: Int): Boolean {
        if (expiry.isBlank()) return false
        return expiry < addDays(todayIso, days)
    }

    fun effectiveRules(cfg: ValidationConfig) = EffectiveRules(
        fifo = cfg.masterOn && cfg.enforceFifo,
        nearExpiry = cfg.masterOn && cfg.blockNearExpiry,
        days = maxOf(0, cfg.nearExpiryDays),
    )

    private fun scannedFor(scans: List<ScanEntry>, materialCode: String): Double =
        scans.filter { it.materialCode == materialCode }.sumOf { it.qty }

    private fun lastScanFor(scans: List<ScanEntry>, materialCode: String): Long =
        scans.filter { it.materialCode == materialCode }.maxOfOrNull { it.at } ?: 0L

    fun issueLineViews(items: List<StockPmrItem>, scans: List<ScanEntry>): List<IssueLineView> =
        items.map { it ->
            val scanned = r3(it.issuedQty + scannedFor(scans, it.materialCode))
            IssueLineView(
                materialCode = it.materialCode,
                materialName = it.materialName,
                uom = it.uom,
                pmrQty = it.pmrQty,
                scannedQty = scanned,
                pendingQty = r3(it.pmrQty - scanned),
                lastScanAt = lastScanFor(scans, it.materialCode),
            )
        }

    /** Pending rows first, most-recently-scanned on top, fully-issued rows at the bottom. */
    fun reorderIssueLines(views: List<IssueLineView>): List<IssueLineView> =
        views.sortedWith(
            compareBy<IssueLineView> { if (it.pendingQty <= 0) 1 else 0 }
                .thenByDescending { it.lastScanAt }
                .thenBy { it.materialName }
        )

    fun canPostIssue(views: List<IssueLineView>): Boolean =
        views.isNotEmpty() && views.all { it.pendingQty <= 0 }

    private fun remainingQty(batch: BatchCode, scans: List<ScanEntry>): Double {
        val used = scans.filter { it.batchCode == batch.batchCode }.sumOf { it.qty }
        return r3(batch.availableQty - used)
    }

    /** Issuable lots for a material, ordered the way the rules want them used (FIFO or FEFO). */
    fun issuableBatches(all: List<BatchCode>, materialCode: String, todayIso: String, cfg: ValidationConfig): List<BatchCode> {
        val eff = effectiveRules(cfg)
        var list = all.filter { it.materialCode == materialCode && it.availableQty > 0 }
        if (eff.nearExpiry) list = list.filter { !isNearExpiry(it.expiry, todayIso, eff.days) }
        return if (eff.fifo)
            list.sortedWith(compareBy({ it.receivedAt }, { it.expiry }))
        else
            list.sortedWith(compareBy({ it.expiry }, { it.receivedAt }))
    }

    /** Under FIFO, the single lot allowed next (earliest with stock left). null if FIFO off. */
    fun nextAllowedBatch(all: List<BatchCode>, materialCode: String, todayIso: String, cfg: ValidationConfig, scans: List<ScanEntry>): String? {
        if (!effectiveRules(cfg).fifo) return null
        return issuableBatches(all, materialCode, todayIso, cfg).firstOrNull { remainingQty(it, scans) > 0 }?.batchCode
    }

    data class Check(val ok: Boolean, val reason: String? = null)

    fun validateIssueScan(batch: BatchCode, all: List<BatchCode>, materialCode: String, todayIso: String, cfg: ValidationConfig, scans: List<ScanEntry>): Check {
        val eff = effectiveRules(cfg)
        if (eff.nearExpiry && isNearExpiry(batch.expiry, todayIso, eff.days))
            return Check(false, "${batch.batchCode} expires ${batch.expiry} — within the ${eff.days}-day limit, so it can't be issued.")
        if (eff.fifo) {
            val allowed = nextAllowedBatch(all, materialCode, todayIso, cfg, scans)
            if (allowed != null && batch.batchCode != allowed)
                return Check(false, "FIFO: issue $allowed first (received earlier).")
        }
        return Check(true)
    }

    fun wipVariance(ideal: Double, punched: Double): Double = r3(punched - ideal)

    fun reportRows(entries: List<StockEntry>, date: String): List<ReportRow> =
        entries.filter { it.date == date }
            .sortedWith(compareBy({ it.jobName }, { it.batchNo }))
            .map { e ->
                val ideal = e.idealWipQty ?: 0.0
                val punched = e.punchedQty ?: if (e.kind == StockEntryKind.ISSUE) e.lines.sumOf { it.qty } else 0.0
                ReportRow(e.jobName, e.batchNo, ideal, punched, r3(ideal - punched), e.challanNo, e.kind)
            }

    /** Fiscal-year challan number like PACT's "26-27/9724". */
    fun formatChallanNo(seq: Int, todayIso: String = today()): String {
        val y = todayIso.substring(0, 4).toInt()
        val m = todayIso.substring(5, 7).toInt()
        val startYear = if (m >= 4) y else y - 1
        val fy = "%02d-%02d".format(startYear % 100, (startYear + 1) % 100)
        return "$fy/%04d".format(seq)
    }
}
