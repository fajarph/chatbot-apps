package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.ChatOutcome

/**
 * Source of assistant replies. The UI depends only on this interface; the
 * concrete implementation is chosen in [com.chatbotai.mobile.AppContainer].
 */
interface ChatRepository {
    suspend fun send(sessionId: Long?, prompt: String, clientMessageId: String): ChatOutcome
}
