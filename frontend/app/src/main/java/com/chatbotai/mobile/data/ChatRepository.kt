package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.data.model.ChatStreamEvent
import com.chatbotai.mobile.data.model.MessageSearchHit
import com.chatbotai.mobile.data.model.RpsTopic
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.flow.Flow

/**
 * Source of assistant replies and chat history. The UI depends only on this
 * interface; the concrete implementation is chosen in [com.chatbotai.mobile.AppContainer].
 *
 * [send] memakai [ChatOutcome] karena kegagalan chat tampil inline di percakapan.
 * Riwayat (`sessions`/`messages`/`deleteSession`) mengembalikan [ApiResult] biasa:
 * kegagalannya ditampilkan sebagai pesan di layar riwayat, bukan sebagai bubble.
 */
interface ChatRepository {
    suspend fun send(
        sessionId: Long?,
        prompt: String,
        clientMessageId: String,
        topicId: Long? = null,
    ): ChatOutcome

    /** `GET /api/chats` — sesi milik user, urut terbaru. */
    suspend fun sessions(): ApiResult<List<ChatSession>>

    /** `POST /api/chats/new` — buat sesi baru (dipakai upload lampiran sebelum chat). */
    suspend fun createSession(): ApiResult<Long>

    /** `GET /api/chats/:id` — pesan satu sesi, urut lama → baru. */
    suspend fun messages(sessionId: Long): ApiResult<List<ChatMessage>>

    /** `DELETE /api/chats/:id` — `404` bila sesi sudah tidak ada. */
    suspend fun deleteSession(sessionId: Long): ApiResult<Unit>

    /** `GET /api/chats/search` — cari pesan di seluruh sesi milik user. */
    suspend fun search(query: String): ApiResult<List<MessageSearchHit>>

    /** `GET /api/topics` — daftar topik RPS untuk pemilih topik. */
    suspend fun topics(): ApiResult<List<RpsTopic>>

    /** `POST /api/chat/stream` — jawaban AI token-per-token (SSE). */
    fun stream(
        sessionId: Long?,
        prompt: String,
        clientMessageId: String,
        topicId: Long? = null,
    ): Flow<ChatStreamEvent>
}
