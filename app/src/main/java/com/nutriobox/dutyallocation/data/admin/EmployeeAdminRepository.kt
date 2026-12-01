package com.nutriobox.dutyallocation.data.admin

import com.nutriobox.dutyallocation.data.Roster
import com.nutriobox.dutyallocation.data.remote.SupabaseRest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One employee as shown in the admin list. */
data class EmployeeRow(
    val biometricId: String,
    val name: String,
    val department: String,
    val employeeCode: String
)

/** Reads and manages the employee master (name, biometric id, department). */
interface EmployeeAdminRepository {
    suspend fun list(): List<EmployeeRow>
    suspend fun save(token: String, biometricId: String, name: String, department: String, employeeCode: String?)
    suspend fun delete(token: String, biometricId: String)
}

/** Supabase-backed: list_employees + token-gated admin_set/delete_employee. */
class SupabaseEmployeeAdminRepository : EmployeeAdminRepository {

    override suspend fun list(): List<EmployeeRow> = withContext(Dispatchers.IO) {
        val text = SupabaseRest.rpc("list_employees", JSONObject())
        val rows = JSONArray(text)
        buildList {
            for (i in 0 until rows.length()) {
                val o = rows.getJSONObject(i)
                add(
                    EmployeeRow(
                        biometricId = o.getString("biometric_id"),
                        name = o.getString("name"),
                        department = o.optString("department"),
                        employeeCode = o.optString("employee_code")
                    )
                )
            }
        }
    }

    override suspend fun save(token: String, biometricId: String, name: String, department: String, employeeCode: String?) {
        withContext(Dispatchers.IO) {
            SupabaseRest.rpc(
                "admin_set_employee",
                JSONObject()
                    .put("p_token", token)
                    .put("p_biometric_id", biometricId)
                    .put("p_name", name)
                    .put("p_department", department)
                    .put("p_employee_code", employeeCode ?: JSONObject.NULL)
            )
        }
    }

    override suspend fun delete(token: String, biometricId: String) {
        withContext(Dispatchers.IO) {
            SupabaseRest.rpc(
                "admin_delete_employee",
                JSONObject().put("p_token", token).put("p_biometric_id", biometricId)
            )
        }
    }
}

/** Local/offline: an in-memory copy of the bundled roster, editable for the demo. */
class LocalEmployeeAdminRepository : EmployeeAdminRepository {
    private val rows = Roster.activeEmployees
        .map { EmployeeRow(it.biometricId, it.name, it.department, it.id) }
        .toMutableList()

    override suspend fun list(): List<EmployeeRow> = rows.sortedBy { it.name }

    override suspend fun save(token: String, biometricId: String, name: String, department: String, employeeCode: String?) {
        rows.removeAll { it.biometricId == biometricId }
        rows.add(EmployeeRow(biometricId, name, department, employeeCode.orEmpty()))
    }

    override suspend fun delete(token: String, biometricId: String) {
        rows.removeAll { it.biometricId == biometricId }
    }
}
