package com.nutriobox.dutyallocation.data.breaks

import java.time.LocalTime

/**
 * Turns a worker's washroom-machine punches for a day into the breaks they took.
 *
 * This machine is dedicated to breaks, so **every punch is a break punch** (there
 * is no arrival punch to skip): a break is an out-punch (leaving) followed by the
 * next in-punch (returning), paired from the first punch. A trailing out-punch
 * with no return is an ongoing break. Each break is classified by the time-of-day
 * window its out-punch falls in — or a washroom break if it falls in none — which
 * sets its allowed minutes. Two punches closer than [mispunchThresholdSeconds]
 * (1.5 min) are flagged as a mispunch.
 *
 * Auto-deduction: when a break runs over, the overrun is deducted from the next
 * break's allowance (and any resulting overrun carries on in turn).
 */
object BreakDeriver {

    fun derive(
        punches: List<LocalTime>,
        schedule: ShiftSchedule,
        mispunchThresholdSeconds: Int = 90
    ): List<WorkerBreak> {
        if (punches.isEmpty()) return emptyList()

        // Every punch is a break punch: out, in, out, in, … paired from the first.
        val breakPunches = punches.sortedBy { it.toSecondOfDay() }

        var carry = 0 // minutes of overrun carried from the previous break
        val result = mutableListOf<WorkerBreak>()
        var i = 0
        while (i < breakPunches.size) {
            val out = breakPunches[i]
            val back = breakPunches.getOrNull(i + 1) // null ⇒ still out (ongoing)

            val window = schedule.windows.firstOrNull { containsTime(it, out) }
            val type = window?.type ?: BreakType.WASHROOM
            val baseAllowance = window?.allocatedMins ?: schedule.washroom.perBreakMins
            val effectiveAllowance = (baseAllowance - carry).coerceAtLeast(0)
            val mispunch = back != null && secondsApart(out, back) < mispunchThresholdSeconds

            val wb = WorkerBreak(type = type, start = out, end = back, allocatedMins = effectiveAllowance, mispunch = mispunch)
            // A finished break passes its overrun (vs the effective allowance) to the next.
            carry = wb.totalMins?.let { (it - effectiveAllowance).coerceAtLeast(0) } ?: 0
            result.add(wb)
            i += 2
        }
        return result
    }

    private fun containsTime(window: BreakWindow, time: LocalTime): Boolean {
        val s = window.start.toSecondOfDay()
        val e = window.end.toSecondOfDay()
        val x = time.toSecondOfDay()
        return x in s..e
    }

    private fun secondsApart(a: LocalTime, b: LocalTime): Int {
        val d = b.toSecondOfDay() - a.toSecondOfDay()
        return if (d < 0) d + 24 * 60 * 60 else d
    }
}
