package com.nutriobox.dutyallocation.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Who is PRESENT right now, as a live stream. Presence is toggled by punches at
 * the machine (punch in → present, punch out → absent); the app reflects changes
 * automatically.
 */
interface AttendanceProvider {
    fun observePresent(): Flow<List<Employee>>
}

/** Local/offline: every active employee is present (static). */
class SeededAttendanceProvider(
    private val roster: List<Employee> = Roster.activeEmployees
) : AttendanceProvider {
    override fun observePresent(): Flow<List<Employee>> = flowOf(roster)
}
