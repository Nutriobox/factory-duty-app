package com.nutriobox.dutyallocation.data.breaks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/**
 * Washroom machine: every punch is a break punch. A break is an out-punch
 * (leaving) followed by the next in-punch (returning); there is no arrival punch
 * to skip. A trailing out-punch with no return is an ongoing break. Each break is
 * classified by the time-of-day window its out-punch falls in (else washroom).
 */
class BreakDeriverTest {

    private val schedule = BreakSeed.defaultSchedules().getValue(Shift.SHIFT_1)
    private fun t(h: Int, m: Int) = LocalTime.of(h, m)

    @Test
    fun `no punches yields no breaks`() {
        assertEquals(emptyList<WorkerBreak>(), BreakDeriver.derive(emptyList(), schedule))
    }

    @Test
    fun `a single punch is an ongoing break`() {
        val breaks = BreakDeriver.derive(listOf(t(15, 30)), schedule)
        assertEquals(1, breaks.size)
        assertTrue(breaks[0].ongoing)
        assertNull(breaks[0].end)
        assertEquals(BreakType.WASHROOM, breaks[0].type)
    }

    @Test
    fun `a punch outside any meal window is a washroom break`() {
        val breaks = BreakDeriver.derive(listOf(t(10, 0), t(10, 7)), schedule)
        assertEquals(1, breaks.size)
        assertEquals(BreakType.WASHROOM, breaks[0].type)
        assertEquals(7, breaks[0].allocatedMins)
        assertEquals(7, breaks[0].totalMins)
        assertFalse(breaks[0].mispunch)
    }

    @Test
    fun `a punch inside the tea window is a tea break with its deviation`() {
        val breaks = BreakDeriver.derive(listOf(t(11, 2), t(11, 20)), schedule)
        assertEquals(BreakType.TEA_1, breaks[0].type)
        assertEquals(15, breaks[0].allocatedMins)
        assertEquals(18, breaks[0].totalMins)
        assertEquals(3, breaks[0].deviationMins)
    }

    @Test
    fun `two punches within 1 point 5 minutes are a mispunch`() {
        val breaks = BreakDeriver.derive(listOf(t(10, 0), t(10, 1)), schedule)
        assertEquals(1, breaks.size)
        assertTrue(breaks[0].mispunch)
    }

    @Test
    fun `multiple breaks are paired and classified in order`() {
        val breaks = BreakDeriver.derive(
            listOf(t(10, 0), t(10, 7), t(12, 40), t(13, 10)),
            schedule
        )
        assertEquals(2, breaks.size)
        assertEquals(BreakType.WASHROOM, breaks[0].type)
        assertEquals(BreakType.LUNCH, breaks[1].type)
        assertEquals(30, breaks[1].allocatedMins)
        assertEquals(30, breaks[1].totalMins)
    }

    @Test
    fun `a trailing out-punch after a completed break is ongoing`() {
        val breaks = BreakDeriver.derive(listOf(t(10, 0), t(10, 7), t(13, 0)), schedule)
        assertEquals(2, breaks.size)
        assertFalse(breaks[0].ongoing)
        assertTrue(breaks[1].ongoing)
    }

    @Test
    fun `punches are sorted before pairing`() {
        val breaks = BreakDeriver.derive(listOf(t(10, 7), t(10, 0)), schedule)
        assertEquals(1, breaks.size)
        assertEquals(t(10, 0), breaks[0].start)
        assertEquals(t(10, 7), breaks[0].end)
    }

    @Test
    fun `an overrun is deducted from the next break's allowance`() {
        // Breakfast 8:00–8:25 = 25 min taken vs 15 allowed → 10 over.
        // Tea 11:00–11:10 = 10 min; its 15-min allowance is cut to 5 → +5 over.
        val breaks = BreakDeriver.derive(
            listOf(t(8, 0), t(8, 25), t(11, 0), t(11, 10)),
            schedule
        )
        assertEquals(2, breaks.size)
        assertEquals(BreakType.BREAKFAST, breaks[0].type)
        assertEquals(15, breaks[0].allocatedMins)
        assertEquals(10, breaks[0].deviationMins)
        assertEquals(5, breaks[1].allocatedMins)
        assertEquals(5, breaks[1].deviationMins)
    }

    @Test
    fun `an on-time break does not reduce the next allowance`() {
        val breaks = BreakDeriver.derive(
            listOf(t(8, 0), t(8, 15), t(11, 0), t(11, 10)),
            schedule
        )
        assertEquals(15, breaks[1].allocatedMins)
        assertEquals(-5, breaks[1].deviationMins)
    }
}
