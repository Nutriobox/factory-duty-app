package com.nutriobox.dutyallocation.data.admin

import com.nutriobox.dutyallocation.data.remote.SupabaseRest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** User administration via the admin_* Supabase RPCs. */
class SupabaseAdminRepository : AdminRepository {

    override suspend fun listUsers(token: String): List<ManagedUser> =
        withContext(Dispatchers.IO) {
            val text = SupabaseRest.rpc("admin_list_users", JSONObject().put("p_token", token))
            val rows = JSONArray(text)
            List(rows.length()) { i ->
                val row = rows.getJSONObject(i)
                ManagedUser(
                    username = row.getString("username"),
                    displayName = row.optString("display_name", row.getString("username")),
                    appKeys = parseKeys(row.optJSONArray("app_keys"))
                )
            }
        }

    override suspend fun saveUser(
        token: String,
        username: String,
        displayName: String,
        password: String,
        appKeys: Set<String>
    ) {
        withContext(Dispatchers.IO) {
            SupabaseRest.rpc(
                "admin_set_user",
                JSONObject()
                    .put("p_token", token)
                    .put("p_username", username)
                    .put("p_display_name", displayName)
                    .put("p_password", password)
                    .put("p_app_keys", JSONArray(appKeys.toList()))
            )
        }
    }

    override suspend fun deleteUser(token: String, username: String) {
        withContext(Dispatchers.IO) {
            SupabaseRest.rpc(
                "admin_delete_user",
                JSONObject().put("p_token", token).put("p_username", username)
            )
        }
    }

    private fun parseKeys(arr: JSONArray?): Set<String> = buildSet {
        if (arr != null) for (i in 0 until arr.length()) add(arr.getString(i))
    }
}
