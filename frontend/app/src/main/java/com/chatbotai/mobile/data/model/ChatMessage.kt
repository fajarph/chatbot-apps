package com.chatbotai.mobile.data.model

import java.util.UUID

enum class MessageRole { User, Assistant }

/**
 * Gambar asli dari materi yang dikutip pada jawaban AI.
 *
 * `url` adalah path relatif dari backend (`/api/materials/7/images/12`);
 * resolusi ke URL absolut dilakukan oleh image loader (lihat `resolveApiImageUrl`).
 */
data class ChatImage(
    val id: Long,
    val materialId: Long,
    val url: String,
    val caption: String,
    val pageNumber: Int? = null,
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val isStreaming: Boolean = false,
    val failure: ChatFailure? = null,
    val source: String? = null,
    val references: List<MessageReference> = emptyList(),
    val materialsUsed: List<String> = emptyList(),
    val images: List<ChatImage> = emptyList(),
) {
    val failed: Boolean get() = failure != null
}
