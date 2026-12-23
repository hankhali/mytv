package io.github.hankhali.mytv.ui.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hankhali.mytv.data.AppError
import io.github.hankhali.mytv.data.api.ServerUrl
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.repo.ProfileRepository
import kotlinx.coroutines.launch

enum class LoginField { SERVER, USERNAME, PASSWORD }

sealed interface LoginState {
    /** [problem] is a missing field, shown under the form; [focus] is where the cursor should go. */
    data class Editing(val problem: String? = null, val focus: LoginField? = null) : LoginState
    data object Checking : LoginState
    data object Success : LoginState

    /** [detailsWrong] means "check what you typed" is the useful next step, rather than "try again". */
    data class Failed(val title: String, val message: String, val detailsWrong: Boolean, val focus: LoginField) : LoginState
}

/** [editId] is set when signing in again to an existing login (its fields are pre-filled). */
class LoginViewModel(private val profiles: ProfileRepository, private val editId: Long?) : ViewModel() {
    var server by mutableStateOf("")
        private set
    var username by mutableStateOf("")
    var password by mutableStateOf("")
    var name by mutableStateOf("")
    var state by mutableStateOf<LoginState>(LoginState.Editing())
        private set

    val isEditing: Boolean get() = editId != null

    /** The cleaned-up address we will actually use, shown when it differs from what was typed. */
    val fixedServer: String?
        get() {
            val typed = server.trim()
            if (typed.isEmpty()) return null
            val fixed = ServerUrl.parse(typed)?.server ?: return null
            return fixed.takeIf { it != typed }
        }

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

    fun onServerChange(text: String) {
        server = text
        // A full provider link was pasted: take the username and password from it too.
        val parsed = ServerUrl.parse(text) ?: return
        if (username.isBlank()) parsed.username?.let { username = it }
        if (password.isBlank()) parsed.password?.let { password = it }
    }

    fun submit() {
        val missing = when {
            server.isBlank() -> LoginField.SERVER to "Type the server address first."
            ServerUrl.parse(server) == null -> LoginField.SERVER to "That server address doesn't look complete. It usually looks like tv.example.com:8080"
            username.isBlank() -> LoginField.USERNAME to "Type your username."
            password.isBlank() -> LoginField.PASSWORD to "Type your password."
            else -> null
        }
        if (missing != null) {
            state = LoginState.Editing(missing.second, missing.first)
            return
        }
        state = LoginState.Checking
        viewModelScope.launch {
            appCatching { profiles.signIn(name, server, username, password, editId) }
                .onSuccess { state = LoginState.Success }
                .onFailure { e ->
                    val error = e as? AppError ?: AppError.Unknown()
                    val focus = when (error) {
                        is AppError.WrongLogin -> LoginField.USERNAME
                        else -> LoginField.SERVER
                    }
                    val detailsWrong = error is AppError.WrongLogin || error is AppError.InvalidServer ||
                        error is AppError.NotXtreamServer || error is AppError.ServerNotFound
                    state = LoginState.Failed(error.title, error.message ?: "Something went wrong. Try again.", detailsWrong, focus)
                }
        }
    }

    fun backToEditing(focus: LoginField? = null) {
        state = LoginState.Editing(focus = focus)
    }
}
