package com.nutriobox.dutyallocation.data.breaks

import java.time.LocalDate
import java.time.LocalTime

/**
 * Models for the Washroom Break app (break-timing monitoring).
 *
 * UI-only for now: the schedule is editable in-app, and the Live/Report data is
 * seeded (see BreakSeed). The real punch logic — matching biometric punches to
 * these windows, computing deviation, auto-deducting a shifted break's overrun
 * from the next break, and flagging mispunches — comes later.
 */

/** The factory runs three shifts; break windows can be tuned per shift. */
enum class Shift(val label: String, val timing: String) {
    SHIFT_1("Shift 1", "6:30 AM – 3:30 PM"),
    SHIFT_2("Shift 2", "8:00 AM – 5:00 PM"),
    SHIFT_3("Shift 3", "3:30 PM – 1:00 AM")
}

enum class BreakType(val label: String, val isWashroom: Boolean = false) {
    BREAKFAST("Breakfast"),
    TEA_1("Tea 1"),
    LUNCH("Lunch"),
    TEA_2("Tea 2"),
    DINNER("Dinner"),
    TEA_3("Tea 3"),
    WASHROOM("Washroom", isWashroom = true)
}

/**
 * A scheduled meal/tea break window for a shift.
 *
 * [allocatedMins] is the time a worker is actually allowed, which is NOT always
 * the window length: Lunch runs 12:30–2:00 (a 90-minute window) but each worker
 * gets 30 minutes, taken in two 50-50 batches ([batched] = true).
 */
data class BreakWindow(
    val type: BreakType,
    val start: LocalTime,
    val end: LocalTime,
    val allocatedMins: Int,
    val batched: Boolean = false
) {
    /** Length of the open window in minutes (handles windows crossing midnight). */
    val windowMins: Int
        get() = ((end.toSecondOfDay() - start.toSecondOfDay()) / 60).let { if (it < 0) it + 24 * 60 else it }
}

/** Washroom breaks are counted, not windowed: [count] allowed, each [perBreakMins]. */
data class WashroomRule(val perBreakMins: Int, val count: Int) {
    val totalMins: Int get() = perBreakMins * count
}

/** The full adjustable schedule for one shift. */
data class ShiftSchedule(
    val shift: Shift,
    val windows: List<BreakWindow>,
    val washroom: WashroomRule
)

/** A break happening (or just finished) today, shown live as workers punch. */
data class LiveBreak(
    val name: String,
    val department: String,
    val type: BreakType,
    val start: LocalTime,
    val allocatedMins: Int,
    val ongoing: Boolean,
    val endedAt: LocalTime? = null
)

/** One row of the break report. */
data class BreakRecord(
    val date: LocalDate,
    val punchTime: LocalTime,
    val name: String,
    val department: String,
    val type: BreakType,
    val start: LocalTime,
    val end: LocalTime,
    val totalMins: Int,
    val allocatedMins: Int,
    val mispunch: Boolean
) {
    /** Positive = over the allowed time, negative = under. */
    val deviationMins: Int get() = totalMins - allocatedMins
}
