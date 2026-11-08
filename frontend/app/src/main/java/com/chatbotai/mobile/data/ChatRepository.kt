package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.data.remote.ApiResult

/**
 * Source of assistant replies and chat history. The UI depends only on this
 * interface; the concrete implementation is chosen in [com.chatbotai.mobile.AppContainer].
 *
 * [send] memakai [ChatOutcome] karena kegagalan chat tampil inline di percakapan.
 * Riwayat (`sessions`/`messages`/`deleteSession`) mengembalikan [ApiResult] biasa:
 * kegagalannya ditampilkan sebagai pesan di layar riwayat, bukan sebagai bubble.
 */
interface ChatRepository {
    suspend fun send(sessionId: Long?, prompt: String, clientMessageId: String): ChatOutcome

    /** `GET /api/chats` — sesi milik user, urut terbaru. */
    suspend fun sessions(): ApiResult<List<ChatSession>>

    /** `GET /api/chats/:id` — pesan satu sesi, urut lama → baru. */
    suspend fun messages(sessionId: Long): ApiResult<List<ChatMessage>>

    /** `DELETE /api/chats/:id` — `404` bila sesi sudah tidak ada. */
    suspend fun deleteSession(sessionId: Long): ApiResult<Unit>
}
