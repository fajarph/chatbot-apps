package com.chatbotai.mobile.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatbotai.mobile.AppContainer
import com.chatbotai.mobile.data.NotificationRepository
import com.chatbotai.mobile.data.model.UserNotification
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotificationsUiState(
    val items: List<UserNotification> = emptyList(),
    val unread: Int = 0,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class NotificationsViewModel(
    private val repository: NotificationRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(NotificationsUiState())
    val state: StateFlow<NotificationsUiState> = _state.asStateFlow()

    private var loadJobActive = false

    fun load(force: Boolean = false) {
        if (loadJobActive) return
        loadJobActive = true
        _state.update { it.copy(isLoading = true, error = null) }

        viewModelScope.launch {
            when (val result = repository.list()) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        isLoading = false,
                        items = result.data.items,
                        unread = result.data.unread,
                        error = null,
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isLoading = false, error = result.error.message)
                }
            }
            loadJobActive = false
        }
    }

    fun markRead(id: Long) {
        val current = _state.value
        val target = current.items.firstOrNull { it.id == id } ?: return
        if (target.isRead) return

        viewModelScope.launch {
            when (repository.markRead(id)) {
                is ApiResult.Success -> _state.update { state ->
                    state.copy(
                        items = state.items.map {
                            if (it.id == id) it.copy(isRead = true) else it
                        },
                        unread = (state.unread - 1).coerceAtLeast(0),
                    )
                }
                is ApiResult.Failure -> load(force = true)
            }
        }
    }

    fun markAllRead() {
        if (_state.value.unread == 0) return
        viewModelScope.launch {
            when (repository.markAllRead()) {
                is ApiResult.Success -> _state.update { state ->
                    state.copy(
                        items = state.items.map { it.copy(isRead = true) },
                        unread = 0,
                    )
                }
                is ApiResult.Failure -> load(force = true)
            }
        }
    }

    /** Dipakai saat logout agar notifikasi user sebelumnya tidak tertinggal. */
    fun clear() {
        _state.value = NotificationsUiState()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { NotificationsViewModel(container.notificationRepository) }
        }
    }
}
