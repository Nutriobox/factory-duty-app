package com.nutriobox.dutyallocation.data.breaks

import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

/** One break a worker has taken today (end = null while they're still out). */
data class WorkerBreak(
    val type: BreakType,
    val start: LocalTime,
    val end: LocalTime?,
    val allocatedMins: Int,
    val mispunch: Boolean
) {
    val ongoing: Boolean get() = end == null

    /** Minutes taken; for an ongoing break this is null. */
    val totalMins: Int?
        get() = end?.let {
            ((it.toSecondOfDay() - start.toSecondOfDay()) / 60).let { d -> if (d < 0) d + 24 * 60 else d }
        }

    val deviationMins: Int? get() = totalMins?.let { it - allocatedMins }
}

/**
 * A worker's break history for today, keyed by biometric id — derived from the
 * machine's out/in punches (see [DerivedBreakRepository]).
 */
interface BreakRepository {
    fun breaksFor(biometricId: String): List<WorkerBreak>

    /** Emits whenever the underlying punch data changes, so the UI can recompute. */
    val updates: Flow<Unit>
}
