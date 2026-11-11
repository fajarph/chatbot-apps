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
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.data.model.MessageRole
import com.chatbotai.mobile.data.model.currentSessionLabels
import com.chatbotai.mobile.data.model.toChatFailure
import com.chatbotai.mobile.data.remote.ApiError
import com.chatbotai.mobile.data.remote.ApiResult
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
    val sourceExpanded: Boolean = false,
    val title: String = "New conversation",
    val meta: String = "Today",
    val draft: String = "",
    val sessionId: Long? = null,
    /** Riwayat sesi dari `GET /api/chats`; dipakai sidebar dan layar riwayat. */
    val sessions: List<ChatSession> = emptyList(),
    val isLoadingSessions: Boolean = false,
    /** Sesi yang sedang dihapus; UI menonaktifkan tombolnya selama proses. */
    val deletingSessionId: Long? = null,
    /** Kegagalan memuat/menghapus riwayat, ditampilkan sebagai banner di layar riwayat. */
    val historyError: String? = null,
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
    private var historyJob: Job? = null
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
        // Daftar sesi tetap: sidebar dan layar riwayat tidak ikut kosong.
        _uiState.update { state -> ChatUiState(sessions = state.sessions) }
    }

    /** Memuat ulang daftar sesi dari backend (`GET /api/chats`). */
    fun refreshSessions() {
        if (historyJob?.isActive == true) return
        _uiState.update { it.copy(isLoadingSessions = true, historyError = null) }
        historyJob = viewModelScope.launch {
            when (val result = repository.sessions()) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(isLoadingSessions = false, sessions = result.data)
                }
                is ApiResult.Failure -> _uiState.update {
                    it.copy(isLoadingSessions = false, historyError = result.error.message)
                }
            }
        }
    }

    /** Membuka sesi lama: pesan diambil dari backend, bukan dari mock. */
    fun openSession(session: ChatSession) {
        generationJob?.cancel()
        generationJob = null
        clientIds.clear()

        val meta = listOf(session.group, session.time)
            .filter { it.isNotBlank() }
            .joinToString(" · ")

        _uiState.update { state ->
            ChatUiState(
                isOpening = true,
                title = session.title,
                meta = meta.ifBlank { "Today" },
                sessionId = session.id,
                sessions = state.sessions,
            )
        }

        generationJob = viewModelScope.launch {
            // Animasi "Opening your space..." sengaja ditampilkan lebih dulu dan
            // ditahan sampai durasi minimumnya habis. Backend di LAN menjawab
            // < 0,5 detik, jadi tanpa penahanan ini layar pembuka hanya berkedip.
            val startedAt = System.nanoTime()
            val result = try {
                repository.messages(session.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // apiCall hanya memetakan HttpException/IOException. Kegagalan
                // lain (mis. parsing) tidak boleh membuat layar Opening menggantung.
                ApiResult.Failure(ApiError.Unknown(error))
            }
            val remainingMs = OPENING_MIN_MS - (System.nanoTime() - startedAt) / NANOS_PER_MS
            if (remainingMs > 0) delay(remainingMs)

            when (result) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(isOpening = false, messages = result.data)
                }
                is ApiResult.Failure -> _uiState.update { state ->
                    // Sesi hilang di server (mis. dihapus dari perangkat lain):
                    // kembali ke ruang kosong supaya pesan berikutnya membuat sesi
                    // baru, bukan menabrak 404 berulang.
                    ChatUiState(
                        sessions = if (result.error is ApiError.NotFound) {
                            state.sessions.filterNot { it.id == session.id }
                        } else {
                            state.sessions
                        },
                        historyError = if (result.error is ApiError.NotFound) {
                            "Percakapan tidak ditemukan. Mungkin sudah dihapus."
                        } else {
                            result.error.message
                        },
                    )
                }
            }
        }
    }

    /** Menghapus sesi (`DELETE /api/chats/:id`); `404` dianggap sudah terhapus. */
    fun deleteSession(sessionId: Long) {
        if (_uiState.value.deletingSessionId != null) return
        _uiState.update { it.copy(deletingSessionId = sessionId, historyError = null) }
        viewModelScope.launch {
            when (val result = repository.deleteSession(sessionId)) {
                is ApiResult.Success -> _uiState.update { dropSession(it, sessionId) }
                is ApiResult.Failure -> _uiState.update { state ->
                    if (result.error is ApiError.NotFound) {
                        // Sudah tidak ada di server: hilangkan dari daftar lokal.
                        dropSession(state, sessionId)
                    } else {
                        state.copy(
                            deletingSessionId = null,
                            historyError = result.error.message,
                        )
                    }
                }
            }
        }
    }

    fun clearHistoryError() {
        if (_uiState.value.historyError != null) {
            _uiState.update { it.copy(historyError = null) }
        }
    }

    /** Buang satu sesi dari daftar; bila sesi itu sedang terbuka, mulai ruang baru. */
    private fun dropSession(state: ChatUiState, sessionId: Long): ChatUiState {
        val remaining = state.sessions.filterNot { it.id == sessionId }
        return if (state.sessionId == sessionId) {
            ChatUiState(sessions = remaining)
        } else {
            state.copy(sessions = remaining, deletingSessionId = null, historyError = null)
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
                            // Judul final datang dari backend (maks. 50 karakter
                            // + "..."), bukan tebakan dari teks lokal.
                            title = outcome.reply.sessionTitle
                                ?.takeIf { it.isNotBlank() }
                                ?: state.title,
                            // Sidebar langsung benar tanpa menunggu refresh lagi.
                            sessions = mergeSession(
                                sessions = state.sessions,
                                sessionId = outcome.sessionId,
                                title = outcome.reply.sessionTitle,
                            ),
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

    /**
     * Menaruh sesi yang baru dipakai di urutan teratas daftar riwayat. Judul
     * mengikuti backend; bila backend tidak mengirim judul, pakai judul lokal
     * yang sudah ada agar baris tidak berubah sendiri.
     */
    private fun mergeSession(
        sessions: List<ChatSession>,
        sessionId: Long,
        title: String?,
    ): List<ChatSession> {
        val existing = sessions.firstOrNull { it.id == sessionId }
        val (group, time) = currentSessionLabels()
        val merged = ChatSession(
            id = sessionId,
            title = title?.takeIf { it.isNotBlank() } ?: existing?.title ?: "Chat Baru",
            group = group,
            time = time,
        )
        return listOf(merged) + sessions.filterNot { it.id == sessionId }
    }

    companion object {
        /**
         * Durasi minimum layar pembuka ("Opening your space...") saat membuka sesi
         * lama. Satu putaran `TypingDots` ~1 detik; 900 ms membuat animasinya
         * terlihat utuh tanpa membuat pengguna menunggu terlalu lama.
         */
        private const val OPENING_MIN_MS = 900L
        private const val NANOS_PER_MS = 1_000_000L

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { ChatViewModel(container.chatRepository) }
        }
    }
}
