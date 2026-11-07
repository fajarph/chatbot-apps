package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.ChatReply
import com.chatbotai.mobile.data.model.MessageReference
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.data.remote.ChatApi
import com.chatbotai.mobile.data.remote.ChatRequestDto
import com.chatbotai.mobile.data.remote.ReferenceDto
import com.chatbotai.mobile.data.remote.apiCall

/**
 * Adapter ke chat API sungguhan. Membuat session secara lazy bila belum ada,
 * lalu mengirim pesan. Kegagalan membuat session mengembalikan [ChatOutcome.Failure]
 * dengan `sessionId = null`; kegagalan mengirim tetap membawa `sessionId`.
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
}

private fun ReferenceDto.toModel(): MessageReference = MessageReference(
    materialTitle = materialTitle,
    displayLabel = displayLabel,
    slideNumbers = slideNumbers.orEmpty(),
)
