package com.chatbotai.mobile.ui.profile

import android.net.Uri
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
    val isUploadingAvatar: Boolean = false,
    val avatarError: String? = null,
    /** Path avatar baru dari server; dikonsumsi setelah profil diperbarui. */
    val uploadedAvatarUrl: String? = null,
)

/** Menyimpan nama/email/fokus ke backend dan mengunggah foto profil. */
class ProfileEditViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileEditUiState())
    val state: StateFlow<ProfileEditUiState> = _state.asStateFlow()

    fun save(name: String, email: String, focus: String, initialFocus: String) {
        if (_state.value.isSaving) return

        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val result = authRepository.updateProfile(
                name = name,
                email = email,
                // Hanya kirim fokus kalau benar-benar diubah pengguna, supaya
                // nilai default tampilan tidak menimpa fokus tersimpan.
                focusCourse = focus.takeIf { it.isNotBlank() && it != initialFocus },
            )
            when (result) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        isSaving = false,
                        saved = ProfileSaved(
                            name = result.data.name.orEmpty(),
                            email = result.data.email.orEmpty(),
                            focus = result.data.focusCourse ?: focus,
                        ),
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isSaving = false, error = result.error.message)
                }
            }
        }
    }

    fun uploadAvatar(uri: Uri) {
        if (_state.value.isUploadingAvatar) return

        _state.update { it.copy(isUploadingAvatar = true, avatarError = null) }
        viewModelScope.launch {
            when (val result = authRepository.uploadAvatar(uri)) {
                is ApiResult.Success -> _state.update {
                    it.copy(isUploadingAvatar = false, uploadedAvatarUrl = result.data)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isUploadingAvatar = false, avatarError = result.error.message)
                }
            }
        }
    }

    fun consumeSaved() {
        _state.update { it.copy(saved = null) }
    }

    fun consumeUploadedAvatar() {
        _state.update { it.copy(uploadedAvatarUrl = null) }
    }

    fun consumeAvatarError() {
        _state.update { it.copy(avatarError = null) }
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
