package com.nutriobox.dutyallocation.data.admin

/** A user as seen in the admin screen. */
data class ManagedUser(
    val username: String,
    val displayName: String,
    val appKeys: Set<String>
)

/**
 * User administration, available to admins (users with the 'user_admin' app
 * key). Every call carries the admin's session token, which the backend checks.
 */
interface AdminRepository {
    suspend fun listUsers(token: String): List<ManagedUser>

    /** Create or update a user. Empty [password] keeps the existing one. */
    suspend fun saveUser(
        token: String,
        username: String,
        displayName: String,
        password: String,
        appKeys: Set<String>
    )

    suspend fun deleteUser(token: String, username: String)
}
