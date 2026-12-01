package com.nutriobox.dutyallocation.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AllocationDao {

    @Query("SELECT * FROM allocations")
    fun observe(): Flow<List<AllocationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AllocationEntity)

    @Query("DELETE FROM allocations WHERE biometricId = :biometricId")
    suspend fun delete(biometricId: String)
}
