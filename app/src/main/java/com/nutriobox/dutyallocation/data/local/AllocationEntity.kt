package com.nutriobox.dutyallocation.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One worker's current duty-line assignment, keyed by biometric id. */
@Entity(tableName = "allocations")
data class AllocationEntity(
    @PrimaryKey val biometricId: String,
    val dutyLine: String
)
