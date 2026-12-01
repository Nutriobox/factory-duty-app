package com.nutriobox.dutyallocation.data.pmr

/**
 * PMR (Production Material Request) planning model, ported from the Expo pact-pmr-mobile app.
 * Plan a production day: pick BOMs → each becomes a Job → each Job expands into N batch PMRs.
 */

data class BomLine(val materialCode: String, val materialName: String, val qtyPerBatch: Double, val uom: String)

data class StageOut(val qty: Double, val uom: String, val defUom: String? = null)

data class Bom(
    val bomCode: String,
    val name: String,
    val category: String = "",
    val uom: String = "",
    val sizeType: String = "",
    val batchSize: Double = 0.0,
    val batchUom: String = "",
    val stage1: List<BomLine> = emptyList(),
    val stage2: List<BomLine> = emptyList(),
    val hasSecondaryPackaging: Boolean = false,
    val secondaryBomCode: String? = null,
    val stage1Out: StageOut? = null,
    val stage2Out: StageOut? = null,
    val secondaryInputQty: Double? = null,
    val secondaryInputUom: String? = null,
)

/** A selected product row on the planning sheet (what the user edits before submit). */
data class JobRow(
    val bomCode: String,
    val bomName: String,
    val category: String,
    val stage1Qty: Double,
    val stage1Uom: String,
    val stage2Qty: Double,
    val stage2Uom: String,
    val bomSizeType: String,
    val batches: Double,
    val secondaryPackaging: Boolean,
    val secondaryBomCode: String? = null,
    val autoFromSecondaryOf: String? = null,
    val packInputQty: Double? = null,
    val packInputUom: String? = null,
)

data class BuiltJob(val bomCode: String, val bomName: String, val docName: String, val batches: Double, val isPack: Boolean, val parentBomCode: String? = null)
data class BuiltLine(val materialCode: String, val materialName: String, val qty: Double, val uom: String, val stage: Int)
data class BuiltPmr(val jobBomCode: String, val batchNo: Int, val batchQty: Double, val bomCode: String, val bomName: String, val lines: List<BuiltLine>)

/** A submitted production day with its PACT voucher numbers (from GET /api/pmr-status). */
data class SubJob(val bomCode: String, val docName: String, val jobNo: String?, val batches: Int, val isPack: Boolean)
data class SubPmr(val jobBomCode: String, val batchNo: Int, val pmrNo: String?, val materials: Int)

data class ProductionSubmission(
    val id: Int,
    val productionDate: String,
    val groupName: String,
    val status: String,
    val note: String?,
    val jobs: List<SubJob>,
    val pmrs: List<SubPmr>,
    val postedJobs: Int,
    val postedPmrs: Int,
)
