package com.sandos.app

import com.sandos.app.data.ApiException
import com.sandos.app.data.MemoryPreferences
import com.sandos.app.data.SandosApi
import com.sandos.app.data.SandosJson
import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.Network
import com.sandos.app.data.Settings
import com.sandos.app.data.Store
import com.sandos.app.data.TokenPair
import com.sandos.app.data.WakePolicy
import com.sandos.app.data.awaitServerReady
import com.sandos.app.data.isDeviceOffline
import com.sandos.app.data.isServerWaking
import com.sandos.app.domain.features.BACKEND_BRANCH_FALLBACK
import com.sandos.app.domain.features.DEFAULT_SANDOS_VPA
import com.sandos.app.domain.features.MapPoint
import com.sandos.app.domain.features.buildUpiIntentUri
import com.sandos.app.domain.features.storeAnchorPoint
import com.sandos.app.i18n.Strings
import com.sandos.app.i18n.tr
import com.sandos.app.state.Deps
import com.sandos.app.state.MenuViewModel
import com.sandos.app.ui.features.PICKER_DEFAULT_CENTER
import com.sandos.app.ui.shortBranchName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class ColdStartAndBrandTest {
    private val server = MockWebServer()
    private val paths = CopyOnWriteArrayList<String>()
    private val prefs = MemoryPreferences(Settings(storeCode = "THORAIPAKKAM", mode = "SELF_PICKUP"))
    private val tokens = MemoryTokenStore(TokenPair("a", "r"))

    /** Server state: asleep until [awake] flips; the readiness check answers 503 [readyAfter] times first. */
    private val awake = AtomicBoolean(false)
    private val readyChecks = AtomicInteger(0)
    private var readyAfter = 2
    private var sleepingReply: () -> MockResponse = { MockResponse().setResponseCode(503).setBody("""{"status":"not_ready"}""") }
    private lateinit var deps: Deps

    @Before fun start() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                paths += path
                if (path == "/health/ready") {
                    return if (readyChecks.incrementAndGet() > readyAfter) {
                        awake.set(true)
                        MockResponse().setBody("""{"status":"ready","db_ok":true}""")
                    } else {
                        MockResponse().setResponseCode(503).setBody("""{"status":"not_ready"}""")
                    }
                }
                if (!awake.get()) return sleepingReply()
                return when (path) {
                    "/api/v1/app/stores" -> MockResponse().setBody(fixtureText("stores.json"))
                    "/api/v1/app/catalog" -> MockResponse().setBody(fixtureText("catalog.json"))
                    "/api/v1/app/config" -> MockResponse().setBody(fixtureText("config.json"))
                    else -> MockResponse().setResponseCode(404).setBody("""{"detail":"missing"}""")
                }
            }
        }
        server.start()
        deps = Deps(
            Network(tokens, { server.url("/").toString() }).api, tokens, prefs,
            wakePolicy = WakePolicy(budgetMs = 2_000, firstDelayMs = 20, maxDelayMs = 80),
        )
    }

    @After fun stop() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun until(ms: Long = 8_000, test: () -> Boolean) = runBlocking { withTimeout(ms) { while (!test()) delay(10) } }

    // ---------------------------------------------------------------- BrandConfig

    @Test fun brandConfigKeepsTheShippedDefaults() {
        assertEquals("Sandos", BrandConfig.BRAND_NAME)
        assertEquals("THORAIPAKKAM", BrandConfig.FALLBACK_BRANCH_CODE)
        assertEquals("Thoraipakkam", BrandConfig.FALLBACK_BRANCH_NAME)
        assertEquals("Chennai", BrandConfig.FALLBACK_BRANCH_AREA)
        assertEquals(12.9416, BrandConfig.FALLBACK_BRANCH_LAT, 0.0)
        assertEquals(80.2362, BrandConfig.FALLBACK_BRANCH_LNG, 0.0)
        assertEquals("Sandos Chennai Kitchen", BrandConfig.FALLBACK_KITCHEN_NAME)
        assertEquals("sandos@okicici", BrandConfig.DEFAULT_UPI_VPA)
        assertEquals("support@sandos.in", BrandConfig.SUPPORT_EMAIL)
        assertEquals("https://wa.me/", BrandConfig.WHATSAPP_SHARE_BASE)
        assertEquals(7, BrandConfig.BRANCH_ANCHORS.size)
    }

    @Test fun brandFallbacksFeedTheMapsAndPayments() {
        assertEquals(MapPoint(12.9416, 80.2362), BACKEND_BRANCH_FALLBACK)
        assertEquals(BACKEND_BRANCH_FALLBACK, PICKER_DEFAULT_CENTER)
        assertEquals(BACKEND_BRANCH_FALLBACK, storeAnchorPoint(null))
        val adyar = Store(id = 2, code = "ADYAR", name = "SANDOS Adyar")
        assertEquals(MapPoint(13.0012, 80.2565), storeAnchorPoint(adyar))
        // Live store coordinates always win over the brand fallback.
        assertEquals(MapPoint(13.1, 80.3), storeAnchorPoint(adyar.copy(storeLat = 13.1, storeLng = 80.3)))
        assertEquals(BrandConfig.DEFAULT_UPI_VPA, DEFAULT_SANDOS_VPA)
        val uri = buildUpiIntentUri(null, null, 120.0, "#42")
        assertTrue(uri, uri.startsWith("upi://pay?pa=sandos%40okicici&pn=Sandos&"))
        assertEquals("Thoraipakkam", shortBranchName("SANDOS Thoraipakkam, Chennai"))
    }

    // ---------------------------------------------------------------- cold start

    @Test fun wakingFailuresAreToldApartFromAnOfflinePhone() {
        assertTrue(ApiException(503, "x").isServerWaking())
        assertTrue(ApiException(502, "x").isServerWaking())
        assertTrue(ApiException(504, "x").isServerWaking())
        assertTrue(SocketTimeoutException("timeout").isServerWaking())
        assertTrue(SocketTimeoutException("Read timed out").isServerWaking())
        // A connection that never opened is an unreachable host, reported at once.
        assertFalse(SocketTimeoutException("failed to connect to /192.168.1.6 (port 8000) after 8000ms").isServerWaking())
        assertFalse(SocketTimeoutException("connect timed out").isServerWaking())
        assertFalse(ApiException(500, "x").isServerWaking())
        assertFalse(ApiException(404, "x").isServerWaking())
        assertFalse(UnknownHostException("no dns").isServerWaking())
        assertFalse(ConnectException("refused").isServerWaking())
        assertTrue(UnknownHostException("no dns").isDeviceOffline())
    }

    @Test fun wakePolicyBacksOffWithinItsBudget() {
        val delays = WakePolicy().delays()
        assertEquals(listOf(1_500L, 3_000L, 6_000L), delays.take(3))
        assertTrue(delays.all { it <= 6_000 })
        assertTrue(delays.sum() <= 45_000)
        assertTrue(delays.sum() >= 40_000)
    }

    @Test fun readinessIsPolledUntilTheServerAnswers() = runBlocking {
        readyAfter = 3
        val slept = mutableListOf<Long>()
        assertTrue(awaitServerReady(deps.api, WakePolicy(budgetMs = 10_000, firstDelayMs = 100, maxDelayMs = 400)) { slept += it })
        assertEquals(4, readyChecks.get())
        assertEquals(listOf(100L, 200L, 400L, 400L), slept)
    }

    @Test fun readinessGivesUpAfterTheBudget() = runBlocking {
        readyAfter = Int.MAX_VALUE
        val slept = mutableListOf<Long>()
        assertFalse(awaitServerReady(deps.api, WakePolicy(budgetMs = 1_000, firstDelayMs = 200, maxDelayMs = 400)) { slept += it })
        assertTrue(slept.sum() <= 1_000)
        assertEquals(slept.size, readyChecks.get())
    }

    @Test fun a503MenuShowsTheWakeNoticeThenRecoversOnItsOwn() {
        val menu = MenuViewModel(deps, "3.4.0")
        menu.refresh()
        until { menu.state.value.waking || menu.state.value.catalog != null }
        until { menu.state.value.catalog != null }
        val state = menu.state.value
        assertFalse(state.waking)
        assertNull(state.error)
        assertTrue(paths.count { it == "/health/ready" } >= 3)
        assertTrue("menu loaded again after ready", paths.indexOfLast { it == "/api/v1/app/catalog" } > paths.indexOf("/health/ready"))
    }

    @Test fun aTimedOutMenuWaitsForTheServerToo() {
        sleepingReply = { MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE) }
        readyAfter = 0
        val fast = Network(tokens, { server.url("/").toString() })
        val shortTimeouts = fast.client.newBuilder().readTimeout(200, TimeUnit.MILLISECONDS).build()
        val api = Retrofit.Builder().baseUrl("http://sandos.invalid/").client(shortTimeouts)
            .addConverterFactory(SandosJson.asConverterFactory("application/json".toMediaType()))
            .build().create(SandosApi::class.java)
        val menu = MenuViewModel(Deps(api, tokens, prefs, wakePolicy = deps.wakePolicy), "3.4.0")
        menu.refresh()
        until { menu.state.value.catalog != null }
        assertTrue(paths.contains("/health/ready"))
        assertNull(menu.state.value.error)
    }

    @Test fun theWakeNoticeShowsWhileWaitingAndRetryLoadsAtOnce() {
        readyAfter = Int.MAX_VALUE
        val slow = Deps(deps.api, tokens, prefs, wakePolicy = WakePolicy(budgetMs = 60_000, firstDelayMs = 30_000, maxDelayMs = 30_000))
        val menu = MenuViewModel(slow, "3.4.0")
        menu.refresh()
        until { menu.state.value.waking }
        assertNull(menu.state.value.error)
        awake.set(true)
        menu.refresh() // manual Retry: no waiting for the next readiness poll
        until(3_000) { menu.state.value.catalog != null }
        assertFalse(menu.state.value.waking)
    }

    @Test fun theWaitEndsInTheUsualErrorWhenTheServerNeverWakes() {
        readyAfter = Int.MAX_VALUE
        val menu = MenuViewModel(Deps(deps.api, tokens, prefs, wakePolicy = WakePolicy(300, 50, 100)), "3.4.0")
        menu.refresh()
        until { !menu.state.value.waking && menu.state.value.error != null }
        assertEquals("Something went wrong (503)", menu.state.value.error)
        assertNull(menu.state.value.catalog)
    }

    @Test fun anOfflinePhoneIsReportedAtOnceWithoutPolling() {
        val offline = Network(tokens, { "http://127.0.0.1:9/" }).api
        val menu = MenuViewModel(Deps(offline, tokens, prefs, wakePolicy = WakePolicy()), "3.4.0")
        menu.refresh()
        until(5_000) { menu.state.value.error != null }
        assertFalse(menu.state.value.waking)
        assertEquals("Can't reach Sandos. Check your connection.", menu.state.value.error)
        assertTrue(paths.none { it == "/health/ready" })
    }

    // ---------------------------------------------------------------- localisation

    @Test fun theWakeNoticeIsTranslatedWithNoEnglishLeft() {
        val (en, ta) = Strings.table.getValue("coldstart.waking")
        assertEquals("Waking up kitchen server, retrying…", en)
        assertEquals(en, tr("en", "coldstart.waking"))
        assertEquals(ta, tr("ta", "coldstart.waking"))
        assertTrue(ta.isNotBlank())
        assertFalse("Tamil wake notice must have no Latin letters: $ta", ta.any { it in 'A'..'Z' || it in 'a'..'z' })
        assertTrue(ta.any { it in '஀'..'௿' })
    }
}
