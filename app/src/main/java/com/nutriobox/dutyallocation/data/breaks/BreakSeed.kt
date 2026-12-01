package com.nutriobox.dutyallocation.data.breaks

import java.time.LocalDate
import java.time.LocalTime

/**
 * Seeded defaults and sample data so the UI is usable before the biometric punch
 * logic is wired. The schedule defaults come from the handwritten plan; Live and
 * Report rows are illustrative (normal, late, over-run and mispunch cases).
 */
object BreakSeed {

    private fun window(type: BreakType, sh: Int, sm: Int, eh: Int, em: Int, alloc: Int, batched: Boolean = false) =
        BreakWindow(type, LocalTime.of(sh, sm), LocalTime.of(eh, em), alloc, batched)

    /** Default meal/tea windows (same starting point for each shift; tune per shift in-app). */
    private val defaultWindows: List<BreakWindow> = listOf(
        window(BreakType.BREAKFAST, 8, 0, 8, 15, 15),
        window(BreakType.TEA_1, 11, 0, 11, 15, 15),
        window(BreakType.LUNCH, 12, 30, 14, 0, 30, batched = true),
        window(BreakType.TEA_2, 17, 0, 17, 15, 15),
        window(BreakType.DINNER, 20, 30, 21, 0, 30),
        window(BreakType.TEA_3, 23, 0, 23, 15, 15)
    )

    private val defaultWashroom = WashroomRule(perBreakMins = 7, count = 4)

    /** A fresh, editable schedule per shift. */
    fun defaultSchedules(): Map<Shift, ShiftSchedule> =
        Shift.entries.associateWith { ShiftSchedule(it, defaultWindows, defaultWashroom) }

    /**
     * Workers currently on break (and a couple just returned), with starts offset
     * from [now] so the live timers look real. Replaced by the punch feed later.
     */
    fun liveBreaks(now: LocalTime): List<LiveBreak> = listOf(
        LiveBreak("Dinesh Kumar", "Momo", BreakType.WASHROOM, now.minusMinutes(3), 7, ongoing = true),
        LiveBreak("Farheen Anshari", "Paratha", BreakType.TEA_2, now.minusMinutes(9), 15, ongoing = true),
        LiveBreak("Bal Bahadur Bohara", "Gravy", BreakType.WASHROOM, now.minusMinutes(11), 7, ongoing = true),
        LiveBreak("Simran Kumari", "Biryani Room", BreakType.TEA_2, now.minusMinutes(6), 15, ongoing = true),
        LiveBreak("Raj", "Butchery", BreakType.WASHROOM, now.minusMinutes(2), 7, ongoing = true),
        LiveBreak("Pooja", "Oven", BreakType.TEA_2, now.minusMinutes(16), 15, ongoing = false, endedAt = now.minusMinutes(1)),
        LiveBreak("Vivek Kumar Mukhiya", "Cold Room", BreakType.TEA_2, now.minusMinutes(20), 15, ongoing = false, endedAt = now.minusMinutes(6))
    )

    /** Illustrative report rows for today. */
    fun sampleRecords(today: LocalDate = LocalDate.now()): List<BreakRecord> = listOf(
        record(today, 8, 1, "Dinesh Kumar", "Momo", BreakType.BREAKFAST, 8, 1, 8, 14, 15, false),
        record(today, 8, 3, "Simran Kumari", "Biryani Room", BreakType.BREAKFAST, 8, 3, 8, 22, 15, false),
        record(today, 11, 0, "Raj", "Butchery", BreakType.TEA_1, 11, 0, 11, 13, 15, false),
        record(today, 11, 2, "Pooja", "Oven", BreakType.TEA_1, 11, 2, 11, 25, 15, false),
        record(today, 12, 31, "Bal Bahadur Bohara", "Gravy", BreakType.LUNCH, 12, 31, 13, 9, 30, false),
        record(today, 12, 45, "Farheen Anshari", "Paratha", BreakType.LUNCH, 12, 45, 13, 15, 30, false),
        record(today, 13, 0, "Vivek Kumar Mukhiya", "Cold Room", BreakType.WASHROOM, 13, 0, 13, 6, 7, false),
        record(today, 13, 2, "Laxmi", "Dough Kneading & Masala", BreakType.WASHROOM, 13, 2, 13, 3, 7, true),
        record(today, 13, 20, "Pankaj Kumar", "Processing Production", BreakType.WASHROOM, 13, 20, 13, 34, 7, false),
        record(today, 17, 0, "Nishan", "Momo", BreakType.TEA_2, 17, 0, 17, 12, 15, false)
    )

    private fun record(
        date: LocalDate, ph: Int, pm: Int, name: String, dept: String, type: BreakType,
        sh: Int, sm: Int, eh: Int, em: Int, alloc: Int, mispunch: Boolean
    ): BreakRecord {
        val start = LocalTime.of(sh, sm)
        val end = LocalTime.of(eh, em)
        val total = ((end.toSecondOfDay() - start.toSecondOfDay()) / 60).let { if (it < 0) it + 24 * 60 else it }
        return BreakRecord(date, LocalTime.of(ph, pm), name, dept, type, start, end, total, alloc, mispunch)
    }
}
