package com.nutriobox.dutyallocation.data.auth

/** A signed-in user of Sukhna Ops and the app tiles they may open. */
data class User(
    val username: String,
    val displayName: String,
    /** App keys this user can access, e.g. "duty_allocation", "user_admin". */
    val allowedAppKeys: Set<String>,
    /** Session token issued at login; proves admin actions. Null in local mode. */
    val token: String? = null
) {
    val isAdmin: Boolean get() = "user_admin" in allowedAppKeys
}
