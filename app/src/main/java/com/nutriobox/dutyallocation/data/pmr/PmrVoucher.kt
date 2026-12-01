package com.nutriobox.dutyallocation.data.pmr

import java.time.LocalDate

/** Voucher + BOM math, ported from app/src/voucher.ts and preview.ts (behaviour-identical). */
object PmrVoucher {

    private fun r3(x: Double): Double = Math.round(x * 1000.0) / 1000.0

    fun fmtQty(n: Double): String {
        if (n == Math.floor(n) && !n.isInfinite()) return n.toLong().toString()
        return "%.3f".format(n).trimEnd('0').trimEnd('.')
    }

    private val FACTOR: Map<String, Pair<String, Double>> = mapOf(
        "kg" to ("g" to 1000.0), "kgs" to ("g" to 1000.0), "g" to ("g" to 1.0), "gm" to ("g" to 1.0),
        "gms" to ("g" to 1.0), "grm" to ("g" to 1.0), "gram" to ("g" to 1.0), "grams" to ("g" to 1.0),
        "l" to ("ml" to 1000.0), "ltr" to ("ml" to 1000.0), "litre" to ("ml" to 1000.0), "liter" to ("ml" to 1000.0), "ml" to ("ml" to 1.0),
    )
    private fun dim(u: String): String? = FACTOR[u.lowercase()]?.first

    fun convertQty(qty: Double, from: String, to: String): Double {
        val f = FACTOR[from.lowercase()]; val t = FACTOR[to.lowercase()]
        if (f == null || t == null || f.first != t.first) return qty
        return qty * f.second / t.second
    }

    private data class PackSize(val qty: Double, val base: String)
    private fun packSize(name: String): PackSize? {
        val toks = Regex("([\\d.]+)\\s*(KGS|KG|GMS|GM|GRM|GRAMS?|G|ML|LTR|L)\\b", RegexOption.IGNORE_CASE).findAll(name).toList()
        val t = toks.lastOrNull() ?: return null
        val unitKey = t.groupValues[2].lowercase().replace(Regex("^grams?$"), "g")
        val f = FACTOR[unitKey] ?: return null
        val rest = name.substring(t.range.last + 1)
        val pcs = Regex("^\\s*/\\s*([\\d.]+)\\s*(PCS|PC|PIECES?)\\b", RegexOption.IGNORE_CASE).find(rest)
        val pcsN = pcs?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0
        return PackSize((t.groupValues[1].toDoubleOrNull() ?: 0.0) * f.second * pcsN, f.first)
    }

    private fun toBase(qty: Double, uom: String, name: String): Double? {
        val ps = packSize(name); val d = dim(uom)
        if (d != null) return if (ps != null && d != ps.base) null else convertQty(qty, uom, if (d == "g") "g" else "ml")
        return if (ps != null) qty * ps.qty else null
    }

    fun batchCount(b: Double): Double = if (b > 0 && b.isFinite()) r3(b) else 1.0
    fun pmrCount(b: Double): Int = Math.ceil(batchCount(b) - 1e-9).toInt()
    fun batchSizes(b: Double): List<Double> {
        val n = batchCount(b); val k = pmrCount(n)
        return (1..k).map { i -> if (i < k) 1.0 else r3(n - (k - 1)) }
    }

    fun ddmmyyyy(iso: String): String {
        val d = LocalDate.parse(iso)
        return "%02d-%02d-%04d".format(d.dayOfMonth, d.monthValue, d.year)
    }

    fun rowFromBom(bom: Bom): JobRow {
        val s1 = bom.stage1Out ?: StageOut(bom.batchSize, bom.batchUom, bom.uom)
        return JobRow(
            bomCode = bom.bomCode, bomName = bom.name, category = bom.category,
            stage1Qty = s1.qty, stage1Uom = s1.uom,
            stage2Qty = bom.stage2Out?.qty ?: 0.0, stage2Uom = bom.stage2Out?.uom ?: s1.uom,
            bomSizeType = bom.sizeType, batches = 1.0, secondaryPackaging = false, secondaryBomCode = bom.secondaryBomCode,
        )
    }

    fun expandSecondaryRows(rows: List<JobRow>, byCode: Map<String, Bom>): List<JobRow> {
        val present = rows.map { it.bomCode }.toMutableSet()
        val out = mutableListOf<JobRow>()
        for (row in rows) {
            out.add(row)
            val bom = byCode[row.bomCode] ?: continue
            if (!row.secondaryPackaging || !bom.hasSecondaryPackaging || bom.secondaryBomCode == null) continue
            if (present.contains(bom.secondaryBomCode)) continue
            val sec = byCode[bom.secondaryBomCode] ?: continue
            val batches = batchCount(row.batches)
            val finQty = if (row.stage2Qty > 0) row.stage2Qty else row.stage1Qty
            val finUom = if (row.stage2Qty > 0) row.stage2Uom else row.stage1Uom
            val primaryTotal = finQty * batches
            val ps = packSize(bom.name)
            val q = bom.secondaryInputQty ?: 0.0
            val qu = bom.secondaryInputUom ?: finUom
            var ratio = 0.0
            if (q > 0) {
                val primBase = toBase(primaryTotal, finUom, bom.name)
                val inBase = if (ps != null && q >= ps.qty) q else toBase(q, qu, bom.name)
                if (primBase != null && inBase != null && inBase != 0.0) ratio = primBase / inBase / primaryTotal
                else if (qu.equals(finUom, ignoreCase = true) || (dim(qu) != null && dim(qu) == dim(finUom))) ratio = 1.0 / convertQty(q, qu, finUom)
            }
            val secOutPerBatch = sec.stage1Out?.qty ?: 1.0
            val cartons = Math.floor(primaryTotal * ratio * secOutPerBatch + 1e-9)
            val secUom = sec.stage1Out?.uom ?: sec.batchUom
            out.add(
                JobRow(
                    bomCode = sec.bomCode, bomName = sec.name, category = sec.category,
                    stage1Qty = cartons, stage1Uom = secUom, stage2Qty = 0.0, stage2Uom = secUom,
                    bomSizeType = sec.sizeType, batches = batches, secondaryPackaging = false,
                    autoFromSecondaryOf = bom.bomCode, packInputQty = primaryTotal, packInputUom = finUom,
                )
            )
            present.add(sec.bomCode)
        }
        return out
    }

    fun buildVouchers(productionDate: String, rows: List<JobRow>, byCode: Map<String, Bom>): Pair<List<BuiltJob>, List<BuiltPmr>> {
        val expanded = expandSecondaryRows(rows, byCode)
        val jobs = mutableListOf<BuiltJob>()
        val pmrs = mutableListOf<BuiltPmr>()
        for (row in expanded) {
            val bom = byCode[row.bomCode]
            val batches = batchCount(row.batches)
            jobs.add(BuiltJob(row.bomCode, row.bomName, "${row.bomName} ${ddmmyyyy(productionDate)} ${fmtQty(batches)}BATCH", batches, row.autoFromSecondaryOf != null, row.autoFromSecondaryOf))
            val lines = mutableListOf<BuiltLine>()
            if (bom != null) {
                for (l in bom.stage1) lines.add(BuiltLine(l.materialCode, l.materialName, l.qtyPerBatch, l.uom, 1))
                if (row.autoFromSecondaryOf != null) {
                    val inQty = row.packInputQty ?: 0.0
                    lines.add(0, BuiltLine(row.autoFromSecondaryOf!!, "${row.bomName} output", r3(inQty / batches), row.packInputUom ?: row.stage1Uom, 1))
                }
                for (l in bom.stage2) lines.add(BuiltLine(l.materialCode, l.materialName, l.qtyPerBatch, l.uom, 2))
            }
            batchSizes(batches).forEachIndexed { i, q ->
                pmrs.add(BuiltPmr(row.bomCode, i + 1, q, row.bomCode, row.bomName, if (q == 1.0) lines.toList() else lines.map { it.copy(qty = r3(it.qty * q)) }))
            }
        }
        return Pair(jobs, pmrs)
    }

    fun dedupeKey(productionDate: String, rows: List<JobRow>): String =
        "$productionDate#" + rows.map { "${it.bomCode}:${fmtQty(it.batches)}${if (it.secondaryPackaging) ":S" else ""}" }.sorted().joinToString("|")
}
