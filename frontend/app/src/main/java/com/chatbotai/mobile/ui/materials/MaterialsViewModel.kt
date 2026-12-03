package com.chatbotai.mobile.ui.materials

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatbotai.mobile.AppContainer
import com.chatbotai.mobile.data.ChatRepository
import com.chatbotai.mobile.data.model.RpsTopic
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MaterialsUiState(
    val rpsTopics: List<RpsTopic> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
)

/** Daftar materi yang tercantum di RPS (satu baris per pertemuan). */
class MaterialsViewModel(
    private val chatRepository: ChatRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(MaterialsUiState())
    val state: StateFlow<MaterialsUiState> = _state.asStateFlow()

    fun load(force: Boolean = false) {
        val current = _state.value
        if (current.isLoading) return
        if (!force && current.rpsTopics.isNotEmpty()) return

        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = chatRepository.topics()) {
                is ApiResult.Success -> _state.update {
                    it.copy(isLoading = false, rpsTopics = result.data)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isLoading = false, error = result.error.message)
                }
            }
        }
    }

    fun retry() = load(force = true)

    fun topicById(id: Long): RpsTopic? =
        _state.value.rpsTopics.firstOrNull { it.id == id }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { MaterialsViewModel(container.chatRepository) }
        }
    }
}
