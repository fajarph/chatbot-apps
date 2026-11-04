package com.chatbotai.mobile.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatbotai.mobile.AppContainer
import com.chatbotai.mobile.data.auth.AuthRepository
import com.chatbotai.mobile.data.auth.UserSession
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val isSuccess: Boolean = false,
)

class AuthViewModel(private val authRepository: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    fun login(email: String, password: String) = submit {
        authRepository.login(email.trim(), password)
    }

    fun register(name: String, email: String, password: String) = submit {
        authRepository.register(name.trim(), email.trim(), password)
    }

    fun clearError() {
        if (_state.value.error != null) {
            _state.value = _state.value.copy(error = null)
        }
    }

    fun consumeSuccess() {
        _state.value = AuthUiState()
    }

    private fun submit(block: suspend () -> ApiResult<UserSession>) {
        if (_state.value.isLoading) return
        viewModelScope.launch {
            _state.value = AuthUiState(isLoading = true)
            _state.value = when (val result = block()) {
                is ApiResult.Success -> AuthUiState(isSuccess = true)
                is ApiResult.Failure -> AuthUiState(error = result.error.message)
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { AuthViewModel(container.authRepository) }
        }
    }
}
