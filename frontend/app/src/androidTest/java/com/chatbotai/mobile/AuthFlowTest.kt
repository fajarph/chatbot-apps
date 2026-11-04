package com.chatbotai.mobile

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chatbotai.mobile.data.auth.TokenStore
import com.chatbotai.mobile.data.auth.UserSession
import com.chatbotai.mobile.data.remote.ApiResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Uji jalur auth tanpa UI: login ke backend, token tersimpan di DataStore
 * (terenkripsi), lalu divalidasi lewat GET /api/auth/me.
 *
 * Backend harus berjalan di localhost:5000 dan `adb reverse tcp:5000 tcp:5000`
 * aktif, atau sesuaikan BuildConfig.API_BASE_URL saat build:
 *   gradlew :app:connectedDebugAndroidTest -PAPI_BASE_URL=http://127.0.0.1:5000
 */
@RunWith(AndroidJUnit4::class)
class AuthFlowTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val container
        get() = (context.applicationContext as NetbotApplication).container

    @Test
    fun loginMenyimpanTokenDanMeBerhasil() = runBlocking {
        val loginResult = container.authRepository.login(EMAIL, PASSWORD)
        if (loginResult is ApiResult.Failure) {
            fail("login gagal: ${loginResult.error.javaClass.simpleName} - ${loginResult.error.message}")
        }
        val session = (loginResult as ApiResult.Success<*>).data as UserSession

        assertTrue("token tidak boleh kosong", session.token.isNotBlank())
        assertEquals(EMAIL, session.email)
        assertNotNull("sessionManager harus menyimpan token", container.sessionManager.currentToken())

        val fromDisk = TokenStore(context.applicationContext).readToken()
        assertNotNull("token harus tersimpan di DataStore", fromDisk)
        assertEquals("token di disk harus sama", session.token, fromDisk)

        val meResult = container.authRepository.me()
        if (meResult is ApiResult.Failure) {
            fail("GET /api/auth/me gagal: ${meResult.error.javaClass.simpleName} - ${meResult.error.message}")
        }
        val me = (meResult as ApiResult.Success<*>).data as UserSession
        assertEquals(EMAIL, me.email)

        container.sessionManager.clear()
    }

    private companion object {
        const val EMAIL = "qaui@example.com"
        const val PASSWORD = "rahasia123"
    }
}
