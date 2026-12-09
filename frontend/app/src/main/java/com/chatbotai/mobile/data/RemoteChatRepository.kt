package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.ChatImage
import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.ChatReply
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.data.model.ChatStreamEvent
import com.chatbotai.mobile.data.model.MessageReference
import com.chatbotai.mobile.data.model.MessageRole
import com.chatbotai.mobile.data.model.MessageSearchHit
import com.chatbotai.mobile.data.model.RpsTopic
import com.chatbotai.mobile.data.model.sessionLabels
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.data.remote.ApiClient
import com.chatbotai.mobile.data.remote.ApiError
import com.chatbotai.mobile.data.remote.ApiJson
import com.chatbotai.mobile.data.remote.ChatApi
import com.chatbotai.mobile.data.remote.ChatImageDto
import com.chatbotai.mobile.data.remote.ChatStreamEventDto
import com.chatbotai.mobile.data.remote.TopicApi
import com.chatbotai.mobile.data.remote.ChatRequestDto
import com.chatbotai.mobile.data.remote.MessageDto
import com.chatbotai.mobile.data.remote.ReferenceDto
import com.chatbotai.mobile.data.remote.SearchResultDto
import com.chatbotai.mobile.data.remote.SessionDto
import com.chatbotai.mobile.data.remote.TopicDto
import com.chatbotai.mobile.data.remote.apiCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.IOException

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
    private val topicApi: TopicApi,
    private val apiClient: ApiClient,
    /** Fokus belajar aktif; null = tidak ada pilihan tersimpan. */
    private val focusCourseProvider: () -> String? = { null },
) : ChatRepository {

    override suspend fun send(
        sessionId: Long?,
        prompt: String,
        clientMessageId: String,
        topicId: Long?,
    ): ChatOutcome {
        var id = sessionId
        if (id == null) {
            when (val created = apiCall { api.createSession() }) {
                is ApiResult.Failure -> return ChatOutcome.Failure(created.error, null)
                is ApiResult.Success -> id = created.data.session.id
            }
        }

        return when (val result = apiCall {
            api.send(
                ChatRequestDto(
                    sessionId = id!!,
                    message = prompt,
                    clientMessageId = clientMessageId,
                    topicId = topicId,
                    focusCourse = focusCourseProvider(),
                )
            )
        }) {
            is ApiResult.Failure -> ChatOutcome.Failure(result.error, id)
            is ApiResult.Success -> ChatOutcome.Success(
                sessionId = id,
                reply = ChatReply(
                    reply = result.data.reply,
                    source = result.data.source,
                    sessionTitle = result.data.sessionTitle,
                    materialsUsed = result.data.materialsUsed.orEmpty(),
                    references = result.data.references.orEmpty().map { it.toModel() },
                    images = result.data.images.orEmpty().map { it.toModel() },
                ),
            )
        }
    }

    override suspend fun sessions(): ApiResult<List<ChatSession>> = apiCall {
        api.sessions().sessions.map { it.toModel() }
    }

    override suspend fun createSession(): ApiResult<Long> = apiCall {
        api.createSession().session.id
    }

    override suspend fun messages(sessionId: Long): ApiResult<List<ChatMessage>> = apiCall {
        api.sessionMessages(sessionId).messages.map { it.toModel() }
    }

    override suspend fun deleteSession(sessionId: Long): ApiResult<Unit> = apiCall {
        api.deleteSession(sessionId)
        Unit
    }

    override suspend fun search(query: String): ApiResult<List<MessageSearchHit>> = apiCall {
        api.search(query).results.map { it.toModel() }
    }

    override suspend fun topics(): ApiResult<List<RpsTopic>> = apiCall {
        topicApi.topics().map { it.toModel() }
    }

    override fun stream(
        sessionId: Long?,
        prompt: String,
        clientMessageId: String,
        topicId: Long?,
    ): Flow<ChatStreamEvent> = channelFlow {
        var id = sessionId
        if (id == null) {
            when (val created = apiCall { api.createSession() }) {
                is ApiResult.Failure -> {
                    send(ChatStreamEvent.Failure(created.error, null))
                    return@channelFlow
                }
                is ApiResult.Success -> id = created.data.session.id
            }
        }

        val activeSessionId = id ?: run {
            send(ChatStreamEvent.Failure(ApiError.Unknown(), null))
            return@channelFlow
        }

        val body = ApiJson.encodeToString(
            ChatRequestDto(
                sessionId = activeSessionId,
                message = prompt,
                clientMessageId = clientMessageId,
                topicId = topicId,
                focusCourse = focusCourseProvider(),
            )
        )

        withContext(Dispatchers.IO) {
            try {
                apiClient.openChatStream(body).use { response ->
                    if (!response.isSuccessful) {
                        send(
                            ChatStreamEvent.Failure(
                                mapStreamHttpError(response.code),
                                activeSessionId,
                            )
                        )
                        return@use
                    }

                    val bodySource = response.body?.source()
                    if (bodySource == null) {
                        send(
                            ChatStreamEvent.Failure(
                                ApiError.Unknown(IOException("Respons stream kosong")),
                                activeSessionId,
                            )
                        )
                        return@use
                    }

                    var gotDone = false
                    while (!bodySource.exhausted()) {
                        val line = bodySource.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue

                        val json = line.removePrefix("data:").trim()
                        if (json.isEmpty()) continue

                        val event = try {
                            ApiJson.decodeFromString<ChatStreamEventDto>(json)
                        } catch (_: Exception) {
                            continue
                        }

                        when (event.type) {
                            "delta" -> event.text?.let { send(ChatStreamEvent.Delta(it)) }
                            "done" -> {
                                gotDone = true
                                send(
                                    ChatStreamEvent.Done(
                                        reply = event.reply.orEmpty(),
                                        sessionId = activeSessionId,
                                        sessionTitle = event.sessionTitle,
                                        source = event.source,
                                        references = event.references.orEmpty().map { it.toModel() },
                                        materialsUsed = event.materialsUsed.orEmpty(),
                                        images = event.images.orEmpty().map { it.toModel() },
                                    )
                                )
                            }
                            "error" -> send(
                                ChatStreamEvent.Failure(
                                    ApiError.Client(
                                        event.statusCode ?: 500,
                                        event.message ?: "Gagal mendapatkan respons dari AI",
                                    ),
                                    activeSessionId,
                                )
                            )
                        }
                    }

                    if (!gotDone) {
                        send(
                            ChatStreamEvent.Failure(
                                ApiError.Unknown(IOException("Stream berakhir tanpa hasil")),
                                activeSessionId,
                            )
                        )
                    }
                }
            } catch (err: IOException) {
                send(ChatStreamEvent.Failure(ApiError.Network(err), activeSessionId))
            } catch (err: Exception) {
                send(ChatStreamEvent.Failure(ApiError.Unknown(err), activeSessionId))
            }
        }
    }
}

private fun mapStreamHttpError(code: Int): ApiError = when {
    code == 401 -> ApiError.Unauthorized()
    code == 404 -> ApiError.NotFound()
    code == 429 -> ApiError.RateLimited("Terlalu banyak permintaan. Coba lagi nanti.")
    code in 500..599 -> ApiError.Server(code, "Server sedang bermasalah ($code).")
    else -> ApiError.Client(code, "Permintaan gagal ($code).")
}

private fun ReferenceDto.toModel(): MessageReference = MessageReference(
    materialTitle = materialTitle,
    displayLabel = displayLabel,
    slideNumbers = slideNumbers.orEmpty(),
)

private fun ChatImageDto.toModel(): ChatImage = ChatImage(
    id = id,
    materialId = materialId,
    url = url,
    caption = caption,
    pageNumber = pageNumber,
)

private fun SessionDto.toModel(): ChatSession {
    val (group, time) = sessionLabels(updatedAt)
    return ChatSession(
        id = id,
        title = title?.takeIf { it.isNotBlank() } ?: DEFAULT_SESSION_TITLE,
        group = group,
        time = time,
        preview = lastMessage?.trim().orEmpty(),
    )
}

private fun MessageDto.toModel(): ChatMessage = ChatMessage(
    role = if (sender == BOT_SENDER) MessageRole.Assistant else MessageRole.User,
    text = message,
    source = source,
    references = references.orEmpty().map { it.toModel() },
    images = images.orEmpty().map { it.toModel() },
)

private fun SearchResultDto.toModel(): MessageSearchHit {
    val (group, time) = sessionLabels(createdAt)
    return MessageSearchHit(
        messageId = messageId,
        sessionId = sessionId,
        sessionTitle = sessionTitle?.takeIf { it.isNotBlank() } ?: DEFAULT_SESSION_TITLE,
        snippet = snippet,
        group = group,
        time = time,
    )
}

private fun TopicDto.toModel(): RpsTopic = RpsTopic(
    id = id,
    title = title,
    meetingNumber = meetingNumber,
    subCpmk = subCpmk,
)

/** Judul yang dipakai backend saat sesi baru dibuat (lihat chatController). */
private const val DEFAULT_SESSION_TITLE = "Chat Baru"

private const val BOT_SENDER = "bot"
