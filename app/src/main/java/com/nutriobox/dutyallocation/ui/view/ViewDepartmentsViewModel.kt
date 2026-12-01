package com.nutriobox.dutyallocation.ui.view

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nutriobox.dutyallocation.DutyApp
import com.nutriobox.dutyallocation.data.AttendanceProvider
import com.nutriobox.dutyallocation.data.DutyLine
import com.nutriobox.dutyallocation.data.Employee
import com.nutriobox.dutyallocation.data.repo.AllocationRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ViewUiState(
    val byLine: Map<DutyLine, List<Employee>> = emptyMap(),
    val totalAllocated: Int = 0
)

class ViewDepartmentsViewModel(
    repository: AllocationRepository,
    attendance: AttendanceProvider
) : ViewModel() {

    val uiState: StateFlow<ViewUiState> =
        combine(repository.observeAllocations(), attendance.observePresent()) { allocations, present ->
            val byBiometric = present.associateBy { it.biometricId }
            val byLine = DutyLine.entries.associateWith { line ->
                allocations.filterValues { it == line }.keys
                    .mapNotNull { byBiometric[it] }
                    .sortedBy { it.name }
            }
            ViewUiState(byLine = byLine, totalAllocated = byLine.values.sumOf { it.size })
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ViewUiState()
        )

    companion object {
        fun factory(app: DutyApp) = viewModelFactory {
            initializer { ViewDepartmentsViewModel(app.repository, app.attendance) }
        }
    }
}
