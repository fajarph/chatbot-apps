package com.chatbotai.mobile.data.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSession(
    val token: String,
    val userId: Long? = null,
    val name: String? = null,
    val email: String? = null,
    val role: String? = null,
    val focusCourse: String? = null,
    val focusRpsDocumentId: Long? = null,
    val avatarUrl: String? = null,
)

/**
 * Satu sumber kebenaran untuk sesi login.
 * [restore] dipanggil saat startup (Splash), [clear] saat logout atau respons 401.
 */
class SessionManager(private val tokenStore: TokenStore) {

    private val _session = MutableStateFlow<UserSession?>(null)
    val session: StateFlow<UserSession?> = _session.asStateFlow()

    private val _isRestored = MutableStateFlow(false)
    val isRestored: StateFlow<Boolean> = _isRestored.asStateFlow()

    suspend fun restore() {
        val token = tokenStore.readToken()
        _session.value = token?.let { UserSession(token = it) }
        _isRestored.value = true
    }

    suspend fun save(session: UserSession) {
        tokenStore.saveToken(session.token)
        _session.value = session
        _isRestored.value = true
    }

    suspend fun clear() {
        tokenStore.clearToken()
        _session.value = null
        _isRestored.value = true
    }

    fun currentToken(): String? = _session.value?.token
}
