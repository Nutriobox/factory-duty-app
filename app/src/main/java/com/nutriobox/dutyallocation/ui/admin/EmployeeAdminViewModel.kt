package com.nutriobox.dutyallocation.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nutriobox.dutyallocation.DutyApp
import com.nutriobox.dutyallocation.data.admin.EmployeeAdminRepository
import com.nutriobox.dutyallocation.data.admin.EmployeeRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Add/edit form shown as a dialog. `original` == null means a new employee. */
data class EmpEditorState(
    val original: String? = null,
    val biometricId: String = "",
    val name: String = "",
    val department: String = "",
    val employeeCode: String = "",
    val saving: Boolean = false,
    val error: String? = null
) {
    val isNew: Boolean get() = original == null
}

data class EmployeeAdminUiState(
    val loading: Boolean = true,
    val query: String = "",
    val all: List<EmployeeRow> = emptyList(),
    val error: String? = null,
    val editor: EmpEditorState? = null
) {
    val filtered: List<EmployeeRow>
        get() {
            val q = query.trim().lowercase()
            if (q.isEmpty()) return all
            return all.filter {
                it.name.lowercase().contains(q) ||
                    it.biometricId.lowercase().contains(q) ||
                    it.department.lowercase().contains(q)
            }
        }
}

class EmployeeAdminViewModel(
    private val repo: EmployeeAdminRepository,
    private val token: String?
) : ViewModel() {

    private val _state = MutableStateFlow(EmployeeAdminUiState())
    val state: StateFlow<EmployeeAdminUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val rows = repo.list()
                _state.update { it.copy(loading = false, all = rows) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendly(e)) }
            }
        }
    }

    fun onQuery(v: String) = _state.update { it.copy(query = v) }

    fun startAdd() = _state.update { it.copy(editor = EmpEditorState()) }

    fun startEdit(row: EmployeeRow) = _state.update {
        it.copy(
            editor = EmpEditorState(
                original = row.biometricId,
                biometricId = row.biometricId,
                name = row.name,
                department = row.department,
                employeeCode = row.employeeCode
            )
        )
    }

    fun cancelEditor() = _state.update { it.copy(editor = null) }

    private fun updateEditor(block: (EmpEditorState) -> EmpEditorState) =
        _state.update { s -> s.editor?.let { s.copy(editor = block(it).copy(error = null)) } ?: s }

    fun onBiometricId(v: String) = updateEditor { it.copy(biometricId = v) }
    fun onName(v: String) = updateEditor { it.copy(name = v) }
    fun onDepartment(v: String) = updateEditor { it.copy(department = v) }
    fun onEmployeeCode(v: String) = updateEditor { it.copy(employeeCode = v) }

    fun save() {
        val e = _state.value.editor ?: return
        if (e.biometricId.isBlank() || e.name.isBlank()) {
            _state.update { it.copy(editor = e.copy(error = "Biometric ID and name are required.")) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(editor = e.copy(saving = true, error = null)) }
            try {
                repo.save(token.orEmpty(), e.biometricId.trim(), e.name.trim(), e.department.trim(), e.employeeCode.trim().ifBlank { null })
                _state.update { it.copy(editor = null) }
                refresh()
            } catch (ex: Exception) {
                _state.update { it.copy(editor = e.copy(saving = false, error = friendly(ex))) }
            }
        }
    }

    fun delete(row: EmployeeRow) {
        viewModelScope.launch {
            try {
                repo.delete(token.orEmpty(), row.biometricId)
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(error = friendly(e)) }
            }
        }
    }

    private fun friendly(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            "not authorized" in msg -> "You're not authorized to manage employees."
            else -> "Couldn't reach the server. Check your connection."
        }
    }

    companion object {
        fun factory(app: DutyApp) = viewModelFactory {
            initializer {
                EmployeeAdminViewModel(app.employeeAdminRepository, app.authRepository.currentUser.value?.token)
            }
        }
    }
}
