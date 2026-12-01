package com.nutriobox.dutyallocation.data.admin

import com.nutriobox.dutyallocation.data.auth.SeedUsers

/**
 * In-memory user admin for local/offline mode (no Supabase). Changes are not
 * persisted — it just lets the screen work in the demo build.
 */
class LocalAdminRepository : AdminRepository {

    private val users = SeedUsers.all
        .map { ManagedUser(it.username, it.displayName, it.allowedAppKeys) }
        .toMutableList()

    override suspend fun listUsers(token: String): List<ManagedUser> =
        users.sortedBy { it.displayName }

    override suspend fun saveUser(
        token: String,
        username: String,
        displayName: String,
        password: String,
        appKeys: Set<String>
    ) {
        users.removeAll { it.username.equals(username, ignoreCase = true) }
        users.add(ManagedUser(username.trim().lowercase(), displayName, appKeys))
    }

    override suspend fun deleteUser(token: String, username: String) {
        users.removeAll { it.username.equals(username, ignoreCase = true) }
    }
}
