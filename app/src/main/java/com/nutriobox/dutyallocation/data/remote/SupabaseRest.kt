package com.nutriobox.dutyallocation.data.remote

import com.nutriobox.dutyallocation.data.auth.SupabaseConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Minimal Supabase PostgREST client for calling SECURITY DEFINER RPCs. */
object SupabaseRest {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json".toMediaType()

    /** GET `/rest/v1/<path>` (PostgREST query); returns the response text or throws. */
    fun get(path: String): String {
        val request = Request.Builder()
            .url("${SupabaseConfig.url}/rest/v1/$path")
            .addHeader("apikey", SupabaseConfig.anonKey)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.anonKey}")
            .get()
            .build()
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("GET $path failed (${resp.code}): $text")
            return text
        }
    }

    /** Calls `/rest/v1/rpc/<function>` with [body]; returns the response text or throws. */
    fun rpc(function: String, body: JSONObject): String {
        val request = Request.Builder()
            .url("${SupabaseConfig.url}/rest/v1/rpc/$function")
            .addHeader("apikey", SupabaseConfig.anonKey)
            .addHeader("Authorization", "Bearer ${SupabaseConfig.anonKey}")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()

        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("RPC $function failed (${resp.code}): $text")
            }
            return text
        }
    }
}
