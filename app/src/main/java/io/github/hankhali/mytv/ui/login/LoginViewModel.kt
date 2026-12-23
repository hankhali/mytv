package io.github.hankhali.mytv.ui.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hankhali.mytv.data.api.AccountInfo
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.repo.ProfileRepository
import kotlinx.coroutines.launch

sealed interface LoginState {
    data class Editing(val problem: String?) : LoginState
    data object Checking : LoginState
    data class Success(val account: AccountInfo) : LoginState
    data class Failed(val message: String) : LoginState
}

/** [editId] is set when signing in again to an existing account (its fields are pre-filled). */
class LoginViewModel(private val profiles: ProfileRepository, private val editId: Long?) : ViewModel() {
    var server by mutableStateOf("")
    var username by mutableStateOf("")
    var password by mutableStateOf("")
    var name by mutableStateOf("")
    var state by mutableStateOf<LoginState>(LoginState.Editing(null))
        private set

    val isEditing: Boolean get() = editId != null

    init {
        if (editId != null) {
            viewModelScope.launch {
                val profile = profiles.get(editId) ?: return@launch
                name = profile.name
                server = profile.server
                profiles.credentialsOf(profile)?.let { username = it.username }
            }
        }
    }

    fun submit() {
        val problem = when {
            server.isBlank() -> "Enter the server address."
            username.isBlank() -> "Enter your username."
            password.isBlank() -> "Enter your password."
            else -> null
        }
        if (problem != null) {
            state = LoginState.Editing(problem)
            return
        }
        state = LoginState.Checking
        viewModelScope.launch {
            appCatching { profiles.signIn(name, server, username, password, editId) }
                .onSuccess { state = LoginState.Success(it.account) }
                .onFailure { state = LoginState.Failed(it.message ?: "Sign in failed. Try again.") }
        }
    }

    fun backToEditing() {
        state = LoginState.Editing(null)
    }
}
