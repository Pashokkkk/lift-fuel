package com.example.liftfuel.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.AuthError
import com.example.liftfuel.data.auth.AuthResult
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.seed.DatabaseSeeder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthMode { LOGIN, REGISTER }

data class AuthUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    val login: String = "",
    val displayName: String = "",
    val password: String = "",
    val error: AuthError? = null,
    val isSubmitting: Boolean = false,
    /** Debug builds have a demo account; the screen offers to fill it in. */
    val showDemoHint: Boolean = false,
) {
    val canSubmit: Boolean
        get() = !isSubmitting && login.isNotBlank() && password.isNotEmpty() &&
            (mode == AuthMode.LOGIN || displayName.isNotBlank())
}

/** Login / registration screen. The password lives only in memory and is cleared after use. */
class AuthViewModel(
    private val session: SessionRepository,
    showDemoHint: Boolean,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState(showDemoHint = showDemoHint))
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun setMode(mode: AuthMode) = _uiState.update { it.copy(mode = mode, error = null) }

    fun onLoginChange(text: String) =
        _uiState.update { it.copy(login = text.filterNot(Char::isWhitespace).take(MAX_LOGIN), error = null) }

    fun onNameChange(text: String) = _uiState.update { it.copy(displayName = text.take(MAX_NAME), error = null) }

    fun onPasswordChange(text: String) = _uiState.update { it.copy(password = text.take(MAX_PASSWORD), error = null) }

    fun fillDemoAccount() = _uiState.update {
        it.copy(
            mode = AuthMode.LOGIN,
            login = DatabaseSeeder.DEMO_LOGIN,
            password = DatabaseSeeder.DEMO_PASSWORD,
            error = null,
        )
    }

    fun submit() {
        val state = _uiState.value
        if (!state.canSubmit) return
        if (state.mode == AuthMode.REGISTER) {
            SessionRepository.validateRegistration(state.login, state.displayName, state.password)?.let { error ->
                _uiState.update { it.copy(error = error) }
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null) }
            val result = when (state.mode) {
                AuthMode.LOGIN -> session.login(state.login, state.password)
                AuthMode.REGISTER -> session.register(state.login, state.displayName, state.password)
            }
            _uiState.update {
                when (result) {
                    // The root ViewModel switches screens; clear the form for the next logout.
                    is AuthResult.Success -> AuthUiState(showDemoHint = it.showDemoHint)
                    is AuthResult.Failure -> it.copy(isSubmitting = false, error = result.error, password = "")
                }
            }
        }
    }

    private companion object {
        const val MAX_LOGIN = 30
        const val MAX_NAME = 40
        const val MAX_PASSWORD = 64
    }
}
