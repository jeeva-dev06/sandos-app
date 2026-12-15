package com.sandos.app

import com.sandos.app.data.MemoryPreferences
import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.Network
import com.sandos.app.data.Order
import com.sandos.app.data.SandosJson
import com.sandos.app.data.Settings
import com.sandos.app.data.TokenPair
import com.sandos.app.data.features.MapsAddressComponent
import com.sandos.app.data.features.MapsPlace
import com.sandos.app.data.features.MapsRoute
import com.sandos.app.data.features.PaymentStatus
import com.sandos.app.data.features.PaymentsConfig
import com.sandos.app.data.features.RazorpayOrder
import com.sandos.app.data.features.RazorpayPrefill
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.features.GatewayResult
import com.sandos.app.domain.features.MapPoint
import com.sandos.app.domain.features.PayInterrupt
import com.sandos.app.domain.features.PayStep
import com.sandos.app.domain.features.PlacesSession
import com.sandos.app.domain.features.REVERSE_GEOCODE_DEBOUNCE_MS
import com.sandos.app.domain.features.RAZORPAY_THEME_COLOR
import com.sandos.app.domain.features.ReverseGeocodeDebouncer
import com.sandos.app.domain.features.boundsOf
import com.sandos.app.domain.features.decodePolyline
import com.sandos.app.domain.features.gatewayErrorResult
import com.sandos.app.domain.features.isRoadRoute
import com.sandos.app.domain.features.isValidSessionToken
import com.sandos.app.domain.features.needsGateway
import com.sandos.app.domain.features.offlinePaymentMethods
import com.sandos.app.domain.features.onGatewayResult
import com.sandos.app.domain.features.onServerStatus
import com.sandos.app.domain.features.onlinePaymentAvailable
import com.sandos.app.domain.features.paymentMethodLabelKey
import com.sandos.app.domain.features.paymentSummary
import com.sandos.app.domain.features.pickedAddress
import com.sandos.app.domain.features.pointAlong
import com.sandos.app.domain.features.razorpayCheckoutOptions
import com.sandos.app.domain.features.routeBody
import com.sandos.app.domain.features.routeLine
import com.sandos.app.domain.features.showTestModeBadge
import com.sandos.app.domain.features.useGoogleMap
import com.sandos.app.domain.paymentMethods
import com.sandos.app.i18n.Strings
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** v3.3.0: Google Maps proxy, Places address picker and Razorpay UPI checkout, against the backend's contracts. */
@OptIn(ExperimentalCoroutinesApi::class)
class V33IntegrationsTest {
    private val server = MockWebServer()
    private val calls = CopyOnWriteArrayList<Pair<String, String>>()
    private val replies = ConcurrentHashMap<String, MutableList<MockResponse>>()
    private val prefs = MemoryPreferences(Settings(storeCode = "THORAIPAKKAM", mode = "SELF_PICKUP"))
    private val tokens = MemoryTokenStore(TokenPair("a", "r"))
    private lateinit var deps: Deps

    @Before fun start() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val key = request.method + " " + request.requestUrl!!.encodedPath
                calls += key to request.body.readUtf8()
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

    private fun until(test: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!test()) delay(10) } }

    private fun bodiesOf(key: String) = calls.filter { it.first == key }.map { Json.parseToJsonElement(it.second).jsonObject }

    private fun count(key: String) = calls.count { it.first == key }

    // A Google-format polyline encoder (the backend's `encode_polyline`), for round trips.
    private fun encode(points: List<MapPoint>): String {
        val out = StringBuilder()
        var last = 0L to 0L
        for (p in points) {
            val now = Math.round(p.lat * 1e5) to Math.round(p.lng * 1e5)
            for ((value, before) in listOf(now.first to last.first, now.second to last.second)) {
                var delta = value - before
                delta = if (delta < 0) (delta shl 1).inv() else delta shl 1
                while (delta >= 0x20) {
                    out.append(((0x20 or (delta and 0x1F).toInt()) + 63).toChar())
                    delta = delta shr 5
                }
                out.append((delta + 63).toInt().toChar())
            }
            last = now
        }
        return out.toString()
    }

    private val kitchen = MapPoint(12.9396, 80.2335)
    private val home = MapPoint(12.9510, 80.2440)

    // ---------------------------------------------------------------- route decoding + fallback

    @Test fun decodesGooglesReferencePolyline() {
        val points = decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, points.size)
        assertEquals(38.5, points[0].lat, 1e-9)
        assertEquals(-120.2, points[0].lng, 1e-9)
        assertEquals(40.7, points[1].lat, 1e-9)
        assertEquals(-120.95, points[1].lng, 1e-9)
        assertEquals(43.252, points[2].lat, 1e-9)
        assertEquals(-126.453, points[2].lng, 1e-9)
    }

    @Test fun roundTripsTheServersEncoding() {
        val road = listOf(kitchen, MapPoint(12.9431, 80.2368), MapPoint(12.9477, 80.2399), home)
        val back = decodePolyline(encode(road))
        assertEquals(road.size, back.size)
        road.zip(back).forEach { (a, b) -> assertEquals(a.lat, b.lat, 1e-5); assertEquals(a.lng, b.lng, 1e-5) }
    }

    @Test fun malformedPolylinesDecodeToNothing() {
        assertTrue(decodePolyline("").isEmpty())
        assertTrue(decodePolyline("_p~iF~ps|U_").isEmpty())
        assertTrue(decodePolyline("  \u0001").isEmpty())
    }

    @Test fun parsesTheBackendRouteReply() {
        val route = SandosJson.decodeFromString(
            MapsRoute.serializer(),
            """{"encoded_polyline":"${encode(listOf(kitchen, home))}","distance_meters":4210,"duration_seconds":780,"eta_minutes":13,"provider":"google","cached":true}""",
        )
        assertEquals(4210, route.distanceMeters)
        assertEquals(13, route.etaMinutes)
        assertTrue(route.cached)
        assertTrue(isRoadRoute(route))
        assertEquals(2, routeLine(route, kitchen, home).size)
    }

    @Test fun aFailedOrStraightRouteFallsBackToTheTwoPins() {
        assertEquals(listOf(kitchen, home), routeLine(null, kitchen, home))
        assertEquals(listOf(kitchen, home), routeLine(MapsRoute(encodedPolyline = "@@@"), kitchen, home))
        assertEquals(listOf(kitchen, home), routeLine(MapsRoute(encodedPolyline = "", provider = "google"), kitchen, home))
        val straight = MapsRoute(encodedPolyline = encode(listOf(kitchen, home)), provider = "haversine")
        assertFalse("a straight line is not a road", isRoadRoute(straight))
        assertTrue(isRoadRoute(straight.copy(provider = "osrm")))
    }

    @Test fun neverAsksTheServerToRouteAPhoneWithoutAFix() {
        assertNull(routeBody(MapPoint(0.0, 0.0), home))
        assertNull(routeBody(kitchen, MapPoint(91.0, 80.0)))
        val body = assertNotNullAndGet(routeBody(kitchen, home))
        assertEquals(kitchen.lat, body.origin.lat, 0.0)
        assertEquals(home.lng, body.destination.lng, 0.0)
    }

    private fun <T> assertNotNullAndGet(value: T?): T {
        assertNotNull(value)
        return value!!
    }

    @Test fun routeAndAddressCallsMatchTheBackendContract() = runBlocking {
        reply("POST /api/v1/maps/route", """{"encoded_polyline":"${encode(listOf(kitchen, home))}","distance_meters":1800,"duration_seconds":420,"eta_minutes":7,"provider":"osrm","cached":false}""")
        reply("GET /api/v1/maps/reverse-geocode", """{"place_id":"ChIJabc","formatted_address":"12, Rajiv Gandhi Salai, Chennai 600097","lat":12.95,"lng":80.24,"address_components":[],"provider":"google","cached":true}""")
        reply("GET /api/v1/maps/geocode", """{"place_id":"ChIJgeo","formatted_address":"Thoraipakkam, Chennai","lat":12.94,"lng":80.23,"address_components":[],"provider":"google","cached":false}""")
        reply("POST /api/v1/maps/places/autocomplete", """{"suggestions":[{"place_id":"ChIJxyz","text":"Sandos, OMR","main_text":"Sandos","secondary_text":"OMR, Chennai"}]}""")
        reply("GET /api/v1/maps/places/ChIJxyz", """{"place_id":"ChIJxyz","formatted_address":"Sandos, OMR, Chennai 600097","lat":12.94,"lng":80.23,"address_components":[{"long_name":"600097","short_name":"600097","types":["postal_code"]}],"provider":"google","cached":false}""")
        reply("GET /api/v1/maps/config", """{"provider":"google","places_enabled":true,"traffic_mode":"essentials","daily_cap_reached":false}""")

        val route = deps.api.mapsRoute(routeBody(kitchen, home)!!)
        assertEquals("osrm", route.provider)
        val sent = bodiesOf("POST /api/v1/maps/route").single()
        assertEquals(setOf("origin", "destination"), sent.keys)
        assertEquals(setOf("lat", "lng"), sent["origin"]!!.jsonObject.keys)

        assertEquals("ChIJabc", deps.api.mapsReverseGeocode(12.95, 80.24).placeId)
        assertEquals("ChIJgeo", deps.api.mapsGeocode("Thoraipakkam").placeId)
        val session = PlacesSession()
        val token = session.tokenForQuery()
        assertEquals("Sandos", deps.api.mapsAutocomplete(com.sandos.app.data.features.AutocompleteBody("sand", token)).suggestions.single().mainText)
        assertEquals(token, bodiesOf("POST /api/v1/maps/places/autocomplete").single()["session_token"]!!.jsonPrimitive.content)
        assertEquals("600097", deps.api.mapsPlace("ChIJxyz", session.finish()).addressComponents.single().longName)
        assertTrue(deps.api.mapsConfig().placesEnabled)

        val urls = server.requestCount
        assertTrue(urls >= 6)
    }

    @Test fun autocompleteOmitsAMissingTokenAndDetailsCarryTheSessionInTheQuery() = runBlocking {
        reply("POST /api/v1/maps/places/autocomplete", """{"suggestions":[]}""")
        reply("GET /api/v1/maps/places/ChIJxyz", """{"place_id":"ChIJxyz","formatted_address":"x","lat":12.9,"lng":80.2}""")
        deps.api.mapsAutocomplete(com.sandos.app.data.features.AutocompleteBody("om"))
        assertFalse(bodiesOf("POST /api/v1/maps/places/autocomplete").single().containsKey("session_token"))
        val details = server.run {
            deps.api.mapsPlace("ChIJxyz", "tok_123")
            var last: RecordedRequest? = null
            repeat(requestCount) { last = takeRequest() }
            last!!
        }
        assertEquals("tok_123", details.requestUrl!!.queryParameter("session_token"))
    }

    @Test fun pointsAlongTheRoadAndFramesEveryPin() {
        val line = listOf(kitchen, MapPoint(12.9396, 80.2440), home)
        assertEquals(kitchen, pointAlong(line, 0f))
        assertEquals(home.lat, pointAlong(line, 1f)!!.lat, 1e-9)
        val mid = pointAlong(line, 0.5f)!!
        assertTrue(mid.lat in kitchen.lat..home.lat && mid.lng in kitchen.lng..home.lng)
        val single = boundsOf(listOf(kitchen))!!
        assertTrue("a single pin still gets a street-level frame", single.north - single.south >= 0.004 - 1e-12)
        assertNull(boundsOf(listOf(MapPoint(0.0, 0.0))))
    }

    @Test fun googleMapOnlyWithAKeyAndNotInLiteMode() {
        assertFalse(useGoogleMap("", lowBandwidth = false))
        assertFalse(useGoogleMap("   ", lowBandwidth = false))
        assertFalse(useGoogleMap("AIzaFake", lowBandwidth = true))
        assertTrue(useGoogleMap("AIzaFake", lowBandwidth = false))
        // The repository never carries a key: a clean checkout builds the OpenStreetMap fallback.
        assertEquals(String::class, BuildConfig.GOOGLE_MAPS_API_KEY::class)
    }

    // ---------------------------------------------------------------- Places session + pin-drop debounce

    @Test fun onePlacesSessionTokenPerSearch() {
        var n = 0
        val session = PlacesSession { "tok-${++n}" }
        assertFalse(session.isOpen)
        val first = session.tokenForQuery()
        assertEquals(first, session.tokenForQuery())
        assertEquals(first, session.tokenForQuery())
        assertEquals(first, session.finish())
        assertFalse(session.isOpen)
        val second = session.tokenForQuery()
        assertNotEquals(first, second)
        session.reset()
        assertNotEquals(second, session.tokenForQuery())
        assertEquals(3, n)
    }

    @Test fun realSessionTokensMatchTheServerPattern() {
        val token = PlacesSession().tokenForQuery()
        assertTrue(token, isValidSessionToken(token))
        assertFalse(isValidSessionToken("has space"))
        assertFalse(isValidSessionToken("x".repeat(65)))
    }

    @Test fun pinDropLooksUpOnlyWhereTheCameraSettles() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val looked = mutableListOf<MapPoint>()
        val results = mutableListOf<String>()
        val debouncer = ReverseGeocodeDebouncer(scope, lookup = { p: MapPoint -> looked += p; "addr ${p.lat}" }, onResult = { _, r: String -> results += r })
        assertEquals(600L, REVERSE_GEOCODE_DEBOUNCE_MS)

        assertTrue(debouncer.submit(MapPoint(12.90, 80.20)))
        scope.advanceTimeBy(300)
        assertTrue(debouncer.submit(MapPoint(12.91, 80.21)))
        scope.advanceTimeBy(300)
        assertTrue(debouncer.submit(MapPoint(12.92, 80.22)))
        scope.advanceTimeBy(599)
        scope.runCurrent()
        assertTrue("nothing before 600 ms of stillness", looked.isEmpty())
        scope.advanceTimeBy(2)
        scope.runCurrent()
        assertEquals(listOf(MapPoint(12.92, 80.22)), looked)
        assertEquals(1, results.size)

        // A nudge of a few metres is the same address; a picked search result is already known.
        assertFalse(debouncer.submit(MapPoint(12.92002, 80.22002)))
        debouncer.markKnown(MapPoint(12.95, 80.25))
        assertFalse(debouncer.submit(MapPoint(12.95, 80.25)))
        assertFalse(debouncer.submit(MapPoint(0.0, 0.0)))
        scope.advanceTimeBy(1_000)
        scope.runCurrent()
        assertEquals(1, looked.size)
    }

    @Test fun aFailedLookUpIsReportedAndCanBeRetried() {
        val scope = TestScope(StandardTestDispatcher())
        var errors = 0
        var fail = true
        val debouncer = ReverseGeocodeDebouncer(scope, lookup = { _: MapPoint -> if (fail) error("503") else "ok" }, onResult = { _, _: String -> }, onError = { _, _ -> errors++ })
        debouncer.submit(MapPoint(12.9, 80.2))
        scope.advanceTimeBy(700)
        scope.runCurrent()
        assertEquals(1, errors)
        fail = false
        assertTrue("the same spot is retried after a failure", debouncer.submit(MapPoint(12.9, 80.2)))
    }

    @Test fun aPickedPlaceFillsTheAddressForm() {
        val place = MapsPlace(
            placeId = "ChIJ1", formattedAddress = "12, 4th Main Rd, Kandanchavadi, Perungudi, Chennai, Tamil Nadu 600096, India",
            lat = 12.96, lng = 80.24,
            addressComponents = listOf(
                MapsAddressComponent("12", "12", listOf("street_number")),
                MapsAddressComponent("4th Main Road", "4th Main Rd", listOf("route")),
                MapsAddressComponent("Kandanchavadi", "Kandanchavadi", listOf("sublocality_level_2", "sublocality")),
                MapsAddressComponent("Perungudi", "Perungudi", listOf("sublocality_level_1", "sublocality")),
                MapsAddressComponent("Chennai", "Chennai", listOf("locality", "political")),
                MapsAddressComponent("600096", "600096", listOf("postal_code")),
            ),
        )
        val picked = pickedAddress(place)
        assertEquals("12 4th Main Road", picked.line1)
        assertEquals("Kandanchavadi, Perungudi", picked.line2)
        assertEquals("Chennai", picked.city)
        assertEquals("600096", picked.pincode)
        assertEquals(12.96, picked.lat, 0.0)
        val bare = pickedAddress(MapsPlace(formattedAddress = "Thoraipakkam, Chennai, Tamil Nadu, India", lat = 12.94, lng = 80.23))
        assertEquals("Thoraipakkam, Chennai", bare.line1)
        assertEquals("", bare.pincode)
    }

    // ---------------------------------------------------------------- payments: pure state machine

    private val order = Order(id = 42, tokenNumber = "#S-012", paymentMethod = "ONLINE_UPI", paymentStatus = "UNPAID")
    private val rzp = RazorpayOrder("order_Abc123", 24_900, "INR", "rzp_test_key", 42, "test", RazorpayPrefill("Asha", "9876543210"))

    @Test fun gatewaySuccessGoesToServerVerification() {
        val next = onGatewayResult(PayStep.AwaitingGateway(order, rzp, opened = true), GatewayResult.Success("pay_Xyz", "order_Abc123", "sig"))
        assertEquals(PayStep.Verifying(order, rzp), next)
    }

    @Test fun cancelAndFailureKeepTheOrderForARetry() {
        val waiting = PayStep.AwaitingGateway(order, rzp, opened = true)
        assertEquals(PayStep.Interrupted(order, PayInterrupt.CANCELLED), onGatewayResult(waiting, GatewayResult.Cancelled))
        val failed = onGatewayResult(waiting, GatewayResult.Failed(2, "Bank declined")) as PayStep.Interrupted
        assertEquals(PayInterrupt.FAILED, failed.reason)
        assertEquals("Bank declined", failed.detail)
        assertSame(order, failed.order)
    }

    @Test fun aSuccessWithoutProofIsNeverTakenAsPaid() {
        val waiting = PayStep.AwaitingGateway(order, rzp, opened = true)
        assertEquals(PayInterrupt.UNVERIFIED, (onGatewayResult(waiting, GatewayResult.Success("pay_1", "order_Abc123", null)) as PayStep.Interrupted).reason)
        assertEquals(PayInterrupt.UNVERIFIED, (onGatewayResult(waiting, GatewayResult.Success("pay_1", "order_Other", "sig")) as PayStep.Interrupted).reason)
    }

    @Test fun aStaleCallbackChangesNothing() {
        assertEquals(PayStep.Idle, onGatewayResult(PayStep.Idle, GatewayResult.Cancelled))
        val verifying = PayStep.Verifying(order, rzp)
        assertEquals(verifying, onGatewayResult(verifying, GatewayResult.Success("pay_1", "order_Abc123", "sig")))
    }

    @Test fun theServerSaysHowItWasPaid() {
        val paid = onServerStatus(order, PaymentStatus(42, "PAID", true, "ONLINE_CARD", 0)) as PayStep.Paid
        assertEquals("ONLINE_CARD", paid.method)
        assertEquals("PAID", paid.order.paymentStatus)
        val upi = onServerStatus(order, PaymentStatus(42, "PAID", true, "ONLINE_UPI", 0)) as PayStep.Paid
        assertEquals("ONLINE_UPI", upi.order.paymentMethod)
        val unpaid = onServerStatus(order, PaymentStatus(42, "UNPAID", false, "ONLINE_UPI", 24_900))
        assertEquals(PayInterrupt.UNVERIFIED, (unpaid as PayStep.Interrupted).reason)
    }

    @Test fun razorpayErrorCodesMapToCancelOrFailure() {
        assertEquals(GatewayResult.Cancelled, gatewayErrorResult(0, """{"error":{"code":"BAD_REQUEST_ERROR","description":"Payment processing cancelled by user"}}"""))
        assertEquals(GatewayResult.Failed(2, "Payment failed due to network"), gatewayErrorResult(2, """{"error":{"code":"GATEWAY_ERROR","description":"Payment failed due to network"}}"""))
        assertEquals(GatewayResult.Failed(3, null), gatewayErrorResult(3, "{not json"))
        assertEquals(GatewayResult.Failed(5, "Something broke"), gatewayErrorResult(5, "Something broke"))
    }

    @Test fun onlineUpiAndCardDisplayInBothLanguages() {
        assertEquals("pay.ONLINE_UPI", paymentMethodLabelKey("ONLINE_UPI"))
        assertEquals("pay.ONLINE_CARD", paymentMethodLabelKey("ONLINE_CARD"))
        assertEquals("pay.COD", paymentMethodLabelKey("COD"))
        assertEquals("pay.WALLET", paymentMethodLabelKey("WALLET"))
        assertEquals("pay.other", paymentMethodLabelKey("SOMETHING_NEW"))
        for (key in listOf("pay.ONLINE_UPI", "pay.ONLINE_CARD", "pay.WALLET", "pay.other", "tracker.paidVia", "tracker.payDue")) {
            val entry = Strings.table[key]
            assertTrue(key, entry != null && entry.first.isNotBlank() && entry.second.isNotBlank())
        }
        assertEquals("Card", com.sandos.app.i18n.tr("en", "pay.ONLINE_CARD"))
        assertEquals("tracker.paidVia" to "pay.ONLINE_CARD", paymentSummary(order.copy(paymentStatus = "PAID", paymentMethod = "ONLINE_CARD")))
        assertEquals("tracker.payDue" to "pay.COD", paymentSummary(order.copy(paymentMethod = "COD")))
        assertNull(paymentSummary(order.copy(paymentMethod = null)))
    }

    @Test fun testModeBadgeOnlyForAnEnabledTestKey() {
        assertTrue(showTestModeBadge(PaymentsConfig(true, "rzp_test_abc", "test")))
        assertFalse(showTestModeBadge(PaymentsConfig(true, "rzp_live_abc", "live")))
        assertFalse(showTestModeBadge(PaymentsConfig(false, null, "test")))
        assertFalse(showTestModeBadge(null))
        assertTrue(onlinePaymentAvailable(null))
        assertFalse(onlinePaymentAvailable(PaymentsConfig(false)))
        val parsed = SandosJson.decodeFromString(PaymentsConfig.serializer(), """{"razorpay_enabled":true,"key_id":"rzp_test_1","mode":"test"}""")
        assertTrue(showTestModeBadge(parsed))
    }

    @Test fun checkoutSheetUsesServerAmountEmberAndUpiFirst() {
        val options = razorpayCheckoutOptions(rzp, order, "Order #S-012")
        assertEquals("rzp_test_key", options["key"]!!.jsonPrimitive.content)
        assertEquals(24_900L, options["amount"]!!.jsonPrimitive.long)
        assertEquals("INR", options["currency"]!!.jsonPrimitive.content)
        assertEquals("order_Abc123", options["order_id"]!!.jsonPrimitive.content)
        assertEquals(RAZORPAY_THEME_COLOR, options["theme"]!!.jsonObject["color"]!!.jsonPrimitive.content)
        assertEquals("#FF5722", RAZORPAY_THEME_COLOR)
        assertEquals("9876543210", options["prefill"]!!.jsonObject["contact"]!!.jsonPrimitive.content)
        val display = options["config"]!!.jsonObject["display"]!!.jsonObject
        assertEquals("block.upi", (display["sequence"] as JsonArray).first().jsonPrimitive.content)
        assertEquals("upi", display["blocks"]!!.jsonObject["upi"]!!.jsonObject["instruments"]!!.jsonArray.first().jsonObject["method"]!!.jsonPrimitive.content)
        assertEquals("42", options["notes"]!!.jsonObject["sandos_order_id"]!!.jsonPrimitive.content)
    }

    @Test fun walletPaidOrdersSkipTheSheetAndReorderStaysOffline() {
        assertTrue(needsGateway(order))
        assertFalse(needsGateway(order.copy(paymentMethod = "WALLET", paymentStatus = "PAID")))
        assertFalse(needsGateway(order.copy(paymentMethod = "COD")))
        assertEquals(listOf("COD"), offlinePaymentMethods(paymentMethods("DELIVERY")))
        assertEquals(listOf("PAY_AT_PICKUP"), offlinePaymentMethods(paymentMethods("SELF_PICKUP")))
    }

    // ---------------------------------------------------------------- payments: the checkout ViewModel end to end

    private val line = CartLine(menuItemId = 1, name = "Fries", unitPrice = 100.0)
    private val onlineOrder = """{"order":{"id":42,"status":"NEW","tokenNumber":"#S-012","paymentMethod":"ONLINE_UPI","paymentStatus":"UNPAID","fulfillmentType":"SELF_PICKUP","grandTotal":249.0}}"""
    private val createOrder = """{"razorpay_order_id":"order_Abc123","amount_paise":24900,"currency":"INR","key_id":"rzp_test_key","order_id":42,"mode":"test","prefill":{"name":"Asha","contact":"9876543210"}}"""

    private fun onlineCart(): CartViewModel {
        reply("POST /api/v1/app/orders", onlineOrder, 201)
        reply("POST /api/v1/payments/razorpay/create-order", createOrder)
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(line)
        cart.setOptions { it.copy(payment = "ONLINE_UPI") }
        return cart
    }

    private fun CartViewModel.awaitSheet(): PayStep.AwaitingGateway {
        until { state.value.pay is PayStep.AwaitingGateway }
        return state.value.pay as PayStep.AwaitingGateway
    }

    @Test fun paidOnlyAfterTheServerVerifiesThenTheCartClears() {
        reply("POST /api/v1/payments/razorpay/verify", """{"order_id":42,"payment_status":"PAID","is_paid":true,"payment_method":"ONLINE_UPI","amount_due_paise":0,"cod_amount_due":0,"razorpay_payment_id":"pay_Xyz","refund_due":false}""")
        val cart = onlineCart()
        var tracked: Order? = null
        cart.place { tracked = it }

        val sheet = cart.awaitSheet()
        assertEquals("order_Abc123", sheet.rzp.razorpayOrderId)
        assertEquals(42, bodiesOf("POST /api/v1/payments/razorpay/create-order").single()["order_id"]!!.jsonPrimitive.int)
        assertEquals("ONLINE_UPI", bodiesOf("POST /api/v1/app/orders").single()["paymentMethod"]!!.jsonPrimitive.content)
        assertEquals("the cart stays until the payment is verified", 1, cart.state.value.lines.size)
        assertNull(tracked)

        cart.gatewayOpened()
        cart.onGatewayResult(GatewayResult.Success("pay_Xyz", "order_Abc123", "sig_abc"))
        until { tracked != null }
        val verify = bodiesOf("POST /api/v1/payments/razorpay/verify").single()
        assertEquals(setOf("order_id", "razorpay_order_id", "razorpay_payment_id", "razorpay_signature"), verify.keys)
        assertEquals("pay_Xyz", verify["razorpay_payment_id"]!!.jsonPrimitive.content)
        assertEquals("sig_abc", verify["razorpay_signature"]!!.jsonPrimitive.content)
        assertEquals("PAID", tracked!!.paymentStatus)
        assertEquals("ONLINE_UPI", tracked!!.paymentMethod)
        assertTrue(cart.state.value.lines.isEmpty())
        assertTrue(cart.state.value.pay is PayStep.Paid)
    }

    @Test fun cancellingKeepsTheCartAndRetryReusesTheSameOrder() {
        reply("GET /api/v1/payments/razorpay/status/42", """{"order_id":42,"payment_status":"UNPAID","is_paid":false,"payment_method":"ONLINE_UPI","amount_due_paise":24900}""")
        val cart = onlineCart()
        var tracked: Order? = null
        cart.place { tracked = it }
        cart.awaitSheet()
        cart.gatewayOpened()
        cart.onGatewayResult(GatewayResult.Cancelled)

        val interrupted = cart.state.value.pay as PayStep.Interrupted
        assertEquals(PayInterrupt.CANCELLED, interrupted.reason)
        assertEquals(1, cart.state.value.lines.size)
        assertFalse(cart.state.value.placing)
        assertNull(tracked)

        cart.retryPayment()
        cart.awaitSheet()
        assertEquals("a retry never places a second order", 1, count("POST /api/v1/app/orders"))
        assertEquals(1, count("GET /api/v1/payments/razorpay/status/42"))
        assertEquals(2, count("POST /api/v1/payments/razorpay/create-order"))
        assertEquals(1, cart.state.value.lines.size)
    }

    @Test fun aRejectedVerificationKeepsTheCart() {
        reply("POST /api/v1/payments/razorpay/verify", """{"detail":"Invalid payment signature"}""", 400)
        reply("GET /api/v1/payments/razorpay/status/42", """{"order_id":42,"payment_status":"UNPAID","is_paid":false,"payment_method":"ONLINE_UPI"}""")
        val cart = onlineCart()
        cart.place { }
        cart.awaitSheet()
        cart.onGatewayResult(GatewayResult.Success("pay_Xyz", "order_Abc123", "forged"))
        until { cart.state.value.pay is PayStep.Interrupted }
        assertEquals(PayInterrupt.UNVERIFIED, (cart.state.value.pay as PayStep.Interrupted).reason)
        assertEquals(1, cart.state.value.lines.size)
    }

    @Test fun aLostVerifyReplyIsRecoveredFromTheStatusEndpoint() {
        reply("POST /api/v1/payments/razorpay/verify", """{"detail":"bad gateway"}""", 502)
        reply("GET /api/v1/payments/razorpay/status/42", """{"order_id":42,"payment_status":"PAID","is_paid":true,"payment_method":"ONLINE_CARD"}""")
        val cart = onlineCart()
        var tracked: Order? = null
        cart.place { tracked = it }
        cart.awaitSheet()
        cart.onGatewayResult(GatewayResult.Success("pay_Xyz", "order_Abc123", "sig"))
        until { tracked != null }
        assertEquals("ONLINE_CARD", tracked!!.paymentMethod)
        assertTrue(cart.state.value.lines.isEmpty())
    }

    @Test fun switchingToCashCancelsTheUnpaidOrderAndPlacesANewOne() {
        reply("GET /api/v1/payments/razorpay/status/42", """{"order_id":42,"payment_status":"UNPAID","is_paid":false,"payment_method":"ONLINE_UPI"}""")
        reply("POST /api/v1/app/orders/42/cancel", """{"order":{"id":42,"status":"CANCELLED","paymentMethod":"ONLINE_UPI","paymentStatus":"UNPAID"}}""")
        val cart = onlineCart()
        cart.place { }
        cart.awaitSheet()
        cart.onGatewayResult(GatewayResult.Failed(2, "Network"))
        // The next order placement answers as a counter-pay order.
        replies["POST /api/v1/app/orders"] = mutableListOf(MockResponse().setResponseCode(201).setBody(fixtureText("order.json")))

        var tracked: Order? = null
        cart.switchToCash { tracked = it }
        until { tracked != null }
        assertEquals(1, count("POST /api/v1/app/orders/42/cancel"))
        val placed = bodiesOf("POST /api/v1/app/orders")
        assertEquals(2, placed.size)
        assertEquals("PAY_AT_PICKUP", placed[1]["paymentMethod"]!!.jsonPrimitive.content)
        assertNotEquals("a cash order gets its own key", placed[0]["clientOrderId"], placed[1]["clientOrderId"])
        assertTrue(cart.state.value.lines.isEmpty())
        assertEquals(PayStep.Idle, cart.state.value.pay)
    }

    @Test fun aWalletPaidOrderNeedsNoSheet() {
        reply("POST /api/v1/app/orders", """{"order":{"id":43,"status":"NEW","paymentMethod":"WALLET","paymentStatus":"PAID"}}""", 201)
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(line)
        cart.setOptions { it.copy(payment = "ONLINE_UPI", useWallet = true) }
        var tracked: Order? = null
        cart.place { tracked = it }
        until { tracked != null }
        assertEquals(0, count("POST /api/v1/payments/razorpay/create-order"))
        assertTrue(cart.state.value.lines.isEmpty())
    }

    @Test fun onlinePaymentSwitchedOffOnTheServerBlocksTheSheet() {
        reply("GET /api/v1/payments/config", """{"razorpay_enabled":false,"key_id":null,"mode":"live"}""")
        val cart = onlineCart()
        cart.loadPaymentsConfig()
        until { cart.state.value.paymentsConfig != null }
        cart.place { }
        // The customer reads the sentence (in their language), never the string key.
        assertEquals(Strings.table.getValue("razorpay.unavailable").first, deps.notice.value)
        assertEquals(0, count("POST /api/v1/app/orders"))
        assertEquals(1, cart.state.value.lines.size)
        assertTrue(Strings.table.containsKey("razorpay.unavailable"))
    }

    @Test fun paymentAndPickerCopyIsBilingual() {
        val keys = Strings.table.keys.filter { it.startsWith("razorpay.") || it.startsWith("picker.") || it.startsWith("pay.option.") } +
            listOf("map.kitchen", "map.drop", "map.rider", "map.roadRoute", "map.straightRoute", "checkout.payUpi")
        assertTrue(keys.size >= 25)
        for (key in keys) {
            val (en, ta) = Strings.table[key] ?: error("missing $key")
            assertTrue(key, en.isNotBlank() && ta.isNotBlank())
        }
        for (interrupt in PayInterrupt.entries) assertTrue(interrupt.messageKey, Strings.table.containsKey(interrupt.messageKey))
    }
}
