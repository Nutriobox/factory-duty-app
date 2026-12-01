package com.nutriobox.dutyallocation.ui.allocate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nutriobox.dutyallocation.DutyApp
import com.nutriobox.dutyallocation.data.AttendanceProvider
import com.nutriobox.dutyallocation.data.DutyLine
import com.nutriobox.dutyallocation.data.Employee
import com.nutriobox.dutyallocation.data.repo.AllocationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Which group the Allocate screen is showing. */
enum class AllocateMode { UNALLOCATED, ALLOCATED }

data class AllocateRow(
    val employee: Employee,
    val dutyLine: DutyLine?
)

data class AllocateUiState(
    val mode: AllocateMode = AllocateMode.UNALLOCATED,
    val query: String = "",
    val selectedLine: DutyLine? = null,
    val unallocated: List<AllocateRow> = emptyList(),
    val allocatedByLine: Map<DutyLine, List<AllocateRow>> = emptyMap(),
    val presentCount: Int = 0,
    val allocatedCount: Int = 0,
    val unallocatedCount: Int = 0
)

class AllocateViewModel(
    private val repository: AllocationRepository,
    attendance: AttendanceProvider
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val lineFilter = MutableStateFlow<DutyLine?>(null)
    private val mode = MutableStateFlow(AllocateMode.UNALLOCATED)

    val uiState: StateFlow<AllocateUiState> =
        combine(repository.observeAllocations(), attendance.observePresent(), query, lineFilter, mode) {
                allocations, present, q, line, m ->
            buildState(present, allocations, q, line, m)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AllocateUiState()
        )

    private fun buildState(
        present: List<Employee>,
        allocations: Map<String, DutyLine>,
        q: String,
        filter: DutyLine?,
        m: AllocateMode
    ): AllocateUiState {
        val needle = q.trim().lowercase()
        fun matches(e: Employee): Boolean =
            needle.isEmpty() || e.name.lowercase().contains(needle) || e.id.lowercase().contains(needle)

        val rows = present.map { AllocateRow(it, allocations[it.biometricId]) }
        val totalUnallocated = rows.count { it.dutyLine == null }
        val totalAllocated = rows.count { it.dutyLine != null }

        val unallocated = if (m == AllocateMode.UNALLOCATED) {
            rows.filter { it.dutyLine == null && matches(it.employee) }.sortedBy { it.employee.name }
        } else emptyList()

        val byLine = if (m == AllocateMode.ALLOCATED) {
            DutyLine.entries
                .filter { filter == null || it == filter }
                .associateWith { line -> rows.filter { it.dutyLine == line && matches(it.employee) }.sortedBy { it.employee.name } }
                .filterValues { filter != null || it.isNotEmpty() }
        } else emptyMap()

        return AllocateUiState(
            mode = m,
            query = q,
            selectedLine = filter,
            unallocated = unallocated,
            allocatedByLine = byLine,
            presentCount = present.size,
            allocatedCount = totalAllocated,
            unallocatedCount = totalUnallocated
        )
    }

    fun onQueryChange(value: String) { query.value = value }

    fun onLineFilterChange(value: DutyLine?) { lineFilter.value = value }

    fun onModeChange(value: AllocateMode) {
        mode.value = value
        if (value == AllocateMode.UNALLOCATED) lineFilter.value = null
    }

    fun allocate(biometricId: String, line: DutyLine) {
        viewModelScope.launch { repository.allocate(biometricId, line) }
    }

    fun unallocate(biometricId: String) {
        viewModelScope.launch { repository.unallocate(biometricId) }
    }

    companion object {
        fun factory(app: DutyApp) = viewModelFactory {
            initializer { AllocateViewModel(app.repository, app.attendance) }
        }
    }
}
