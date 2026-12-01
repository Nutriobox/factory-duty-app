package com.nutriobox.dutyallocation.data.auth

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Auth backed by the Supabase `app_login` RPC (see supabase/schema.sql). The
 * password is verified server-side; the app only ever sends it and receives the
 * user + their allowed app keys. The session is cached in prefs so the user
 * stays signed in across restarts without another network call.
 */
class SupabaseAuthRepository(context: Context) : AuthRepository {

    private val prefs = context.getSharedPreferences("sukhna_auth", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _currentUser = MutableStateFlow(restoreSession())
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    override suspend fun login(username: String, password: String): LoginResult =
        withContext(Dispatchers.IO) {
            val payload = JSONObject()
                .put("p_username", username.trim())
                .put("p_password", password)
                .toString()
                .toRequestBody(JSON)

            val request = Request.Builder()
                .url("${SupabaseConfig.url}/rest/v1/rpc/app_login")
                .addHeader("apikey", SupabaseConfig.anonKey)
                .addHeader("Authorization", "Bearer ${SupabaseConfig.anonKey}")
                .addHeader("Content-Type", "application/json")
                .post(payload)
                .build()

            try {
                client.newCall(request).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext LoginResult.Error("Sign-in failed (${resp.code}).")
                    }
                    val rows = JSONArray(text)
                    if (rows.length() == 0) {
                        return@withContext LoginResult.Error("Invalid username or password.")
                    }
                    val user = parseUser(rows.getJSONObject(0))
                    persistSession(user)
                    _currentUser.value = user
                    LoginResult.Success
                }
            } catch (e: Exception) {
                LoginResult.Error("Can't reach the server. Check your connection.")
            }
        }

    override fun logout() {
        prefs.edit().remove(KEY_SESSION).apply()
        _currentUser.value = null
    }

    private fun parseUser(obj: JSONObject): User {
        val username = obj.getString("username")
        val display = obj.optString("display_name", username)
        val keysJson = obj.optJSONArray("app_keys")
        val keys = buildSet {
            if (keysJson != null) for (i in 0 until keysJson.length()) add(keysJson.getString(i))
        }
        val token = obj.optString("token").ifBlank { null }
        return User(username, display, keys, token)
    }

    private fun persistSession(user: User) {
        val json = JSONObject()
            .put("username", user.username)
            .put("display_name", user.displayName)
            .put("app_keys", JSONArray(user.allowedAppKeys.toList()))
            .put("token", user.token ?: "")
        prefs.edit().putString(KEY_SESSION, json.toString()).apply()
    }

    private fun restoreSession(): User? {
        val saved = prefs.getString(KEY_SESSION, null) ?: return null
        return try {
            parseUser(JSONObject(saved))
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        val JSON = "application/json".toMediaType()
        const val KEY_SESSION = "supabase_session"
    }
}
