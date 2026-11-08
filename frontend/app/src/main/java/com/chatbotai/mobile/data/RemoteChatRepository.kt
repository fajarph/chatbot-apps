package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.ChatReply
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.data.model.MessageReference
import com.chatbotai.mobile.data.model.MessageRole
import com.chatbotai.mobile.data.model.sessionLabels
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.data.remote.ChatApi
import com.chatbotai.mobile.data.remote.ChatRequestDto
import com.chatbotai.mobile.data.remote.MessageDto
import com.chatbotai.mobile.data.remote.ReferenceDto
import com.chatbotai.mobile.data.remote.SessionDto
import com.chatbotai.mobile.data.remote.apiCall

/**
 * Adapter ke chat API sungguhan. Membuat session secara lazy bila belum ada,
 * lalu mengirim pesan. Kegagalan membuat session mengembalikan [ChatOutcome.Failure]
 * dengan `sessionId = null`; kegagalan mengirim tetap membawa `sessionId`.
 *
 * Riwayat memakai endpoint yang sudah ada di PRD §6.4: tanpa preview, dan tanpa
 * sitasi pada pesan lama (keputusan #3).
 */
class RemoteChatRepository(
    private val api: ChatApi,
) : ChatRepository {

    override suspend fun send(sessionId: Long?, prompt: String, clientMessageId: String): ChatOutcome {
        var id = sessionId
        if (id == null) {
            when (val created = apiCall { api.createSession() }) {
                is ApiResult.Failure -> return ChatOutcome.Failure(created.error, null)
                is ApiResult.Success -> id = created.data.session.id
            }
        }

        return when (val result = apiCall { api.send(ChatRequestDto(id!!, prompt, clientMessageId)) }) {
            is ApiResult.Failure -> ChatOutcome.Failure(result.error, id)
            is ApiResult.Success -> ChatOutcome.Success(
                sessionId = id,
                reply = ChatReply(
                    reply = result.data.reply,
                    source = result.data.source,
                    sessionTitle = result.data.sessionTitle,
                    materialsUsed = result.data.materialsUsed.orEmpty(),
                    references = result.data.references.orEmpty().map { it.toModel() },
                ),
            )
        }
    }

    override suspend fun sessions(): ApiResult<List<ChatSession>> = apiCall {
        api.sessions().sessions.map { it.toModel() }
    }

    override suspend fun messages(sessionId: Long): ApiResult<List<ChatMessage>> = apiCall {
        api.sessionMessages(sessionId).messages.map { it.toModel() }
    }

    override suspend fun deleteSession(sessionId: Long): ApiResult<Unit> = apiCall {
        api.deleteSession(sessionId)
        Unit
    }
}

private fun ReferenceDto.toModel(): MessageReference = MessageReference(
    materialTitle = materialTitle,
    displayLabel = displayLabel,
    slideNumbers = slideNumbers.orEmpty(),
)

private fun SessionDto.toModel(): ChatSession {
    val (group, time) = sessionLabels(updatedAt)
    return ChatSession(
        id = id,
        title = title?.takeIf { it.isNotBlank() } ?: DEFAULT_SESSION_TITLE,
        group = group,
        time = time,
    )
}

private fun MessageDto.toModel(): ChatMessage = ChatMessage(
    role = if (sender == BOT_SENDER) MessageRole.Assistant else MessageRole.User,
    text = message,
)

/** Judul yang dipakai backend saat sesi baru dibuat (lihat chatController). */
private const val DEFAULT_SESSION_TITLE = "Chat Baru"

private const val BOT_SENDER = "bot"
