package com.nutriobox.dutyallocation.data

import com.nutriobox.dutyallocation.data.remote.SupabaseRest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * The employee roster the apps resolve punches against, loaded from Supabase
 * (`list_employees`) and refreshed periodically, so admin add/remove changes
 * flow through. Seeded with the bundled [Roster] so the app works offline and
 * before the first fetch; in local mode it stays as the bundled roster.
 */
class EmployeeDirectory(
    private val scope: CoroutineScope,
    private val useSupabase: Boolean
) {
    private val _employees = MutableStateFlow(Roster.activeEmployees)
    val employees: StateFlow<List<Employee>> = _employees.asStateFlow()

    fun current(): List<Employee> = _employees.value
    fun byBiometric(): Map<String, Employee> = _employees.value.associateBy { it.biometricId }

    fun start() {
        if (!useSupabase) return
        scope.launch(Dispatchers.IO) {
            while (true) {
                try {
                    val list = fetch()
                    if (list.isNotEmpty()) _employees.value = list
                } catch (_: Exception) {
                    // keep the last good list (seeded roster until first success)
                }
                delay(REFRESH_MS)
            }
        }
    }

    private fun fetch(): List<Employee> {
        val text = SupabaseRest.rpc("list_employees", JSONObject())
        val rows = JSONArray(text)
        return buildList {
            for (i in 0 until rows.length()) {
                val o = rows.getJSONObject(i)
                add(
                    Employee(
                        id = o.optString("employee_code"),
                        name = o.getString("name"),
                        biometricId = o.getString("biometric_id"),
                        department = o.optString("department")
                    )
                )
            }
        }
    }

    private companion object {
        const val REFRESH_MS = 5 * 60_000L
    }
}
