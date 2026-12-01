package com.nutriobox.dutyallocation.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [AllocationEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun allocationDao(): AllocationDao
}
