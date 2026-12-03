package com.chatbotai.mobile

import android.app.Application
import android.content.Context
import com.chatbotai.mobile.data.ChatRepository
import com.chatbotai.mobile.data.MaterialRepository
import com.chatbotai.mobile.data.NotificationRepository
import com.chatbotai.mobile.data.RemoteChatRepository
import com.chatbotai.mobile.data.auth.AuthRepository
import com.chatbotai.mobile.data.auth.SessionManager
import com.chatbotai.mobile.data.auth.TokenStore
import com.chatbotai.mobile.data.remote.ApiClient
import com.chatbotai.mobile.data.settings.SettingsStore

/**
 * Dependency container sederhana (manual DI). Satu instance per proses.
 */
class AppContainer(context: Context) {
    private val tokenStore = TokenStore(context.applicationContext)
    val sessionManager = SessionManager(tokenStore)

    val apiClient = ApiClient(sessionManager)
    val authRepository = AuthRepository(apiClient.auth, sessionManager)
    val chatRepository: ChatRepository = RemoteChatRepository(apiClient.chat, apiClient.topics, apiClient)
    val materialRepository = MaterialRepository(apiClient.materials, context.contentResolver)
    val notificationRepository = NotificationRepository(apiClient.notifications)
    val settingsStore = SettingsStore(context.applicationContext)
}

class NetbotApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
