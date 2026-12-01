package com.nutriobox.dutyallocation

import android.app.Application
import androidx.room.Room
import com.nutriobox.dutyallocation.data.AttendanceProvider
import com.nutriobox.dutyallocation.data.EmployeeDirectory
import com.nutriobox.dutyallocation.data.SeededAttendanceProvider
import com.nutriobox.dutyallocation.data.SupabaseAttendanceProvider
import com.nutriobox.dutyallocation.data.admin.AdminRepository
import com.nutriobox.dutyallocation.data.admin.EmployeeAdminRepository
import com.nutriobox.dutyallocation.data.admin.LocalAdminRepository
import com.nutriobox.dutyallocation.data.admin.LocalEmployeeAdminRepository
import com.nutriobox.dutyallocation.data.admin.SupabaseAdminRepository
import com.nutriobox.dutyallocation.data.admin.SupabaseEmployeeAdminRepository
import com.nutriobox.dutyallocation.data.auth.AuthRepository
import com.nutriobox.dutyallocation.data.auth.LocalAuthRepository
import com.nutriobox.dutyallocation.data.auth.SupabaseAuthRepository
import com.nutriobox.dutyallocation.data.auth.SupabaseConfig
import com.nutriobox.dutyallocation.data.breaks.BreakRepository
import com.nutriobox.dutyallocation.data.breaks.DerivedBreakRepository
import com.nutriobox.dutyallocation.data.breaks.SeededPunchSource
import com.nutriobox.dutyallocation.data.breaks.SupabasePunchSource
import com.nutriobox.dutyallocation.data.local.AppDatabase
import com.nutriobox.dutyallocation.data.repo.AllocationRepository
import com.nutriobox.dutyallocation.data.repo.LocalAllocationRepository
import com.nutriobox.dutyallocation.data.repo.SupabaseAllocationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Application-scoped container. Holds the single repositories, attendance
 * provider and employee directory the whole app shares. This is the one place to
 * switch to Supabase or the local/offline implementations.
 */
class DutyApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var repository: AllocationRepository
        private set
    lateinit var attendance: AttendanceProvider
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var adminRepository: AdminRepository
        private set
    lateinit var breakRepository: BreakRepository
        private set
    lateinit var employeeDirectory: EmployeeDirectory
        private set
    lateinit var employeeAdminRepository: EmployeeAdminRepository
        private set
    lateinit var stockRepository: com.nutriobox.dutyallocation.data.stock.StockRepository
        private set
    lateinit var pmrRepository: com.nutriobox.dutyallocation.data.pmr.PmrRepository
        private set

    override fun onCreate() {
        super.onCreate()
        stockRepository = com.nutriobox.dutyallocation.data.stock.StockRepository()
        pmrRepository = com.nutriobox.dutyallocation.data.pmr.PmrRepository()
        val db = Room.databaseBuilder(this, AppDatabase::class.java, "duty.db")
            .fallbackToDestructiveMigration()
            .build()

        val configured = SupabaseConfig.isConfigured
        employeeDirectory = EmployeeDirectory(appScope, configured)

        if (configured) {
            repository = SupabaseAllocationRepository()
            attendance = SupabaseAttendanceProvider(employeeDirectory)
            authRepository = SupabaseAuthRepository(this)
            adminRepository = SupabaseAdminRepository()
            employeeAdminRepository = SupabaseEmployeeAdminRepository()
            breakRepository = DerivedBreakRepository(SupabasePunchSource())
        } else {
            repository = LocalAllocationRepository(db.allocationDao())
            attendance = SeededAttendanceProvider()
            authRepository = LocalAuthRepository(this)
            adminRepository = LocalAdminRepository()
            employeeAdminRepository = LocalEmployeeAdminRepository()
            breakRepository = DerivedBreakRepository(SeededPunchSource())
        }

        employeeDirectory.start()
    }
}
