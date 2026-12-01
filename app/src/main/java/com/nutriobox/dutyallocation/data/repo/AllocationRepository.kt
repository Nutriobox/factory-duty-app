package com.nutriobox.dutyallocation.data.repo

import com.nutriobox.dutyallocation.data.DutyLine
import kotlinx.coroutines.flow.Flow

/**
 * Current duty-line allocations, keyed by the worker's biometric id. There is no
 * day: an allocation lasts until the worker is re-assigned or punches out (which
 * clears it). The UI talks only to this interface.
 */
interface AllocationRepository {

    /** biometricId -> DutyLine for everyone currently allocated; emits on change. */
    fun observeAllocations(): Flow<Map<String, DutyLine>>

    suspend fun allocate(biometricId: String, dutyLine: DutyLine)

    suspend fun unallocate(biometricId: String)
}
