package com.nutriobox.dutyallocation.ui.breaks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nutriobox.dutyallocation.DutyApp
import com.nutriobox.dutyallocation.data.DutyLine
import com.nutriobox.dutyallocation.data.Employee
import com.nutriobox.dutyallocation.data.EmployeeDirectory
import com.nutriobox.dutyallocation.data.breaks.BreakRecord
import com.nutriobox.dutyallocation.data.breaks.BreakRepository
import com.nutriobox.dutyallocation.data.breaks.BreakSeed
import com.nutriobox.dutyallocation.data.breaks.BreakType
import com.nutriobox.dutyallocation.data.breaks.BreakWindow
import com.nutriobox.dutyallocation.data.breaks.Shift
import com.nutriobox.dutyallocation.data.breaks.ShiftSchedule
import com.nutriobox.dutyallocation.data.breaks.WashroomRule
import com.nutriobox.dutyallocation.data.breaks.WorkerBreak
import com.nutriobox.dutyallocation.data.repo.AllocationRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.LocalTime

/** A worker on duty, as shown in the Live section. */
data class LiveWorker(
    val employee: Employee,
    val dutyLine: DutyLine,
    val breakCount: Int,
    val onBreak: Boolean
)

data class LiveState(
    val byDepartment: Map<DutyLine, List<LiveWorker>> = emptyMap(),
    val onDuty: Int = 0,
    val onBreak: Int = 0
)

/**
 * Drives the Washroom Break app.
 *
 * Live: workers who have been allocated a duty line in Duty Allocation, grouped
 * by that line. The allocation represents "on duty today" and (with the backend
 * fix) survives break-out punches, so a worker stays visible while on a break —
 * flagged "on break" from the punch feed. Tapping one shows their breaks.
 * Report: every worker's completed breaks today, derived from the punch feed.
 */
class BreakViewModel(
    allocationRepository: AllocationRepository,
    private val breaks: BreakRepository,
    directory: EmployeeDirectory
) : ViewModel() {

    // ---- Live roster: allocated workers, grouped by duty line ----
    val liveState: StateFlow<LiveState> =
        combine(allocationRepository.observeAllocations(), breaks.updates, directory.employees) { allocations, _, employees ->
            val byBiometric = employees.associateBy { it.biometricId }
            val workers = allocations.mapNotNull { (biometricId, line) ->
                val emp = byBiometric[biometricId] ?: return@mapNotNull null
                val b = breaks.breaksFor(biometricId)
                LiveWorker(emp, line, breakCount = b.size, onBreak = b.any { it.ongoing })
            }
            val byDept = workers
                .groupBy { it.dutyLine }
                .toSortedMap(compareBy { it.ordinal })
                .mapValues { (_, list) -> list.sortedBy { it.employee.name } }
            LiveState(byDepartment = byDept, onDuty = workers.size, onBreak = workers.count { it.onBreak })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveState())

    // ---- Report: every worker's completed breaks today ----
    val reportRecords: StateFlow<List<BreakRecord>> =
        combine(allocationRepository.observeAllocations(), breaks.updates, directory.employees) { allocations, _, employees ->
            val today = LocalDate.now()
            employees.flatMap { emp ->
                val dept = allocations[emp.biometricId]?.displayName ?: emp.department
                breaks.breaksFor(emp.biometricId)
                    .filter { !it.ongoing }
                    .map { b ->
                        BreakRecord(
                            date = today,
                            punchTime = b.start,
                            name = emp.name,
                            department = dept,
                            type = b.type,
                            start = b.start,
                            end = b.end!!,
                            totalMins = b.totalMins!!,
                            allocatedMins = b.allocatedMins,
                            mispunch = b.mispunch
                        )
                    }
            }.sortedBy { it.punchTime.toSecondOfDay() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun breaksFor(biometricId: String): List<WorkerBreak> = breaks.breaksFor(biometricId)

    // ---- Schedule (editable, in memory) ----
    private val _selectedShift = MutableStateFlow(Shift.SHIFT_1)
    private val _schedules = MutableStateFlow(BreakSeed.defaultSchedules())

    val selectedShift: StateFlow<Shift> = _selectedShift.asStateFlow()

    val currentSchedule: StateFlow<ShiftSchedule> =
        combine(_selectedShift, _schedules) { shift, map -> map.getValue(shift) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                BreakSeed.defaultSchedules().getValue(Shift.SHIFT_1)
            )

    /** Ticks every second so Live timers count up. */
    val now: StateFlow<LocalTime> = flow {
        while (true) {
            emit(LocalTime.now())
            delay(1_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalTime.now())

    fun selectShift(shift: Shift) { _selectedShift.value = shift }

    fun setWindowTimes(type: BreakType, start: LocalTime, end: LocalTime) =
        editWindow(type) { it.copy(start = start, end = end) }

    fun setAllocated(type: BreakType, mins: Int) =
        editWindow(type) { it.copy(allocatedMins = mins.coerceAtLeast(0)) }

    fun setWashroom(perBreakMins: Int, count: Int) =
        editShift { it.copy(washroom = WashroomRule(perBreakMins.coerceAtLeast(0), count.coerceAtLeast(0))) }

    private fun editWindow(type: BreakType, block: (BreakWindow) -> BreakWindow) = editShift { sched ->
        sched.copy(windows = sched.windows.map { if (it.type == type) block(it) else it })
    }

    private fun editShift(block: (ShiftSchedule) -> ShiftSchedule) {
        val shift = _selectedShift.value
        _schedules.update { map -> map + (shift to block(map.getValue(shift))) }
    }

    companion object {
        fun factory(app: DutyApp) = viewModelFactory {
            initializer { BreakViewModel(app.repository, app.breakRepository, app.employeeDirectory) }
        }
    }
}
