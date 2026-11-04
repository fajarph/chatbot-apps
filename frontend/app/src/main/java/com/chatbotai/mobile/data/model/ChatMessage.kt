package com.chatbotai.mobile.data.model

import java.util.UUID

enum class MessageRole { User, Assistant }

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val isStreaming: Boolean = false,
    val failed: Boolean = false,
)
