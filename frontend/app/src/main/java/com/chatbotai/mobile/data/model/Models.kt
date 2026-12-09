package com.chatbotai.mobile.data.model

import java.util.UUID

data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val preview: String,
    val time: String,
    val group: String,
    val thread: List<ChatMessage> = emptyList(),
)

enum class MaterialIcon { Layers, Network, MapPin, Subnetting, Route, Security }

data class MaterialSection(
    val order: Int,
    val title: String,
    val detail: String,
)

data class Material(
    val id: String,
    val title: String,
    val subtitle: String,
    val summary: String,
    val intro: String,
    val icon: MaterialIcon,
    val sections: List<MaterialSection> = emptyList(),
    val readMinutes: Int = 6,
)

enum class NotificationIcon { FilePlus, Sparkles, MessageSquare }

data class AppNotification(
    val id: String,
    val title: String,
    val body: String,
    val time: String,
    val unread: Boolean,
    val icon: NotificationIcon,
)

data class UserProfile(
    val name: String,
    val email: String,
    val focus: String,
    val avatarUrl: String? = null,
) {
    val initials: String
        get() = name.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "S" }
}

data class SearchHit(
    val id: String,
    val title: String,
    val snippet: String,
    val meta: String,
    val conversation: Conversation,
)

/** Mata kuliah yang punya dokumen RPS; `id` dipakai sebagai `focusRpsDocumentId`. */
data class StudyCourse(
    val id: Long,
    val name: String,
    val code: String? = null,
    val sks: Int? = null,
    val semester: Int? = null,
    val meetings: Int? = null,
    val isAvailable: Boolean = true,
)
