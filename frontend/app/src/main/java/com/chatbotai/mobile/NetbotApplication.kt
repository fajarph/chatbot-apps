package com.chatbotai.mobile

import android.app.Application
import android.content.Context
import com.chatbotai.mobile.data.auth.AuthRepository
import com.chatbotai.mobile.data.auth.SessionManager
import com.chatbotai.mobile.data.auth.TokenStore
import com.chatbotai.mobile.data.remote.ApiClient

/**
 * Dependency container sederhana (manual DI). Satu instance per proses.
 */
class AppContainer(context: Context) {
    private val tokenStore = TokenStore(context.applicationContext)
    val sessionManager = SessionManager(tokenStore)

    private val apiClient = ApiClient(sessionManager)
    val authRepository = AuthRepository(apiClient.auth, sessionManager)
}

class NetbotApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
