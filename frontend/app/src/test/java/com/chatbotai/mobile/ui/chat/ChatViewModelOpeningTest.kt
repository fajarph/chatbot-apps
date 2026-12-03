package com.chatbotai.mobile.ui.chat

import com.chatbotai.mobile.data.ChatRepository
import com.chatbotai.mobile.data.model.ChatMessage
import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.ChatStreamEvent
import com.chatbotai.mobile.data.model.ChatSession
import com.chatbotai.mobile.data.model.MessageRole
import com.chatbotai.mobile.data.remote.ApiError
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Uji state machine layar pembuka (`ChatViewModel.openSession`): penahanan
 * minimal 900 ms, pembatalan saat sesi lain dibuka / New Chat ditekan, dan
 * jalur `404`.
 *
 * Waktu delay memakai virtual time scheduler, jadi test tidak benar-benar
 * menunggu 900 ms.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelOpeningTest {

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
    fun `respons cepat tetap menahan opening minimal 900ms`() = runTest(dispatcher) {
        val repository = FakeChatRepository()
        repository.results[1L] = ApiResult.Success(listOf(message("a1", "halo")))
        val viewModel = ChatViewModel(repository)

        viewModel.openSession(session(1))
        runCurrent()

        assertTrue("opening harus tampil lebih dulu", viewModel.uiState.value.isOpening)
        assertTrue("pesan belum boleh tampil", viewModel.uiState.value.messages.isEmpty())

        advanceTimeBy(500)
        runCurrent()
        assertTrue(
            "opening tidak boleh selesai sebelum 900 ms",
            viewModel.uiState.value.isOpening,
        )

        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertFalse(state.isOpening)
        assertEquals(listOf("a1"), state.messages.map { it.id })
        assertTrue(
            "opening ditahan minimal ~900 ms, aktual ${testScheduler.currentTime}ms",
            testScheduler.currentTime >= 850,
        )
    }

    @Test
    fun `new chat saat opening membatalkan delay dan tidak memunculkan pesan telat`() = runTest(dispatcher) {
        val repository = FakeChatRepository()
        repository.results[1L] = ApiResult.Success(listOf(message("late", "pesan telat")))
        val viewModel = ChatViewModel(repository)

        viewModel.openSession(session(1))
        runCurrent()
        assertTrue(viewModel.uiState.value.isOpening)

        viewModel.newChat()
        runCurrent()
        assertFalse("isOpening harus langsung dibersihkan", viewModel.uiState.value.isOpening)

        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertFalse(state.isOpening)
        assertTrue("pesan dari sesi lama tidak boleh muncul", state.messages.isEmpty())
        assertNull(state.sessionId)
        assertTrue(state.isEmpty)
    }

    @Test
    fun `membuka sesi B membatalkan sesi A dan hasil A tidak menimpa`() = runTest(dispatcher) {
        val repository = FakeChatRepository()
        val gateA = CompletableDeferred<ApiResult<List<ChatMessage>>>()
        repository.gates[1L] = gateA
        repository.results[2L] = ApiResult.Success(listOf(message("b1", "dari B")))
        val viewModel = ChatViewModel(repository)

        viewModel.openSession(session(1))
        runCurrent()
        assertEquals(1L, viewModel.uiState.value.sessionId)

        viewModel.openSession(session(2))
        runCurrent()
        assertEquals(2L, viewModel.uiState.value.sessionId)

        // A menjawab terlambat, setelah job-nya dibatalkan oleh openSession(B).
        gateA.complete(ApiResult.Success(listOf(message("a1", "dari A"))))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("sesi aktif harus tetap B", 2L, state.sessionId)
        assertEquals(listOf("b1"), state.messages.map { it.id })
        assertFalse(state.isOpening)
    }

    @Test
    fun `sesi 404 menampilkan history error dan welcome kosong, bukan opening`() = runTest(dispatcher) {
        val repository = FakeChatRepository()
        repository.sessionsResult = listOf(session(1), session(2))
        repository.results[1L] = ApiResult.Failure(ApiError.NotFound())
        val viewModel = ChatViewModel(repository)

        viewModel.refreshSessions()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.sessions.size)

        viewModel.openSession(session(1))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse("tidak boleh tertahan di Opening", state.isOpening)
        assertTrue("harus kembali ke Welcome kosong", state.isEmpty)
        assertNull(state.sessionId)
        assertNotNull("historyError harus diisi", state.historyError)
        assertEquals(
            "sesi yang hilang dibuang dari daftar",
            listOf(2L),
            state.sessions.map { it.id },
        )
    }

    @Test
    fun `kegagalan selain 404 juga tidak menahan opening`() = runTest(dispatcher) {
        val repository = FakeChatRepository()
        repository.results[1L] = ApiResult.Failure(ApiError.Network(RuntimeException("offline")))
        val viewModel = ChatViewModel(repository)

        viewModel.openSession(session(1))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isOpening)
        assertTrue(state.isEmpty)
        assertNotNull(state.historyError)
    }

    @Test
    fun `exception tak terduga tidak membuat opening menggantung`() = runTest(dispatcher) {
        val repository = FakeChatRepository()
        repository.throws[1L] = IllegalStateException("gagal parsing respons")
        val viewModel = ChatViewModel(repository)

        viewModel.openSession(session(1))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse("isOpening wajib dibersihkan", state.isOpening)
        assertTrue(state.isEmpty)
        assertNotNull(state.historyError)
    }
}

private fun message(id: String, text: String) =
    ChatMessage(id = id, role = MessageRole.Assistant, text = text)

private fun session(id: Long) =
    ChatSession(id = id, title = "Sesi $id", group = "Today", time = "10:00")

/** Repository palsu: respons per sesi, atau gate yang ditahan sampai test melepasnya. */
private class FakeChatRepository : ChatRepository {

    val results = mutableMapOf<Long, ApiResult<List<ChatMessage>>>()
    val gates = mutableMapOf<Long, CompletableDeferred<ApiResult<List<ChatMessage>>>>()
    val throws = mutableMapOf<Long, Exception>()
    var sessionsResult: List<ChatSession> = emptyList()

    override suspend fun messages(sessionId: Long): ApiResult<List<ChatMessage>> {
        throws[sessionId]?.let { throw it }
        gates[sessionId]?.let { return it.await() }
        return results[sessionId] ?: ApiResult.Success(emptyList())
    }

    override suspend fun sessions(): ApiResult<List<ChatSession>> = ApiResult.Success(sessionsResult)

    override suspend fun createSession(): ApiResult<Long> = ApiResult.Success(1L)

    override suspend fun send(
        sessionId: Long?,
        prompt: String,
        clientMessageId: String,
        topicId: Long?,
    ): ChatOutcome = error("send tidak dipakai pada test pembukaan sesi")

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
    ): Flow<ChatStreamEvent> = flowOf(
        ChatStreamEvent.Failure(ApiError.Unknown(), sessionId)
    )
}
