package com.nutriobox.dutyallocation.ui.breaks

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Shared time/duration formatting for the Washroom Break screens. */

val ClockFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
val ClockSecFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm:ss a", Locale.US)

fun LocalTime.clock(): String = format(ClockFmt)

/** Seconds between two times on the same day, wrapping past midnight. */
fun secondsBetween(start: LocalTime, end: LocalTime): Int {
    val d = end.toSecondOfDay() - start.toSecondOfDay()
    return if (d < 0) d + 24 * 60 * 60 else d
}

/** mm:ss for a running timer. */
fun mmss(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

fun minutesLabel(mins: Int): String = if (mins == 1) "1 min" else "$mins min"

/** Signed minutes, e.g. "+4 min" over or "−2 min" under. */
fun deviationLabel(mins: Int): String = when {
    mins > 0 -> "+${minutesLabel(mins)}"
    mins < 0 -> "−${minutesLabel(-mins)}"
    else -> "On time"
}
