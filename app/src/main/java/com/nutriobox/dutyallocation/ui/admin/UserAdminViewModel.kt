package com.nutriobox.dutyallocation.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nutriobox.dutyallocation.DutyApp
import com.nutriobox.dutyallocation.data.admin.AdminRepository
import com.nutriobox.dutyallocation.data.admin.ManagedUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Add/edit form shown as a dialog. `original` == null means a new user. */
data class EditorState(
    val original: String? = null,
    val username: String = "",
    val displayName: String = "",
    val password: String = "",
    val canDutyAllocation: Boolean = true,
    val canWashroom: Boolean = true,
    val isAdmin: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null
) {
    val isNew: Boolean get() = original == null
}

data class UserAdminUiState(
    val loading: Boolean = true,
    val users: List<ManagedUser> = emptyList(),
    val error: String? = null,
    val editor: EditorState? = null
)

class UserAdminViewModel(
    private val admin: AdminRepository,
    private val token: String?
) : ViewModel() {

    private val _state = MutableStateFlow(UserAdminUiState())
    val state: StateFlow<UserAdminUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val users = admin.listUsers(token.orEmpty())
                _state.update { it.copy(loading = false, users = users) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendly(e)) }
            }
        }
    }

    fun startAdd() = _state.update { it.copy(editor = EditorState()) }

    fun startEdit(user: ManagedUser) = _state.update {
        it.copy(
            editor = EditorState(
                original = user.username,
                username = user.username,
                displayName = user.displayName,
                canDutyAllocation = "duty_allocation" in user.appKeys,
                canWashroom = "washroom_break" in user.appKeys,
                isAdmin = "user_admin" in user.appKeys
            )
        )
    }

    fun cancelEditor() = _state.update { it.copy(editor = null) }

    private fun updateEditor(block: (EditorState) -> EditorState) =
        _state.update { s -> s.editor?.let { s.copy(editor = block(it).copy(error = null)) } ?: s }

    fun onUsername(v: String) = updateEditor { it.copy(username = v) }
    fun onDisplayName(v: String) = updateEditor { it.copy(displayName = v) }
    fun onPassword(v: String) = updateEditor { it.copy(password = v) }
    fun onDutyAllocation(v: Boolean) = updateEditor { it.copy(canDutyAllocation = v) }
    fun onWashroom(v: Boolean) = updateEditor { it.copy(canWashroom = v) }
    fun onAdmin(v: Boolean) = updateEditor { it.copy(isAdmin = v) }

    fun save() {
        val e = _state.value.editor ?: return
        if (e.username.isBlank() || e.displayName.isBlank()) {
            _state.update { it.copy(editor = e.copy(error = "Username and name are required.")) }
            return
        }
        if (e.isNew && e.password.isBlank()) {
            _state.update { it.copy(editor = e.copy(error = "Set a password for a new user.")) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(editor = e.copy(saving = true, error = null)) }
            try {
                val keys = buildSet {
                    if (e.canDutyAllocation) add("duty_allocation")
                    if (e.canWashroom) add("washroom_break")
                    if (e.isAdmin) add("user_admin")
                }
                admin.saveUser(token.orEmpty(), e.username.trim(), e.displayName.trim(), e.password, keys)
                _state.update { it.copy(editor = null) }
                refresh()
            } catch (ex: Exception) {
                _state.update { it.copy(editor = e.copy(saving = false, error = friendly(ex))) }
            }
        }
    }

    fun delete(user: ManagedUser) {
        viewModelScope.launch {
            try {
                admin.deleteUser(token.orEmpty(), user.username)
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(error = friendly(e)) }
            }
        }
    }

    private fun friendly(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            "not authorized" in msg -> "You're not authorized to manage users."
            "duplicate key" in msg -> "That username is already taken."
            else -> "Couldn't reach the server. Check your connection."
        }
    }

    companion object {
        fun factory(app: DutyApp) = viewModelFactory {
            initializer {
                UserAdminViewModel(app.adminRepository, app.authRepository.currentUser.value?.token)
            }
        }
    }
}
