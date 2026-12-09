package com.chatbotai.mobile.data.model

import com.chatbotai.mobile.data.remote.ApiError

/** Event yang diterima dari `POST /api/chat/stream` (SSE). */
sealed interface ChatStreamEvent {
    data class Delta(val text: String) : ChatStreamEvent

    data class Done(
        val reply: String,
        val sessionId: Long,
        val sessionTitle: String?,
        val source: String?,
        val references: List<MessageReference>,
        val materialsUsed: List<String>,
        val images: List<ChatImage> = emptyList(),
    ) : ChatStreamEvent

    data class Failure(val error: ApiError, val sessionId: Long?) : ChatStreamEvent
}
