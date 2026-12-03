package com.chatbotai.mobile.data.model

import com.chatbotai.mobile.data.remote.ApiError

sealed interface ChatFailure {
    data object Unauthorized : ChatFailure
    data object SessionMissing : ChatFailure   // 404: session gone, retry creates a new one
    data object ServerBusy : ChatFailure       // 502/503
    data object Offline : ChatFailure          // network / IO
    data object Cancelled : ChatFailure        // user pressed stop
    data class Other(val detail: String? = null) : ChatFailure
}

fun ApiError.toChatFailure(): ChatFailure = when (this) {
    is ApiError.Unauthorized -> ChatFailure.Unauthorized
    is ApiError.NotFound -> ChatFailure.SessionMissing
    // 502/504 = ngrok gateway gagal menghubungi backend (mis. saat restart),
    // 503 = backend belum siap menerima request.
    is ApiError.Server -> if (code in GATEWAY_CODES) ChatFailure.ServerBusy else ChatFailure.Other(message)
    is ApiError.Network -> ChatFailure.Offline
    is ApiError.RateLimited -> ChatFailure.ServerBusy
    is ApiError.Client -> ChatFailure.Other(message)
    is ApiError.Unknown -> ChatFailure.Other(message)
}

private val GATEWAY_CODES = setOf(502, 503, 504)
