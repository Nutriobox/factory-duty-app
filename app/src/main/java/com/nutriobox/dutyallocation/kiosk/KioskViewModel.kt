package com.nutriobox.dutyallocation.kiosk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nutriobox.dutyallocation.DutyApp
import com.nutriobox.dutyallocation.data.Employee
import com.nutriobox.dutyallocation.data.EmployeeDirectory
import com.nutriobox.dutyallocation.data.breaks.BreakRepository
import com.nutriobox.dutyallocation.data.breaks.BreakType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalTime

/** One worker currently out on a break, shown on the washroom screen. */
data class KioskEntry(
    val employee: Employee,
    val type: BreakType,
    val start: LocalTime,
    val allocatedMins: Int
)

/**
 * Feeds the Washroom Monitor screen: everyone currently on a break (an ongoing
 * out-punch with no return yet), from the break punch feed. No login, no roster
 * filtering — anyone who punches the washroom machine appears.
 */
class KioskViewModel(
    private val breaks: BreakRepository,
    directory: EmployeeDirectory
) : ViewModel() {

    val onBreak: StateFlow<List<KioskEntry>> =
        combine(breaks.updates, directory.employees) { _, employees ->
            employees.mapNotNull { emp ->
                val ongoing = breaks.breaksFor(emp.biometricId).lastOrNull { it.ongoing } ?: return@mapNotNull null
                KioskEntry(emp, ongoing.type, ongoing.start, ongoing.allocatedMins)
            }.sortedBy { it.start.toSecondOfDay() }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Ticks every second so the timers count up. */
    val now: StateFlow<LocalTime> = flow {
        while (true) {
            emit(LocalTime.now())
            delay(1_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalTime.now())

    companion object {
        fun factory(app: DutyApp) = viewModelFactory {
            initializer { KioskViewModel(app.breakRepository, app.employeeDirectory) }
        }
    }
}
