package com.nutriobox.dutyallocation.data.stock

/**
 * Inventory → Stock Issue data model. Ported from the Expo pact-pmr-mobile app so the
 * module runs natively inside Sukhna Ops. Two flows:
 *   1. Stock Issue (PMR-driven): pick a pending PMR → scan raw-material batch codes →
 *      PMR qty vs Scanned vs Pending → post a challan.
 *   2. WIP Punch (Job/Batch): ideal WIP vs punched (−ve pending / +ve excess) → challan.
 * Plus FIFO + near-expiry validations, admin-toggleable.
 */

data class StockPmrItem(
    val materialCode: String,
    val materialName: String,
    val uom: String,
    val pmrQty: Double,
    val issuedQty: Double = 0.0,
)

data class StockPmr(
    val pmrNo: String,
    val jobName: String,
    val bomCode: String,
    val bomName: String,
    val batchNo: Int,
    val productionDate: String,
    val items: List<StockPmrItem>,
)

data class BatchCode(
    val materialCode: String,
    val batchCode: String,
    val receivedAt: String,   // yyyy-MM-dd — drives FIFO
    val expiry: String,       // yyyy-MM-dd
    val availableQty: Double,
    val uom: String,
)

data class ScanEntry(
    val materialCode: String,
    val batchCode: String,
    val qty: Double,
    val at: Long,
)

data class IssueLineView(
    val materialCode: String,
    val materialName: String,
    val uom: String,
    val pmrQty: Double,
    val scannedQty: Double,
    val pendingQty: Double,
    val lastScanAt: Long,
)

data class WipBatch(
    val jobName: String,
    val bomCode: String,
    val bomName: String,
    val batchNo: Int,
    val batchCode: String,
    val productionDate: String,
    val idealWipQty: Double,
    val punchedQty: Double,
    val uom: String,
)

enum class StockEntryKind { ISSUE, WIP }

data class StockEntryLine(
    val materialCode: String? = null,
    val materialName: String? = null,
    val batchCode: String,
    val qty: Double,
    val uom: String,
)

data class StockEntry(
    val id: String,
    val kind: StockEntryKind,
    val challanNo: String,
    val date: String,
    val jobName: String,
    val bomCode: String,
    val batchNo: Int,
    val pmrNo: String? = null,
    val lines: List<StockEntryLine> = emptyList(),
    val idealWipQty: Double? = null,
    val punchedQty: Double? = null,
    val createdBy: String = "unknown",
)

data class ReportRow(
    val jobName: String,
    val batchNo: Int,
    val idealWipQty: Double,
    val punchedQty: Double,
    val pendingQty: Double,
    val challanNo: String,
    val kind: StockEntryKind,
)

/** Admin-controlled validation rules. A rule is in force only when master + its flag are on. */
data class ValidationConfig(
    val masterOn: Boolean = true,
    val enforceFifo: Boolean = true,
    val blockNearExpiry: Boolean = true,
    val nearExpiryDays: Int = 1,
)

data class EffectiveRules(val fifo: Boolean, val nearExpiry: Boolean, val days: Int)
