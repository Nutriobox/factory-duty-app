package com.nutriobox.dutyallocation.data.auth

import kotlinx.coroutines.flow.StateFlow

sealed interface LoginResult {
    data object Success : LoginResult
    data class Error(val message: String) : LoginResult
}

/**
 * Authentication + the current session.
 *
 * The UI talks only to this interface. The current implementation is local
 * (seeded users, below); a Supabase-backed implementation can drop in to read
 * users and their per-app access from the `users` / `user_app_access` tables,
 * with no UI changes.
 */
interface AuthRepository {
    /** The signed-in user, or null when logged out. Drives which screen shows. */
    val currentUser: StateFlow<User?>

    suspend fun login(username: String, password: String): LoginResult

    fun logout()
}
