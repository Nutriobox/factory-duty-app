package com.nutriobox.dutyallocation.data.auth

/**
 * Demo accounts for the local build so login can be used before Supabase is
 * wired. Replace with Supabase-managed users later. App keys must match
 * AppModule.key (currently only "duty_allocation").
 *
 * Demo logins (change before real use):
 *   username: admin       password: sukhna@admin1
 *   username: supervisor  password: sukhna@sup1
 */
internal object SeedUsers {

    data class Record(
        val username: String,
        val password: String,
        val displayName: String,
        val allowedAppKeys: Set<String>
    ) {
        fun toUser() = User(username, displayName, allowedAppKeys, token = "local")
    }

    val all: List<Record> = listOf(
        Record("admin", "sukhna@admin1", "Administrator", setOf("duty_allocation", "washroom_break", "user_admin", "stock_issue", "pmr")),
        Record("supervisor", "sukhna@sup1", "Line Supervisor", setOf("duty_allocation", "washroom_break", "stock_issue", "pmr")),
    )

    fun find(username: String): Record? =
        all.firstOrNull { it.username.equals(username.trim(), ignoreCase = true) }
}
