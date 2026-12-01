package com.nutriobox.dutyallocation.data.repo

import com.nutriobox.dutyallocation.data.DutyLine
import com.nutriobox.dutyallocation.data.remote.SupabaseRest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Allocations shared live across phones via Supabase (polled every few seconds). */
class SupabaseAllocationRepository : AllocationRepository {

    @Volatile
    private var lastGood: Map<String, DutyLine> = emptyMap()

    override fun observeAllocations(): Flow<Map<String, DutyLine>> = flow {
        while (true) {
            emit(fetch())
            delay(POLL_INTERVAL_MS)
        }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    private fun fetch(): Map<String, DutyLine> = try {
        val text = SupabaseRest.rpc("list_current_allocations", JSONObject())
        val rows = JSONArray(text)
        val map = buildMap {
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                DutyLine.fromName(row.getString("duty_line"))?.let { line ->
                    put(row.getString("biometric_id"), line)
                }
            }
        }
        lastGood = map
        map
    } catch (e: Exception) {
        lastGood
    }

    override suspend fun allocate(biometricId: String, dutyLine: DutyLine) {
        withContext(Dispatchers.IO) {
            SupabaseRest.rpc(
                "allocate_line",
                JSONObject().put("p_biometric_id", biometricId).put("p_duty_line", dutyLine.name)
            )
        }
    }

    override suspend fun unallocate(biometricId: String) {
        withContext(Dispatchers.IO) {
            SupabaseRest.rpc("unallocate_line", JSONObject().put("p_biometric_id", biometricId))
        }
    }

    private companion object {
        const val POLL_INTERVAL_MS = 4_000L
    }
}
