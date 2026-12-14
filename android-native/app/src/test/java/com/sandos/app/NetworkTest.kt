package com.sandos.app

import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.Network
import com.sandos.app.data.OtpRequest
import com.sandos.app.data.TokenPair
import com.sandos.app.data.backoffMillis
import com.sandos.app.data.statusCode
import com.sandos.app.data.userMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class NetworkTest {
    private val server = MockWebServer()
    private val tokens = MemoryTokenStore(TokenPair("old", "refresh-1"))
    private var signedOut = false
    private val refreshes = AtomicInteger()
    private var refreshStatus = 200
    private val seen = CopyOnWriteArrayList<Pair<String, String?>>()

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!
                val auth = request.getHeader("Authorization")
                seen += path to auth
                return when {
                    path.endsWith("/auth/refresh") -> {
                        refreshes.incrementAndGet()
                        if (refreshStatus == 200) MockResponse().setBody("""{"accessToken":"new","refreshToken":"refresh-2"}""")
                        else MockResponse().setResponseCode(refreshStatus).setBody("""{"detail":"nope"}""")
                    }
                    path.endsWith("/auth/request-otp") -> MockResponse().setBody("""{"message":"OTP sent"}""")
                    auth == "Bearer new" -> MockResponse().setBody("""{"phone":"9876543210"}""")
                    else -> MockResponse().setResponseCode(401).setBody("""{"detail":"Token expired"}""")
                }
            }
        }
        server.start()
    }

    @After fun stop() = server.shutdown()

    private fun network(prefix: String = "") = Network(tokens, { server.url("/").toString().trimEnd('/') + prefix }) { signedOut = true }

    @Test fun refreshesOnceAndRetries() = runBlocking {
        assertEquals("9876543210", network().api.me().phone)
        assertEquals(TokenPair("new", "refresh-2"), tokens.read())
        assertEquals(1, refreshes.get())
        assertEquals("Bearer old", seen.first().second)
        assertEquals("Bearer new", seen.last().second)
    }

    @Test fun concurrentFailuresShareOneRefresh() = runBlocking {
        val api = network().api
        val results = (1..5).map { async { api.me().phone } }.awaitAll()
        assertEquals(5, results.size)
        assertEquals(1, refreshes.get())
    }

    @Test fun rejectedRefreshSignsOut() = runBlocking {
        refreshStatus = 401
        val error = runCatching { network().api.me() }.exceptionOrNull()!!
        assertEquals(401, error.statusCode())
        assertEquals("Token expired", error.userMessage())
        assertNull(tokens.read())
        assertTrue(signedOut)
    }

    @Test fun serverTroubleKeepsTheSession() = runBlocking {
        refreshStatus = 503
        val error = runCatching { network().api.me() }.exceptionOrNull()!!
        assertEquals(401, error.statusCode()) // the refresh failed, so the original 401 stands
        assertEquals(1, refreshes.get())
        assertEquals("refresh-1", tokens.read()!!.refreshToken)
        assertTrue(!signedOut)
    }

    @Test fun staleCallerReusesTheNewToken() {
        tokens.write(TokenPair("newer", "r"))
        assertEquals("newer", network().refresher.refresh("old"))
        assertEquals(0, refreshes.get())
    }

    @Test fun signInCallsCarryNoToken() = runBlocking {
        network().api.requestOtp(OtpRequest("9876543210"))
        assertNull(seen.single().second)
    }

    @Test fun baseUrlPathPrefixIsKept() = runBlocking {
        network("/sandos").api.requestOtp(OtpRequest("9876543210"))
        assertEquals("/sandos/api/v1/app/auth/request-otp", seen.single().first)
    }

    @Test fun unreachableServerIsExplained() = runBlocking {
        val api = Network(tokens, { "http://127.0.0.1:1" }).api
        val error = runCatching { api.stores() }.exceptionOrNull()!!
        assertEquals("Can't reach Sandos. Check your connection.", error.userMessage())
    }

    @Test fun socketBackoffDoublesToACeiling() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 30_000L, 30_000L), listOf(0, 1, 2, 5, 40).map(::backoffMillis))
    }
}
