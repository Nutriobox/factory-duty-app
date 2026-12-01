package com.nutriobox.dutyallocation.data

/** A factory worker from the active roster. */
data class Employee(
    /** HRMS employee code, e.g. "S0000528". */
    val id: String,
    val name: String,
    /** ID the biometric machine punches against, e.g. "FCTLSV25". */
    val biometricId: String,
    /** HR department, e.g. "Production", "Store", "Security". */
    val department: String
)
