package com.nutriobox.dutyallocation.data.auth

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local auth against [SeedUsers], with the signed-in user remembered across app
 * restarts via SharedPreferences.
 */
class LocalAuthRepository(context: Context) : AuthRepository {

    private val prefs = context.getSharedPreferences("sukhna_auth", Context.MODE_PRIVATE)

    private val _currentUser = MutableStateFlow(restoreSession())
    override val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private fun restoreSession(): User? {
        val saved = prefs.getString(KEY_USER, null) ?: return null
        return SeedUsers.find(saved)?.toUser()
    }

    override suspend fun login(username: String, password: String): LoginResult {
        val record = SeedUsers.find(username)
            ?: return LoginResult.Error("No account found for that username.")
        if (record.password != password) {
            return LoginResult.Error("Incorrect password.")
        }
        prefs.edit().putString(KEY_USER, record.username).apply()
        _currentUser.value = record.toUser()
        return LoginResult.Success
    }

    override fun logout() {
        prefs.edit().remove(KEY_USER).apply()
        _currentUser.value = null
    }

    private companion object {
        const val KEY_USER = "signed_in_username"
    }
}
