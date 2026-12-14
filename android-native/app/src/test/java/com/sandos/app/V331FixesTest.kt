package com.sandos.app

import com.sandos.app.data.MemoryPreferences
import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.Network
import com.sandos.app.data.SandosJson
import com.sandos.app.data.Settings
import com.sandos.app.data.Store
import com.sandos.app.data.TokenPair
import com.sandos.app.data.features.FeatureSettings
import com.sandos.app.data.features.liteOverride
import com.sandos.app.data.needsAuth
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.features.BACKEND_BRANCH_FALLBACK
import com.sandos.app.domain.features.MAPS_KEY_VISIBLE_CHARS
import com.sandos.app.domain.features.MapPoint
import com.sandos.app.domain.features.MapsEngine
import com.sandos.app.domain.features.PayInterrupt
import com.sandos.app.domain.features.PayStep
import com.sandos.app.domain.features.canStartOnlinePayment
import com.sandos.app.domain.features.interruptFor
import com.sandos.app.domain.features.isBasementLiteActive
import com.sandos.app.domain.features.mapsEngineFor
import com.sandos.app.domain.features.mapsEngineLabel
import com.sandos.app.domain.features.maskedKeyTail
import com.sandos.app.domain.features.storeAnchorPoint
import com.sandos.app.i18n.Strings
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import com.sandos.app.domain.features.GatewayResult
import com.sandos.app.data.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * v3.3.1: Razorpay calls carry the customer's Bearer token (their absence was the live "Not authenticated"),
 * a guest choosing UPI is sent through OTP sign-in and back, the Google map is the default engine with a
 * masked diagnostic, and the kitchen pin sits on the branch the server itself uses.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class V331FixesTest {
    private data class Call(val key: String, val auth: String?)

    private val server = MockWebServer()
    private val calls = CopyOnWriteArrayList<Call>()
    private val replies = ConcurrentHashMap<String, MutableList<MockResponse>>()
    private val prefs = MemoryPreferences(Settings(storeCode = "THORAIPAKKAM", mode = "SELF_PICKUP"))
    private val tokens = MemoryTokenStore(TokenPair("a", "r"))
    private lateinit var deps: Deps

    private val line = CartLine(menuItemId = 1, name = "Fries", unitPrice = 100.0)
    private val onlineOrder = """{"order":{"id":42,"status":"NEW","tokenNumber":"#S-012","paymentMethod":"ONLINE_UPI","paymentStatus":"UNPAID","fulfillmentType":"SELF_PICKUP","grandTotal":249.0}}"""
    private val createOrder = """{"razorpay_order_id":"order_Abc123","amount_paise":24900,"currency":"INR","key_id":"rzp_test_key","order_id":42,"mode":"test","prefill":{"name":"Asha","contact":"9876543210"}}"""
    private val verified = """{"order_id":42,"payment_status":"PAID","is_paid":true,"payment_method":"ONLINE_UPI","amount_due_paise":0}"""
    private val notAuthenticated = """{"detail":"Not authenticated"}"""

    private val createKey = "POST /api/v1/payments/razorpay/create-order"
    private val verifyKey = "POST /api/v1/payments/razorpay/verify"
    private val ordersKey = "POST /api/v1/app/orders"
    private val refreshKey = "POST /api/v1/app/auth/refresh"

    @Before fun start() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val key = request.method + " " + request.requestUrl!!.encodedPath
                calls += Call(key, request.getHeader("Authorization"))
                val queue = replies[key] ?: return MockResponse().setResponseCode(404).setBody("""{"detail":"missing $key"}""")
                return synchronized(queue) { if (queue.size > 1) queue.removeAt(0) else queue.first() }.clone()
            }
        }
        server.start()
        reply("POST /api/v1/app/quote", fixtureText("quote.json"))
        deps = Deps(Network(tokens, { server.url("/").toString() }).api, tokens, prefs)
    }

    @After fun stop() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun reply(key: String, body: String, code: Int = 200) {
        replies.getOrPut(key) { mutableListOf() } += MockResponse().setResponseCode(code).setBody(body)
    }

    private fun replyOnly(key: String, body: String, code: Int = 200) {
        replies[key] = mutableListOf(MockResponse().setResponseCode(code).setBody(body))
    }

    private fun until(test: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!test()) delay(10) } }
    private fun count(key: String) = calls.count { it.key == key }
    private fun authOf(key: String) = calls.filter { it.key == key }.map { it.auth }

    private fun upiCart(): CartViewModel {
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(line)
        cart.setOptions { it.copy(payment = "ONLINE_UPI") }
        return cart
    }

    private fun CartViewModel.awaitSheet(): PayStep.AwaitingGateway {
        until { state.value.pay is PayStep.AwaitingGateway }
        return state.value.pay as PayStep.AwaitingGateway
    }

    private fun signIn() {
        tokens.write(TokenPair("fresh", "r2"))
        deps.signedIn.value = true
    }

    // ---------------------------------------------------------------- the root cause

    @Test fun razorpayRoutesNeedTheCustomerTokenPublicOnesDoNot() {
        assertTrue(needsAuth("/api/v1/payments/razorpay/create-order"))
        assertTrue(needsAuth("/api/v1/payments/razorpay/verify"))
        assertTrue(needsAuth("/api/v1/payments/razorpay/status/42"))
        assertTrue(needsAuth("/api/v1/payments/razorpay/doorstep-qr"))
        assertTrue(needsAuth("/api/v1/app/orders"))
        assertFalse("the webhook is the gateway's, never the customer's", needsAuth("/api/v1/payments/razorpay/webhook"))
        assertFalse(needsAuth("/api/v1/payments/config"))
        assertFalse(needsAuth("/api/v1/maps/config"))
        assertFalse(needsAuth("/api/v1/app/auth/request-otp"))
        assertFalse(needsAuth("/api/v1/app/auth/verify-otp"))
        assertFalse(needsAuth("/api/v1/app/auth/refresh"))
    }

    @Test fun createOrderAndVerifyCarryTheBearerToken() {
        reply(ordersKey, onlineOrder, 201)
        reply(createKey, createOrder)
        reply(verifyKey, verified)
        val cart = upiCart()
        var tracked: Order? = null
        cart.place { tracked = it }
        cart.awaitSheet()
        cart.gatewayOpened()
        cart.onGatewayResult(GatewayResult.Success("pay_Xyz", "order_Abc123", "sig_abc"))
        until { tracked != null }

        assertEquals(listOf("Bearer a"), authOf(ordersKey))
        assertEquals(listOf("Bearer a"), authOf(createKey))
        assertEquals(listOf("Bearer a"), authOf(verifyKey))
        assertEquals("PAID", tracked!!.paymentStatus)
    }

    @Test fun anExpiredTokenOnCreateOrderIsRefreshedAndRetriedOnce() {
        reply(ordersKey, onlineOrder, 201)
        reply(createKey, notAuthenticated, 401)
        reply(createKey, createOrder)
        reply(refreshKey, """{"accessToken":"a2","refreshToken":"r2"}""")
        val cart = upiCart()
        cart.place { }

        assertEquals("order_Abc123", cart.awaitSheet().rzp.razorpayOrderId)
        assertEquals(1, count(refreshKey))
        assertEquals(listOf("Bearer a", "Bearer a2"), authOf(createKey))
        assertEquals("a2", tokens.read()!!.accessToken)
    }

    // ---------------------------------------------------------------- guests and ended sessions

    @Test fun aGuestChoosingUpiIsAskedToSignInAndNothingIsSent() {
        tokens.clear()
        deps.signedIn.value = false
        val cart = upiCart()
        cart.place { }

        val step = cart.state.value.pay as PayStep.Interrupted
        assertEquals(PayInterrupt.SIGN_IN, step.reason)
        assertNull("no raw server text", step.detail)
        assertNull(step.order)
        assertTrue(cart.state.value.resumeUpiAfterSignIn)
        assertEquals(0, count(ordersKey))
        assertEquals(0, count(createKey))
        assertEquals("the cart is untouched", 1, cart.state.value.lines.size)
    }

    @Test fun afterSignInTheGuestCarriesOnWithUpi() {
        tokens.clear()
        deps.signedIn.value = false
        reply(ordersKey, onlineOrder, 201)
        reply(createKey, createOrder)
        val cart = upiCart()
        cart.place { }
        assertFalse("still a guest: nothing to resume", cart.resumeAfterSignIn { })

        signIn()
        assertTrue(cart.resumeAfterSignIn { })
        cart.awaitSheet()
        assertEquals(1, count(ordersKey))
        assertEquals(listOf("Bearer fresh"), authOf(createKey))
        assertEquals("ONLINE_UPI", cart.state.value.options.payment)
        assertFalse(cart.state.value.resumeUpiAfterSignIn)
    }

    @Test fun aRejectedSessionOnCreateOrderAsksForSignInAndResumesTheSameOrder() {
        reply(ordersKey, onlineOrder, 201)
        replyOnly(createKey, notAuthenticated, 401)
        reply(refreshKey, """{"detail":"Refresh token revoked"}""", 401)
        val cart = upiCart()
        cart.place { }
        until { cart.state.value.pay is PayStep.Interrupted }

        val step = cart.state.value.pay as PayStep.Interrupted
        assertEquals(PayInterrupt.SIGN_IN, step.reason)
        assertNull("never the raw 'Not authenticated'", step.detail)
        assertEquals(42, step.order!!.id)
        assertTrue(cart.state.value.resumeUpiAfterSignIn)
        assertNull("the rejected session was cleared", tokens.read())
        assertEquals(1, cart.state.value.lines.size)

        replyOnly(createKey, createOrder)
        signIn()
        assertTrue(cart.resumeAfterSignIn { })
        assertEquals(42, cart.awaitSheet().order.id)
        assertEquals("the order is not placed twice", 1, count(ordersKey))
        assertEquals("Bearer fresh", authOf(createKey).last())
    }

    @Test fun onlyA401BecomesASignInPrompt() {
        assertEquals(PayInterrupt.SIGN_IN, interruptFor(401, PayInterrupt.FAILED))
        assertEquals(PayInterrupt.FAILED, interruptFor(500, PayInterrupt.FAILED))
        assertEquals(PayInterrupt.UNVERIFIED, interruptFor(403, PayInterrupt.UNVERIFIED))
        assertEquals(PayInterrupt.FAILED, interruptFor(null, PayInterrupt.FAILED))
        assertTrue(canStartOnlinePayment(signedIn = true, hasAccessToken = true))
        assertFalse(canStartOnlinePayment(signedIn = false, hasAccessToken = true))
        assertFalse(canStartOnlinePayment(signedIn = true, hasAccessToken = false))
    }

    @Test fun signInPromptReadsInBothLanguages() {
        for (key in listOf(PayInterrupt.SIGN_IN.messageKey, "razorpay.signInTitle", "razorpay.signInToPay")) {
            val entry = Strings.table[key]
            assertTrue(key, entry != null && entry.first.isNotBlank() && entry.second.isNotBlank())
            assertFalse(key, entry!!.first.contains("Not authenticated"))
        }
    }

    // ---------------------------------------------------------------- Google Maps vs OpenStreetMap

    @Test fun googleMapWheneverAKeyIsBuiltInAndLowDataIsOff() {
        assertEquals(MapsEngine.GOOGLE, mapsEngineFor("TESTKEY-not-real-0000abcd", lowBandwidth = false))
        assertEquals(MapsEngine.OSM, mapsEngineFor("TESTKEY-not-real-0000abcd", lowBandwidth = true))
        assertEquals(MapsEngine.OSM, mapsEngineFor("", lowBandwidth = false))
        assertEquals(MapsEngine.OSM, mapsEngineFor("   ", lowBandwidth = false))
        assertEquals(MapsEngine.OSM, mapsEngineFor(null, lowBandwidth = false))
    }

    @Test fun lowDataIsOffOnAFreshInstallEvenOnASlowMeteredNetwork() {
        val fresh = FeatureSettings()
        assertEquals(false, fresh.liteOverride)
        assertFalse(isBasementLiteActive(fresh.liteOverride, downlinkKbps = 120, isMetered = true))
        assertEquals(MapsEngine.GOOGLE, mapsEngineFor("TESTKEY-not-real-0000abcd", isBasementLiteActive(fresh.liteOverride, 120, true)))

        val auto = FeatureSettings(basementLiteOverride = null, basementLiteAuto = true)
        assertNull(auto.liteOverride)
        assertTrue(isBasementLiteActive(auto.liteOverride, downlinkKbps = 120, isMetered = true))
        assertTrue(isBasementLiteActive(FeatureSettings(basementLiteOverride = true).liteOverride, 50_000, false))
    }

    @Test fun lowDataChoicesSurviveARestart() {
        fun roundTrip(s: FeatureSettings) =
            SandosJson.decodeFromString(FeatureSettings.serializer(), SandosJson.encodeToString(FeatureSettings.serializer(), s))
        assertEquals(false, roundTrip(FeatureSettings()).liteOverride)
        assertNull("Auto is kept", roundTrip(FeatureSettings(basementLiteOverride = null, basementLiteAuto = true)).liteOverride)
        assertEquals(true, roundTrip(FeatureSettings(basementLiteOverride = true)).liteOverride)
        assertEquals("settings saved before v3.3.1 read as Off", false, SandosJson.decodeFromString(FeatureSettings.serializer(), "{}").liteOverride)
    }

    @Test fun diagnosticShowsTheEngineAndOnlyTheLastFourOfTheKey() {
        val key = "TESTKEY-not-real-000000000000000000abcd"
        val label = mapsEngineLabel(key)
        assertEquals("Maps engine: Google Maps SDK (key ...abcd)", label)
        assertFalse(label.contains(key))
        assertFalse(label.contains(key.takeLast(MAPS_KEY_VISIBLE_CHARS + 1)))
        assertEquals("Maps engine: Google Maps SDK (key ...abcd)", mapsEngineLabel("  $key \n"))

        assertEquals("Maps engine: OpenStreetMap fallback (no local key)", mapsEngineLabel(""))
        assertEquals("Maps engine: OpenStreetMap fallback (no local key)", mapsEngineLabel("  "))
        assertEquals("Maps engine: OpenStreetMap fallback (no local key)", mapsEngineLabel(null))

        assertEquals("a short key is never shown whole", "f", maskedKeyTail("ef"))
        assertEquals("", maskedKeyTail("z"))
        assertEquals("ghij", maskedKeyTail("abcdefghij"))
        for (n in 1..60) {
            val k = "k".repeat(n)
            assertTrue(maskedKeyTail(k).length <= MAPS_KEY_VISIBLE_CHARS)
            assertTrue(maskedKeyTail(k).length < n)
        }
    }

    // ---------------------------------------------------------------- the kitchen pin

    @Test fun kitchenPinUsesTheBranchTheServerUses() {
        val thoraipakkam = storeAnchorPoint(Store(1, "THORAIPAKKAM", "Sandos Thoraipakkam"))
        assertEquals(MapPoint(12.9416, 80.2362), thoraipakkam)
        assertEquals(BACKEND_BRANCH_FALLBACK, thoraipakkam)
        assertEquals("an unknown branch falls back to the server's own point", BACKEND_BRANCH_FALLBACK, storeAnchorPoint(Store(9, "NEWBRANCH", "Sandos New")))
        assertEquals(BACKEND_BRANCH_FALLBACK, storeAnchorPoint(null))
        assertEquals("real coordinates always win", MapPoint(12.95, 80.24), storeAnchorPoint(Store(1, "THORAIPAKKAM", "x", storeLat = 12.95, storeLng = 80.24)))
        assertEquals("(0, 0) is not a place", BACKEND_BRANCH_FALLBACK, storeAnchorPoint(Store(1, "THORAIPAKKAM", "x", storeLat = 0.0, storeLng = 0.0)))
    }

    @Test fun branchCoordinatesAreReadUnderAnyServerSpelling() {
        for (body in listOf(
            """{"id":1,"code":"THORAIPAKKAM","storeLat":12.95,"storeLng":80.24}""",
            """{"id":1,"code":"THORAIPAKKAM","store_lat":12.95,"store_lng":80.24}""",
            """{"id":1,"code":"THORAIPAKKAM","lat":12.95,"lng":80.24}""",
            """{"id":1,"code":"THORAIPAKKAM","latitude":12.95,"longitude":80.24}""",
        )) {
            val store = SandosJson.decodeFromString(Store.serializer(), body)
            assertEquals(body, MapPoint(12.95, 80.24), storeAnchorPoint(store))
        }
    }
}
