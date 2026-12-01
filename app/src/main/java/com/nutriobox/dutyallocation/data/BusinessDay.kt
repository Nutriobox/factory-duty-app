package com.nutriobox.dutyallocation.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The factory "duty day" starts at 6 AM.
 *
 * An allocation made at 2 PM Monday and one made at 1 AM early Tuesday both
 * belong to Monday's duty day. At 6 AM Tuesday a fresh day begins: allocations
 * are keyed by [dateKey], so a new day simply has no rows yet — the list resets
 * on its own, nothing to clear.
 */
object BusinessDay {
    const val DAY_START_HOUR = 6

    private val keyFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val labelFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.US)

    private fun baseDate(now: LocalDateTime): LocalDate =
        if (now.hour < DAY_START_HOUR) now.toLocalDate().minusDays(1) else now.toLocalDate()

    /** Stable key for the current duty day, e.g. "2026-10-28". */
    fun dateKey(now: LocalDateTime = LocalDateTime.now()): String = baseDate(now).format(keyFmt)

    /** Human label for the current duty day, e.g. "Wed, 28 Oct 2026". */
    fun label(now: LocalDateTime = LocalDateTime.now()): String = baseDate(now).format(labelFmt)
}
