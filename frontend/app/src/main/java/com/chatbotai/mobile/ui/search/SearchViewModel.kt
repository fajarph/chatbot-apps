package com.chatbotai.mobile.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatbotai.mobile.AppContainer
import com.chatbotai.mobile.data.ChatRepository
import com.chatbotai.mobile.data.model.MessageSearchHit
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val results: List<MessageSearchHit> = emptyList(),
    val hasSearched: Boolean = false,
)

/**
 * Pencarian pesan nyata lewat `GET /api/chats/search`, dengan debounce agar
 * setiap ketikan tidak memanggil backend.
 */
class SearchViewModel(private val repository: ChatRepository) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    fun onQueryChange(rawQuery: String) {
        _state.update { it.copy(query = rawQuery, error = null) }
        searchJob?.cancel()

        val query = rawQuery.trim()
        if (query.length < MIN_QUERY_LENGTH) {
            _state.update {
                it.copy(isLoading = false, results = emptyList(), hasSearched = false)
            }
            return
        }

        searchJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            _state.update { it.copy(isLoading = true) }

            when (val result = repository.search(query)) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        isLoading = false,
                        results = result.data,
                        hasSearched = true,
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        isLoading = false,
                        results = emptyList(),
                        hasSearched = true,
                        error = result.error.message,
                    )
                }
            }
        }
    }

    fun retry() = onQueryChange(_state.value.query)

    companion object {
        private const val MIN_QUERY_LENGTH = 2
        private const val DEBOUNCE_MS = 350L

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SearchViewModel(container.chatRepository) }
        }
    }
}
