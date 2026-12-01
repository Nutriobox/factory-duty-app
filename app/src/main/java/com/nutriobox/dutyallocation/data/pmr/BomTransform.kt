package com.nutriobox.dutyallocation.data.pmr

/** Transform the PACT "Stage wise BOM" feed (array-of-arrays) into Bom[]. Ported from bom.ts. */
object BomTransform {

    private fun norm(s: Any?): String = (s?.toString() ?: "").lowercase().replace(Regex("[^a-z0-9]"), "")
    private fun num(s: Any?): Double {
        val n = (s?.toString() ?: "").replace(Regex("[,₹%\\s]"), "").toDoubleOrNull()
        return if (n != null && n.isFinite()) n else 0.0
    }
    private fun clean(s: Any?): String = (s?.toString() ?: "").trim()
        .replace(Regex("\\s+"), " ").replace(Regex("(WIP|Pack)\\1+"), "$1").replace(Regex("\\s*(WIP|Pack)\\s*$"), "").trim()

    private fun findCol(header: List<Any?>, vararg pats: Regex): Int {
        for (i in header.indices) { val h = norm(header[i]); if (pats.any { it.containsMatchIn(h) }) return i }
        return -1
    }

    private val MASS = Regex("^(kg|kgs|g|gm|gms|grm|gram|grams)$", RegexOption.IGNORE_CASE)
    private val VOL = Regex("^(l|ltr|litre|liter|ml)$", RegexOption.IGNORE_CASE)
    private fun wipDefault(u: String): String = if (MASS.matches(u)) "KG" else if (VOL.matches(u)) "L" else u

    private class RawBom(
        var bomCode: String, var name: String, var uom: String, var sizeType: String,
        var batchSize: Double, var batchUom: String, var active: Boolean, var labelQty: Double, var labelUom: String,
    ) {
        val stage1 = mutableListOf<BomLine>(); val stage2 = mutableListOf<BomLine>()
        var hasSecondaryPackaging = false; var secondaryBomCode: String? = null
        var stage1Out: StageOut? = null; var stage2Out: StageOut? = null
        var secondaryInputQty: Double? = null; var secondaryInputUom: String? = null
        val out = mutableListOf<String>()
        fun toBom() = Bom(bomCode, name, "", uom, sizeType, batchSize, batchUom, stage1, stage2,
            hasSecondaryPackaging, secondaryBomCode, stage1Out, stage2Out, secondaryInputQty, secondaryInputUom)
    }

    fun transform(rows: List<List<Any?>>): List<Bom> {
        val hi = rows.indexOfFirst { r -> r.any { norm(it) == "section" } && r.any { norm(it) == "stage" } }
        if (hi < 0) return emptyList()
        val header = rows[hi]
        val cSection = findCol(header, Regex("^section$"))
        val cStage = findCol(header, Regex("^stage$"))
        val cBomcode = findCol(header, Regex("^bomcode$"), Regex("^bomid$"))
        val cBomlabel = findCol(header, Regex("^bom$"), Regex("^bomname$"))
        val cStatus = findCol(header, Regex("^bomstatus$"), Regex("^status$"))
        val cCode = findCol(header, Regex("^productcode$"), Regex("^itemcode$"), Regex("^materialcode$"))
        val cName = findCol(header, Regex("^productname$"), Regex("^itemname$"), Regex("^materialname$"))
        val cUnit = findCol(header, Regex("^unit$"), Regex("^uom$"))
        val cUsage = findCol(header, Regex("usageqty"))
        val cIssue = findCol(header, Regex("^rawqty$"), Regex("^issueqty$"), Regex("issueqty"))
        val cOp = findCol(header, Regex("^opqty$"), Regex("outputqty"))

        fun get(r: List<Any?>, i: Int): Any? = if (i in r.indices && i >= 0) r[i] else ""
        fun keyOf(r: List<Any?>): String = clean(get(r, cBomcode)).ifEmpty { clean(get(r, cBomlabel)) }

        val boms = mutableListOf<RawBom>()
        val byKey = HashMap<String, RawBom>()
        for (idx in (hi + 1) until rows.size) {
            val r = rows[idx]
            if (r.all { (it?.toString() ?: "").trim().isEmpty() }) continue
            val section = clean(get(r, cSection)).uppercase()
            if (section != "INPUT" && section != "OUTPUT") continue
            val k = keyOf(r); if (k.isEmpty()) continue
            var cur = byKey[k]
            if (cur == null) {
                val label = clean(get(r, cBomlabel)).ifEmpty { k }
                val name = label.split(Regex("\\(FP:", RegexOption.IGNORE_CASE))[0].trim().ifEmpty { label }
                val m = Regex("Qty:\\s*([\\d.,]+)\\s*Units?:\\s*([A-Za-z]+)", RegexOption.IGNORE_CASE).find(get(r, cBomlabel)?.toString() ?: "")
                val uom = m?.groupValues?.get(2) ?: ""
                cur = RawBom(
                    bomCode = clean(get(r, cBomcode)).ifEmpty { k }, name = name, uom = uom, sizeType = uom,
                    batchSize = if (m != null) num(m.groupValues[1]) else 0.0, batchUom = uom,
                    active = clean(get(r, cStatus)).lowercase() != "inactive",
                    labelQty = if (m != null) num(m.groupValues[1]) else 0.0, labelUom = uom,
                )
                byKey[k] = cur; boms.add(cur)
            }
            val stage = clean(get(r, cStage))
            val unit = clean(get(r, cUnit))
            if (section == "INPUT") {
                val line = BomLine(clean(get(r, cCode)), clean(get(r, cName)), num(get(r, cIssue)).let { if (it != 0.0) it else num(get(r, cUsage)) }, unit)
                (if (stage.contains("2")) cur.stage2 else cur.stage1).add(line)
            } else {
                cur.out.add(clean(get(r, cCode)))
                val op = num(get(r, cOp))
                if (op != 0.0 && cur.batchSize == 0.0) { cur.batchSize = op; cur.batchUom = unit; cur.uom = unit; cur.sizeType = unit }
                if (op != 0.0) { val o = StageOut(op, unit); if (stage.contains("2")) cur.stage2Out = o else cur.stage1Out = o }
            }
        }

        for (b in boms) {
            val finStage2 = b.stage2Out != null
            val fin = b.stage2Out ?: b.stage1Out
            if (fin != null) {
                val lab = b.labelUom
                var uom = fin.uom
                if (lab.isNotEmpty() && fin.qty == b.labelQty && (MASS.matches(fin.uom) || VOL.matches(fin.uom)) && !MASS.matches(lab) && !VOL.matches(lab)) uom = lab
                val defUom = if (lab.isNotEmpty()) lab else wipDefault(uom)
                val newFin = fin.copy(uom = uom, defUom = defUom)
                if (finStage2) b.stage2Out = newFin else b.stage1Out = newFin
            }
            if (b.stage2Out != null && b.stage1Out != null) b.stage1Out = b.stage1Out!!.copy(defUom = wipDefault(b.stage1Out!!.uom))
        }

        // secondary-packaging linkage
        val outputOwner = HashMap<String, String>()
        boms.forEach { b -> b.out.forEach { c -> if (c.isNotEmpty()) outputOwner[c] = b.bomCode } }
        fun base(n: String) = n.lowercase().split("(")[0].trim()
        fun same(a: String, b: String): Boolean { val x = base(a); val y = base(b); return x.length >= 5 && y.length >= 5 && (x == y || x.startsWith(y) || y.startsWith(x)) }
        for (s in boms) {
            if (s.stage2.isNotEmpty()) continue
            for (line in s.stage1) {
                val owner = outputOwner[line.materialCode]
                if (owner != null && owner != s.bomCode) {
                    val parent = boms.firstOrNull { it.bomCode == owner }
                    if (parent != null && same(parent.name, s.name)) {
                        parent.hasSecondaryPackaging = true; parent.secondaryBomCode = s.bomCode
                        parent.secondaryInputQty = line.qtyPerBatch; parent.secondaryInputUom = line.uom
                    }
                }
            }
        }

        return boms.filter { it.active }.map { it.toBom() }
    }
}
