package com.nutriobox.dutyallocation.data.repo

import com.nutriobox.dutyallocation.data.DutyLine
import com.nutriobox.dutyallocation.data.local.AllocationDao
import com.nutriobox.dutyallocation.data.local.AllocationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Room-backed allocations, stored on the device (offline / no backend). */
class LocalAllocationRepository(
    private val dao: AllocationDao
) : AllocationRepository {

    override fun observeAllocations(): Flow<Map<String, DutyLine>> =
        dao.observe().map { rows ->
            rows.mapNotNull { row ->
                DutyLine.fromName(row.dutyLine)?.let { line -> row.biometricId to line }
            }.toMap()
        }

    override suspend fun allocate(biometricId: String, dutyLine: DutyLine) {
        dao.upsert(AllocationEntity(biometricId, dutyLine.name))
    }

    override suspend fun unallocate(biometricId: String) {
        dao.delete(biometricId)
    }
}
