package com.chatbotai.mobile.ui.chat

import com.chatbotai.mobile.data.ChatRepository
import com.chatbotai.mobile.data.model.ChatFailure
import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.ChatReply
import com.chatbotai.mobile.data.model.ChatStreamEvent
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.data.model.MessageRole
import com.chatbotai.mobile.data.remote.ApiError
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Uji pemulihan otomatis setelah backend/ngrok restart:
 * - server kembali hidup saat aplikasi masuk foreground -> error dibersihkan,
 *   balasan yang gagal dikirim ulang;
 * - server masih mati -> state tidak berubah dan tidak ada request hantu.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelRecoveryTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `foreground saat server pulih mengulang balasan yang gagal`() = runTest(dispatcher) {
        val repository = FakeRepository()
        repository.nextSend = ChatOutcome.Failure(ApiError.Network(java.io.IOException("reset")), null)
        val viewModel = ChatViewModel(repository, healthCheck = { true })

        viewModel.send("apa itu DNS?")
        advanceUntilIdle()
        assertEquals(1, repository.sendCount)
        assertTrue("kegagalan jaringan harus muncul sebagai bubble", viewModel.uiState.value.hasFailure)

        repository.nextSend = ChatOutcome.Success(1L, reply("DNS menerjemahkan nama domain."))
        viewModel.onAppForeground()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("balasan harus dikirim ulang sekali", 2, repository.sendCount)
        assertFalse("bubble gagal lama dibersihkan", state.hasFailure)
        assertTrue("balasan baru masuk", state.messages.any { it.text.contains("DNS menerjemahkan") })
        assertFalse(state.isThinking)
    }

    @Test
    fun `foreground saat server masih mati tidak mengirim ulang`() = runTest(dispatcher) {
        val repository = FakeRepository()
        repository.nextSend = ChatOutcome.Failure(ApiError.Network(java.io.IOException("reset")), null)
        val viewModel = ChatViewModel(repository, healthCheck = { false })

        viewModel.send("halo")
        advanceUntilIdle()
        assertEquals(1, repository.sendCount)

        viewModel.onAppForeground()
        advanceUntilIdle()

        assertEquals("tidak boleh retry selama server belum bisa dihubungi", 1, repository.sendCount)
        assertTrue(viewModel.uiState.value.hasFailure)
    }

    @Test
    fun `503 dari gateway ditampilkan sebagai server sibuk dan bisa diulang`() = runTest(dispatcher) {
        val repository = FakeRepository()
        repository.nextSend = ChatOutcome.Failure(ApiError.Server(503, "Server sedang bermasalah (503)."), null)
        val viewModel = ChatViewModel(repository, healthCheck = { true })

        viewModel.send("halo")
        advanceUntilIdle()

        val failure = viewModel.uiState.value.messages.lastOrNull { it.failed }?.failure
        assertEquals(ChatFailure.ServerBusy, failure)

        repository.nextSend = ChatOutcome.Success(1L, reply("OK"))
        viewModel.onAppForeground()
        advanceUntilIdle()

        assertEquals(2, repository.sendCount)
        assertFalse(viewModel.uiState.value.hasFailure)
    }

    @Test
    fun `retry banner riwayat membersihkan error setelah server pulih`() = runTest(dispatcher) {
        val repository = FakeRepository()
        repository.sessionsResult = ApiResult.Failure(ApiError.Network(java.io.IOException("reset")))
        val viewModel = ChatViewModel(repository, healthCheck = { true })

        viewModel.refreshSessions()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.historyError != null)

        repository.sessionsResult = ApiResult.Success(listOf(ChatSession(1, "Sesi", "Hari ini", "10.00")))
        viewModel.retryAfterReconnect()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(null, state.historyError)
        assertEquals(1, state.sessions.size)
    }

    private fun reply(text: String) = ChatReply(
        reply = text,
        source = null,
        sessionTitle = "Sesi",
        materialsUsed = emptyList(),
        references = emptyList(),
    )

    private class FakeRepository : ChatRepository {
        var nextSend: ChatOutcome = ChatOutcome.Failure(ApiError.Network(java.io.IOException("default")), 1)
        var sessionsResult: ApiResult<List<ChatSession>> = ApiResult.Success(emptyList())
        var sendCount = 0

        override suspend fun send(
            sessionId: Long?,
            prompt: String,
            clientMessageId: String,
            topicId: Long?,
        ): ChatOutcome {
            sendCount += 1
            return nextSend
        }

        override suspend fun sessions(): ApiResult<List<ChatSession>> = sessionsResult

        override suspend fun createSession(): ApiResult<Long> = ApiResult.Success(1L)

        override suspend fun messages(sessionId: Long): ApiResult<List<ChatMessage>> =
            ApiResult.Success(emptyList())

        override suspend fun deleteSession(sessionId: Long): ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun search(query: String): ApiResult<List<com.chatbotai.mobile.data.model.MessageSearchHit>> =
            ApiResult.Success(emptyList())

        override suspend fun topics(): ApiResult<List<com.chatbotai.mobile.data.model.RpsTopic>> =
            ApiResult.Success(emptyList())

        override fun stream(
            sessionId: Long?,
            prompt: String,
            clientMessageId: String,
            topicId: Long?,
        ): Flow<ChatStreamEvent> = flow {
            sendCount += 1
            when (val outcome = nextSend) {
                is ChatOutcome.Success -> {
                    val reply = outcome.reply
                    emit(
                        ChatStreamEvent.Done(
                            reply = reply.reply,
                            sessionId = outcome.sessionId,
                            sessionTitle = reply.sessionTitle,
                            source = reply.source,
                            references = reply.references,
                            materialsUsed = reply.materialsUsed,
                        )
                    )
                }
                is ChatOutcome.Failure ->
                    emit(ChatStreamEvent.Failure(outcome.error, outcome.sessionId))
            }
        }
    }

    @Suppress("unused")
    private fun message(id: String, text: String) =
        ChatMessage(id = id, role = MessageRole.Assistant, text = text)
}
