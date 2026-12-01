package com.nutriobox.dutyallocation.data

import com.nutriobox.dutyallocation.data.remote.SupabaseRest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject

/**
 * Present-now from Supabase, polled live: the workers currently punched in,
 * matched to the roster by biometric id.
 */
class SupabaseAttendanceProvider(
    private val directory: EmployeeDirectory
) : AttendanceProvider {

    @Volatile
    private var lastGood: List<Employee> = emptyList()

    override fun observePresent(): Flow<List<Employee>> = flow {
        while (true) {
            emit(fetch())
            delay(POLL_INTERVAL_MS)
        }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    private fun fetch(): List<Employee> = try {
        val byBiometric = directory.byBiometric()
        val text = SupabaseRest.rpc("present_ids", JSONObject())
        val rows = JSONArray(text)
        val list = buildList {
            for (i in 0 until rows.length()) {
                byBiometric[rows.getJSONObject(i).getString("biometric_id")]?.let { add(it) }
            }
        }.sortedBy { it.name }
        lastGood = list
        list
    } catch (e: Exception) {
        lastGood
    }

    private companion object {
        const val POLL_INTERVAL_MS = 4_000L
    }
}
