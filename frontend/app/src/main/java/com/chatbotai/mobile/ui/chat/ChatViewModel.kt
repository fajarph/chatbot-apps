package com.chatbotai.mobile.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chatbotai.mobile.data.ChatRepository
import com.chatbotai.mobile.data.MockChatRepository
import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.Conversation
import com.chatbotai.mobile.data.model.MessageRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val isGenerating: Boolean = false,
    val sourceExpanded: Boolean = false,
    val title: String = "New conversation",
    val meta: String = "Today",
    val draft: String = "",
) {
    val isEmpty: Boolean get() = messages.isEmpty() && !isOpening
    val hasFailure: Boolean get() = messages.any { it.failed }
}

class ChatViewModel(
    private val repository: ChatRepository = MockChatRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null

    fun updateDraft(value: String) {
        _uiState.update { it.copy(draft = value) }
    }

    fun send(prompt: String) {
        val text = prompt.trim()
        val current = _uiState.value
        if (text.isEmpty() || current.isGenerating || current.isThinking || current.isOpening) return

        _uiState.update {
            it.copy(
                messages = it.messages + ChatMessage(role = MessageRole.User, text = text),
                draft = "",
                title = if (it.messages.isEmpty()) text.take(48) else it.title,
            )
        }
        requestReply(text)
    }

    fun retry() {
        val state = _uiState.value
        val lastPrompt = state.messages.lastOrNull { it.role == MessageRole.User }?.text ?: return
        _uiState.update { current ->
            current.copy(messages = current.messages.filterNot { it.failed })
        }
        requestReply(lastPrompt)
    }

    fun stopGenerating() {
        generationJob?.cancel()
        generationJob = null
        _uiState.update { it.copy(isGenerating = false, isThinking = false) }
    }

    fun toggleSource() {
        _uiState.update { it.copy(sourceExpanded = !it.sourceExpanded) }
    }

    fun newChat() {
        generationJob?.cancel()
        generationJob = null
        _uiState.value = ChatUiState()
    }

    fun openConversation(conversation: Conversation) {
        generationJob?.cancel()
        generationJob = null
        _uiState.value = ChatUiState(
            isOpening = true,
            title = conversation.title,
            meta = conversation.group,
        )
        generationJob = viewModelScope.launch {
            delay(900)
            _uiState.update {
                it.copy(
                    isOpening = false,
                    messages = conversation.thread,
                )
            }
        }
    }

    private fun requestReply(prompt: String) {
        val replyId = UUID.randomUUID().toString()
        _uiState.update { it.copy(isThinking = true) }

        generationJob = viewModelScope.launch {
            try {
                val outcome = repository.send(
                    sessionId = null,
                    prompt = prompt,
                    clientMessageId = replyId,
                )
                when (outcome) {
                    is ChatOutcome.Success -> _uiState.update { state ->
                        state.copy(
                            isThinking = false,
                            messages = state.messages + ChatMessage(
                                id = replyId,
                                role = MessageRole.Assistant,
                                text = outcome.reply.reply,
                            ),
                        )
                    }
                    is ChatOutcome.Failure -> _uiState.update { state ->
                        state.copy(
                            isThinking = false,
                            messages = state.messages + ChatMessage(
                                id = replyId,
                                role = MessageRole.Assistant,
                                text = "",
                                failed = true,
                            ),
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map { message ->
                            if (message.id == replyId) {
                                message.copy(failed = true, text = "")
                            } else {
                                message
                            }
                        },
                    )
                }
            } finally {
                _uiState.update { it.copy(isGenerating = false, isThinking = false) }
            }
        }
    }
}
