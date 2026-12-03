package com.chatbotai.mobile.data.model

/**
 * Notifikasi in-app yang benar-benar berasal dari backend.
 * `type` menentukan ikon: `material`, `rps`, `welcome`, atau lainnya.
 */
data class UserNotification(
    val id: Long,
    val type: String,
    val title: String,
    val body: String?,
    val isRead: Boolean,
    val createdAt: String?,
) {
    val timeLabel: String
        get() {
            val (group, time) = sessionLabels(createdAt)
            return listOf(group, time).filter { it.isNotBlank() }.joinToString(" · ")
        }
}
