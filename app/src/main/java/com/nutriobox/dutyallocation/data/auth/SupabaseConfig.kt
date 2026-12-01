package com.nutriobox.dutyallocation.data.auth

import com.nutriobox.dutyallocation.BuildConfig

/**
 * Supabase connection, injected from local.properties at build time. When blank
 * the app falls back to local demo logins, so it still runs with no backend.
 */
object SupabaseConfig {
    val url: String = BuildConfig.SUPABASE_URL.trimEnd('/')
    val anonKey: String = BuildConfig.SUPABASE_ANON_KEY
    val isConfigured: Boolean = url.isNotBlank() && anonKey.isNotBlank()
}
