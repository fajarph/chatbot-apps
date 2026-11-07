package com.chatbotai.mobile.data.model

import java.util.UUID

enum class MessageRole { User, Assistant }

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val isStreaming: Boolean = false,
    val failure: ChatFailure? = null,
    val source: String? = null,
    val references: List<MessageReference> = emptyList(),
    val materialsUsed: List<String> = emptyList(),
) {
    val failed: Boolean get() = failure != null
}
