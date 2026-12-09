package com.chatbotai.mobile.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import android.net.Uri
import com.chatbotai.mobile.AppContainer
import com.chatbotai.mobile.data.ChatRepository
import com.chatbotai.mobile.data.MaterialRepository
import com.chatbotai.mobile.data.model.ChatFailure
import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.ChatStreamEvent
import com.chatbotai.mobile.data.model.RpsTopic
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.data.model.MessageRole
import com.chatbotai.mobile.data.model.currentSessionLabels
import com.chatbotai.mobile.data.model.toChatFailure
import com.chatbotai.mobile.data.remote.ApiError
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.data.remote.isReachable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatAttachment(
    val id: Long,
    val title: String,
    val type: String,
)

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isOpening: Boolean = false,
    val isThinking: Boolean = false,
    val sourceExpanded: Boolean = false,
    val title: String = "Percakapan baru",
    val meta: String = "Hari ini",
    val draft: String = "",
    val sessionId: Long? = null,
    /** Riwayat sesi dari `GET /api/chats`; dipakai sidebar dan layar riwayat. */
    val sessions: List<ChatSession> = emptyList(),
    val isLoadingSessions: Boolean = false,
    /** Sesi yang sedang dihapus; UI menonaktifkan tombolnya selama proses. */
    val deletingSessionId: Long? = null,
    /** Kegagalan memuat/menghapus riwayat, ditampilkan sebagai banner di layar riwayat. */
    val historyError: String? = null,
    /** Daftar topik RPS untuk pemilih topik. */
    val topics: List<RpsTopic> = emptyList(),
    val isLoadingTopics: Boolean = false,
    val topicsError: String? = null,
    /** Topik yang dipilih; dikirim sebagai `topicId` pada pesan berikutnya. */
    val selectedTopicId: Long? = null,
    val selectedTopicLabel: String? = null,
    /** Lampiran yang sudah diunggah untuk pesan berikutnya. */
    val attachments: List<ChatAttachment> = emptyList(),
    val isUploadingAttachment: Boolean = false,
    val attachmentError: String? = null,
) {
    val isEmpty: Boolean get() = messages.isEmpty() && !isOpening
    val hasFailure: Boolean get() = messages.any { it.failed }
}

class ChatViewModel(
    private val repository: ChatRepository,
    /** Pemeriksaan kesehatan server; `null` pada test/demo = dianggap tidak tersedia. */
    private val healthCheck: (suspend () -> Boolean)? = null,
    private val materialRepository: MaterialRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null
    private var historyJob: Job? = null
    private var recoveryJob: Job? = null
    private val clientIds = mutableMapOf<String, String>()

    fun updateDraft(value: String) {
        _uiState.update { it.copy(draft = value) }
    }

    fun send(prompt: String) {
        val text = prompt.trim()
        val current = _uiState.value
        if (text.isEmpty() || current.isThinking || current.isOpening || current.isUploadingAttachment) return

        val userMessage = ChatMessage(role = MessageRole.User, text = text)
        val clientId = UUID.randomUUID().toString()
        clientIds[userMessage.id] = clientId

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                draft = "",
                // Lampiran sudah tersimpan di backend; chip tidak perlu dibawa
                // ke pesan berikutnya.
                attachments = emptyList(),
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
            // Buang potongan jawaban yang belum selesai agar retry tidak
            // menghasilkan dua jawaban berbeda.
            val withoutStreaming = state.messages.filterNot { it.isStreaming }
            state.copy(
                isThinking = false,
                messages = withoutStreaming + ChatMessage(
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
        // Daftar sesi & topik tetap: sidebar dan pemilih topik tidak ikut kosong.
        _uiState.update { state ->
            ChatUiState(sessions = state.sessions, topics = state.topics)
        }
    }

    /** Memuat daftar topik RPS sekali; panggil ulang dengan `force = true` untuk retry. */
    fun loadTopics(force: Boolean = false) {
        val state = _uiState.value
        if (state.isLoadingTopics) return
        if (!force && state.topics.isNotEmpty()) return

        _uiState.update { it.copy(isLoadingTopics = true, topicsError = null) }
        viewModelScope.launch {
            when (val result = repository.topics()) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(isLoadingTopics = false, topics = result.data)
                }
                is ApiResult.Failure -> _uiState.update {
                    it.copy(isLoadingTopics = false, topicsError = result.error.message)
                }
            }
        }
    }

    /** `null` menghapus konteks topik. */
    fun selectTopic(topic: RpsTopic?) {
        _uiState.update {
            it.copy(
                selectedTopicId = topic?.id,
                selectedTopicLabel = topic?.label,
            )
        }
    }

    /** Upload lampiran (file/gambar) ke sesi aktif; sesi dibuat bila belum ada. */
    fun uploadAttachment(uri: Uri) {
        val materials = materialRepository
        if (materials == null) {
            _uiState.update { it.copy(attachmentError = "Upload tidak tersedia.") }
            return
        }
        if (_uiState.value.isUploadingAttachment) return

        _uiState.update { it.copy(isUploadingAttachment = true, attachmentError = null) }

        viewModelScope.launch {
            var sessionId = _uiState.value.sessionId

            if (sessionId == null) {
                when (val created = repository.createSession()) {
                    is ApiResult.Success -> {
                        sessionId = created.data
                        _uiState.update { it.copy(sessionId = created.data) }
                    }
                    is ApiResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isUploadingAttachment = false,
                                attachmentError = created.error.message,
                            )
                        }
                        return@launch
                    }
                }
            }

            when (val result = materials.upload(sessionId, uri)) {
                is ApiResult.Success -> _uiState.update { state ->
                    state.copy(
                        isUploadingAttachment = false,
                        sessionId = result.data.conversationId,
                        attachments = state.attachments + ChatAttachment(
                            id = result.data.material.id,
                            title = result.data.material.title,
                            type = result.data.material.fileType.orEmpty(),
                        ),
                    )
                }
                is ApiResult.Failure -> _uiState.update {
                    it.copy(
                        isUploadingAttachment = false,
                        attachmentError = result.error.message,
                    )
                }
            }
        }
    }

    fun removeAttachment(id: Long) {
        val materials = materialRepository ?: return
        _uiState.update { state ->
            state.copy(attachments = state.attachments.filterNot { it.id == id })
        }
        viewModelScope.launch { materials.delete(id) }
    }

    fun clearAttachmentError() {
        _uiState.update { it.copy(attachmentError = null) }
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
                meta = meta.ifBlank { "Hari ini" },
                sessionId = session.id,
                sessions = state.sessions,
                topics = state.topics,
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
                        topics = state.topics,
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

    /**
     * Dipanggil setiap aplikasi kembali ke foreground. Kalau backend/ngrok tadi
     * mati lalu menyala lagi, banner error dan kegagalan riwayat dibersihkan dan
     * balasan yang gagal dicoba ulang otomatis — tanpa force-close atau login ulang.
     */
    fun onAppForeground() {
        val check = healthCheck ?: return
        if (recoveryJob?.isActive == true) return
        recoveryJob = viewModelScope.launch {
            if (!check()) return@launch
            recoverAfterReconnect(shouldRetry = true)
        }
    }

    /**
     * Tombol "Coba lagi" pada banner riwayat: pastikan server hidup dulu,
     * baru muat ulang daftar sesi.
     */
    fun retryAfterReconnect() {
        val check = healthCheck
        if (check == null) {
            refreshSessions()
            return
        }
        if (recoveryJob?.isActive == true) return
        recoveryJob = viewModelScope.launch {
            if (!check()) {
                _uiState.update { it.copy(historyError = OFFLINE_MESSAGE) }
                return@launch
            }
            recoverAfterReconnect(shouldRetry = true)
        }
    }

    /**
     * Membersihkan jejak kegagalan transient lalu melanjutkan pekerjaan:
     * banner riwayat dihapus, sesi dimuat ulang, dan balasan terakhir yang gagal
     * dikirim ulang bila [shouldRetry] dan kegagalannya memang bisa diulang.
     */
    private suspend fun recoverAfterReconnect(shouldRetry: Boolean) {
        val state = _uiState.value
        var retried = false
        if (shouldRetry && !state.isThinking) {
            val failure = state.messages.lastOrNull { it.failed }?.failure
            if (failure.isRetryable()) {
                retry()
                retried = true
            } else if (failure != null && failure !is ChatFailure.Unauthorized) {
                // Error lama yang sudah basi (mis. server sudah pulih): bersihkan.
                _uiState.update { current ->
                    current.copy(messages = current.messages.filterNot { it.failed })
                }
            }
        }

        if (!retried) {
            _uiState.update { it.copy(historyError = null) }
            refreshSessions()
        }
    }

    private fun ChatFailure?.isRetryable(): Boolean = when (this) {
        ChatFailure.Offline, ChatFailure.ServerBusy -> true
        is ChatFailure.Other -> true
        else -> false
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
            ChatUiState(sessions = remaining, topics = state.topics)
        } else {
            state.copy(sessions = remaining, deletingSessionId = null, historyError = null)
        }
    }

    private fun requestReply(prompt: String, userMessageId: String) {
        val clientId = clientIds[userMessageId] ?: return
        val assistantId = UUID.randomUUID().toString()
        val topicId = _uiState.value.selectedTopicId
        _uiState.update { it.copy(isThinking = true) }

        generationJob = viewModelScope.launch {
            var started = false

            try {
                repository.stream(
                    sessionId = _uiState.value.sessionId,
                    prompt = prompt,
                    clientMessageId = clientId,
                    topicId = topicId,
                ).collect { event ->
                    when (event) {
                        is ChatStreamEvent.Delta -> {
                            if (!started) {
                                started = true
                                _uiState.update { state ->
                                    state.copy(
                                        // Teks pertama sudah datang: ganti indikator
                                        // "thinking" dengan bubble yang tumbuh.
                                        isThinking = false,
                                        messages = state.messages + ChatMessage(
                                            id = assistantId,
                                            role = MessageRole.Assistant,
                                            text = event.text,
                                            isStreaming = true,
                                        ),
                                    )
                                }
                            } else {
                                _uiState.update { state ->
                                    state.copy(
                                        messages = state.messages.map { message ->
                                            if (message.id == assistantId) {
                                                message.copy(
                                                    text = message.text + event.text,
                                                    isStreaming = true,
                                                )
                                            } else {
                                                message
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        is ChatStreamEvent.Done -> _uiState.update { state ->
                            val assistant = ChatMessage(
                                id = assistantId,
                                role = MessageRole.Assistant,
                                text = event.reply,
                                source = event.source,
                                references = event.references,
                                materialsUsed = event.materialsUsed,
                                images = event.images,
                                isStreaming = false,
                            )
                            state.copy(
                                isThinking = false,
                                sessionId = event.sessionId,
                                title = event.sessionTitle
                                    ?.takeIf { it.isNotBlank() }
                                    ?: state.title,
                                sessions = mergeSession(
                                    sessions = state.sessions,
                                    sessionId = event.sessionId,
                                    title = event.sessionTitle,
                                ),
                                messages = if (state.messages.any { it.id == assistantId }) {
                                    state.messages.map {
                                        if (it.id == assistantId) assistant else it
                                    }
                                } else {
                                    state.messages + assistant
                                },
                            )
                        }

                        is ChatStreamEvent.Failure -> {
                            val failure = event.error.toChatFailure()
                            _uiState.update { state ->
                                state.copy(
                                    isThinking = false,
                                    // 404: sesi hilang, retry akan membuat sesi baru.
                                    sessionId = if (failure is ChatFailure.SessionMissing) {
                                        null
                                    } else {
                                        event.sessionId ?: state.sessionId
                                    },
                                    // Buang potongan agar retry tidak menumpuk jawaban.
                                    messages = state.messages.filterNot { it.id == assistantId }
                                        + ChatMessage(
                                            role = MessageRole.Assistant,
                                            text = "",
                                            failure = failure,
                                        ),
                                )
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("ChatViewModel", "Gagal memproses stream", error)
                _uiState.update { state ->
                    state.copy(
                        isThinking = false,
                        messages = state.messages.filterNot { it.id == assistantId }
                            + ChatMessage(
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
        private const val OFFLINE_MESSAGE = "Server belum bisa dihubungi. Periksa koneksi lalu coba lagi."

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    repository = container.chatRepository,
                    healthCheck = { container.apiClient.health.isReachable() },
                    materialRepository = container.materialRepository,
                )
            }
        }
    }
}
