package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.UserNotification
import com.chatbotai.mobile.data.remote.ApiResult
import com.chatbotai.mobile.data.remote.NotificationApi
import com.chatbotai.mobile.data.remote.NotificationDto
import com.chatbotai.mobile.data.remote.apiCall

data class NotificationPage(
    val items: List<UserNotification>,
    val unread: Int,
)

class NotificationRepository(
    private val api: NotificationApi,
) {
    suspend fun list(): ApiResult<NotificationPage> = apiCall {
        val response = api.list()
        NotificationPage(
            items = response.notifications.map { it.toModel() },
            unread = response.unread,
        )
    }

    suspend fun markRead(id: Long): ApiResult<Unit> = apiCall {
        api.markRead(id)
        Unit
    }

    suspend fun markAllRead(): ApiResult<Unit> = apiCall {
        api.markAllRead()
        Unit
    }
}

private fun NotificationDto.toModel(): UserNotification = UserNotification(
    id = id,
    type = type.orEmpty(),
    title = title,
    body = body,
    isRead = isRead,
    createdAt = createdAt,
)
