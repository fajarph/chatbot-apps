package com.chatbotai.mobile.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatbotai.mobile.AppContainer
import com.chatbotai.mobile.data.ChatRepository
import com.chatbotai.mobile.data.model.ChatFailure
import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.Conversation
import com.chatbotai.mobile.data.model.MessageRole
import com.chatbotai.mobile.data.model.toChatFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isOpening: Boolean = false,
    val isThinking: Boolean = false,
    val sourceExpanded: Boolean = false,
    val title: String = "New conversation",
    val meta: String = "Today",
    val draft: String = "",
    val sessionId: Long? = null,
) {
    val isEmpty: Boolean get() = messages.isEmpty() && !isOpening
    val hasFailure: Boolean get() = messages.any { it.failed }
}

class ChatViewModel(
    private val repository: ChatRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null
    private val clientIds = mutableMapOf<String, String>()

    fun updateDraft(value: String) {
        _uiState.update { it.copy(draft = value) }
    }

    fun send(prompt: String) {
        val text = prompt.trim()
        val current = _uiState.value
        if (text.isEmpty() || current.isThinking || current.isOpening) return

        val userMessage = ChatMessage(role = MessageRole.User, text = text)
        val clientId = UUID.randomUUID().toString()
        clientIds[userMessage.id] = clientId

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                draft = "",
                title = if (it.messages.isEmpty()) text.take(48) else it.title,
            )
        }
        requestReply(text, userMessage.id)
    }

    fun retry() {
        val state = _uiState.value
        // Jaga single-flight: dua tap cepat sebelum recomposition bisa membuat
        // dua sesi terpisah dengan clientMessageId yang sama (indeks unik backend
        // tidak bisa mencegah duplikasi lintas session_id).
        if (state.isThinking || state.isOpening) return
        val lastFailure = state.messages.lastOrNull { it.failed }?.failure
        // 401 harus diarahkan ke login; jangan tawarkan retry yang pasti gagal lagi.
        if (lastFailure is ChatFailure.Unauthorized) return
        val lastUser = state.messages.lastOrNull { it.role == MessageRole.User } ?: return
        _uiState.update { current ->
            current.copy(messages = current.messages.filterNot { it.failed })
        }
        requestReply(lastUser.text, lastUser.id)
    }

    fun stopGenerating() {
        // Aman saat tidak ada request yang berjalan: jangan menambah bubble
        // "dihentikan" ke percakapan yang sedang diam.
        if (!_uiState.value.isThinking) return
        generationJob?.cancel()
        generationJob = null
        _uiState.update { state ->
            state.copy(
                isThinking = false,
                messages = state.messages + ChatMessage(
                    role = MessageRole.Assistant,
                    text = "",
                    failure = ChatFailure.Cancelled,
                ),
            )
        }
    }

    fun toggleSource() {
        _uiState.update { it.copy(sourceExpanded = !it.sourceExpanded) }
    }

    fun newChat() {
        generationJob?.cancel()
        generationJob = null
        clientIds.clear()
        _uiState.value = ChatUiState()
    }

    fun openConversation(conversation: Conversation) {
        generationJob?.cancel()
        generationJob = null
        clientIds.clear()
        _uiState.value = ChatUiState(
            isOpening = true,
            title = conversation.title,
            meta = conversation.group,
        )
        generationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isOpening = false,
                    messages = conversation.thread,
                )
            }
        }
    }

    private fun requestReply(prompt: String, userMessageId: String) {
        val clientId = clientIds[userMessageId] ?: return
        val replyId = UUID.randomUUID().toString()
        _uiState.update { it.copy(isThinking = true) }

        generationJob = viewModelScope.launch {
            try {
                val outcome = repository.send(
                    sessionId = _uiState.value.sessionId,
                    prompt = prompt,
                    clientMessageId = clientId,
                )
                when (outcome) {
                    is ChatOutcome.Success -> _uiState.update { state ->
                        state.copy(
                            isThinking = false,
                            sessionId = outcome.sessionId,
                            messages = state.messages + ChatMessage(
                                id = replyId,
                                role = MessageRole.Assistant,
                                text = outcome.reply.reply,
                                source = outcome.reply.source,
                                references = outcome.reply.references,
                                materialsUsed = outcome.reply.materialsUsed,
                            ),
                        )
                    }
                    is ChatOutcome.Failure -> {
                        val failure = outcome.error.toChatFailure()
                        _uiState.update { state ->
                            state.copy(
                                isThinking = false,
                                // 404 berarti sesi sudah tidak dikenal; kosongkan
                                // sessionId supaya retry membuat sesi baru.
                                sessionId = if (failure is ChatFailure.SessionMissing) {
                                    null
                                } else {
                                    outcome.sessionId ?: state.sessionId
                                },
                                messages = state.messages + ChatMessage(
                                    id = replyId,
                                    role = MessageRole.Assistant,
                                    text = "",
                                    failure = failure,
                                ),
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Kegagalan tak terduga di luar apiCall: sessionId mungkin belum
                // diketahui di jalur ini (outcome tidak sempat dikembalikan).
                // Bubble gagal tetap ditampilkan supaya pengguna bisa retry.
                android.util.Log.e(
                    "ChatViewModel",
                    "Gagal memproses balasan; sessionId mungkin belum diketahui.",
                    error,
                )
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages + ChatMessage(
                            id = replyId,
                            role = MessageRole.Assistant,
                            text = "",
                            failure = ChatFailure.Other(error.message),
                        ),
                    )
                }
            } finally {
                _uiState.update { it.copy(isThinking = false) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { ChatViewModel(container.chatRepository) }
        }
    }
}
