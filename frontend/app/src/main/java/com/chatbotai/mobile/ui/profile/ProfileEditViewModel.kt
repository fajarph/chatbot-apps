package com.chatbotai.mobile.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatbotai.mobile.AppContainer
import com.chatbotai.mobile.data.auth.AuthRepository
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileSaved(
    val name: String,
    val email: String,
    val focus: String,
)

data class ProfileEditUiState(
    val isSaving: Boolean = false,
    val error: String? = null,
    val saved: ProfileSaved? = null,
)

/** Menyimpan nama/email ke backend; `focus` tetap lokal (belum ada kolomnya). */
class ProfileEditViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileEditUiState())
    val state: StateFlow<ProfileEditUiState> = _state.asStateFlow()

    fun save(name: String, email: String, focus: String) {
        if (_state.value.isSaving) return

        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            when (val result = authRepository.updateProfile(name, email)) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        isSaving = false,
                        saved = ProfileSaved(
                            name = result.data.name.orEmpty(),
                            email = result.data.email.orEmpty(),
                            focus = focus,
                        ),
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isSaving = false, error = result.error.message)
                }
            }
        }
    }

    fun consumeSaved() {
        _state.update { it.copy(saved = null) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { ProfileEditViewModel(container.authRepository) }
        }
    }
}
