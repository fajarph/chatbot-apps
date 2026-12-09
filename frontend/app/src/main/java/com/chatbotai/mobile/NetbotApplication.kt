package com.chatbotai.mobile

import android.app.Application
import android.content.Context
import com.chatbotai.mobile.data.ChatRepository
import com.chatbotai.mobile.data.CourseRepository
import com.chatbotai.mobile.data.MaterialRepository
import com.chatbotai.mobile.data.NotificationRepository
import com.chatbotai.mobile.data.RemoteChatRepository
import com.chatbotai.mobile.data.auth.AuthRepository
import com.chatbotai.mobile.data.auth.SessionManager
import com.chatbotai.mobile.data.auth.TokenStore
import com.chatbotai.mobile.data.remote.ApiClient
import com.chatbotai.mobile.data.remote.createImageLoader
import com.chatbotai.mobile.data.settings.SettingsStore

/**
 * Dependency container sederhana (manual DI). Satu instance per proses.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val tokenStore = TokenStore(appContext)
    val sessionManager = SessionManager(tokenStore)

    val apiClient = ApiClient(sessionManager)
    val authRepository = AuthRepository(apiClient.auth, sessionManager, appContext.contentResolver)
    val courseRepository = CourseRepository(apiClient.courses)
    val chatRepository: ChatRepository = RemoteChatRepository(
        api = apiClient.chat,
        topicApi = apiClient.topics,
        apiClient = apiClient,
        // Fokus belajar aktif ikut dikirim agar konteks RPS chatbot menyesuaikan.
        focusCourseProvider = { sessionManager.session.value?.focusCourse },
    )
    val materialRepository = MaterialRepository(apiClient.materials, appContext.contentResolver)
    val notificationRepository = NotificationRepository(apiClient.notifications)
    val settingsStore = SettingsStore(appContext)

    /** ImageLoader bersama; memakai OkHttp API agar avatar terautentikasi. */
    val imageLoader = createImageLoader(appContext, apiClient.imageHttpClient)
}

class NetbotApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
