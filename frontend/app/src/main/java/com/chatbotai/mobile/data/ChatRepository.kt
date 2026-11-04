package com.chatbotai.mobile.data

import kotlinx.coroutines.flow.Flow

/**
 * Source of assistant replies. Swap the implementation for a real backend
 * adapter once the chat API exists; the UI only depends on this interface.
 */
interface ChatRepository {
    fun reply(prompt: String): Flow<String>
}
