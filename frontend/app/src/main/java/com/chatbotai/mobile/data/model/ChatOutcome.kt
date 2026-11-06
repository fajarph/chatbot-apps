package com.chatbotai.mobile.data.model

import com.chatbotai.mobile.data.remote.ApiError

data class ChatReply(
    val reply: String,
    val source: String?,
    val sessionTitle: String?,
)

sealed interface ChatOutcome {
    data class Success(val sessionId: Long, val reply: ChatReply) : ChatOutcome
    data class Failure(val error: ApiError, val sessionId: Long?) : ChatOutcome
}
