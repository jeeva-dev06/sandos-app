package com.sandos.app

import com.sandos.app.data.Address
import com.sandos.app.data.AddressBody
import com.sandos.app.data.LiveFrame
import com.sandos.app.data.MemoryPreferences
import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.Network
import com.sandos.app.data.Order
import com.sandos.app.data.Settings
import com.sandos.app.data.TokenPair
import com.sandos.app.domain.CartLine
import com.sandos.app.state.AccountViewModel
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import com.sandos.app.state.GroupViewModel
import com.sandos.app.state.MenuViewModel
import com.sandos.app.state.OrdersViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class StateTest {
    private val server = MockWebServer()
    private val bodies = CopyOnWriteArrayList<Pair<String, String>>()
    private val replies = ConcurrentHashMap<String, MockResponse>()
    private val prefs = MemoryPreferences(Settings(storeCode = "THORAIPAKKAM", mode = "SELF_PICKUP"))
    private val tokens = MemoryTokenStore(TokenPair("a", "r"))
    private lateinit var deps: Deps

    @Before fun start() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val key = request.method + " " + request.requestUrl!!.encodedPath.removePrefix("/api/v1/app")
                bodies += key to request.body.readUtf8()
                return replies[key]?.clone() ?: MockResponse().setResponseCode(404).setBody("""{"detail":"missing $key"}""")
            }
        }
        server.start()
        reply("POST /quote", fixtureText("quote.json"))
        deps = Deps(Network(tokens, { server.url("/").toString() }).api, tokens, prefs)
    }

    @After fun stop() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun reply(key: String, body: String, code: Int = 200) {
        replies[key] = MockResponse().setResponseCode(code).setBody(body)
    }

    private fun <T> StateFlow<T>.await(test: (T) -> Boolean): T = runBlocking { withTimeout(5_000) { first { test(it) } } }

    private fun until(test: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!test()) delay(10) } }

    private val line = CartLine(menuItemId = 1, name = "Fries", unitPrice = 100.0)

    @Test fun cartIsQuotedAndPersisted() {
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(line)
        val state = cart.state.await { it.quote != null }
        assertFalse(state.quoting)
        assertEquals(1, CartViewModel(deps).state.value.lines.size)
        assertTrue(prefs.value.cartJson.contains("Fries"))
    }

    @Test fun quoteErrorsAreShown() {
        reply("POST /quote", """{"detail":"Sold out"}""", 409)
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(line)
        assertEquals("Sold out", cart.state.await { it.quoteError != null }.quoteError)
    }

    @Test fun retryingAnOrderReusesItsClientId() {
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(line)
        val first = cart.orderBody()!!.clientOrderId
        assertEquals(first, cart.orderBody()!!.clientOrderId)
        cart.add(line)
        assertNotEquals(first, cart.orderBody()!!.clientOrderId)
    }

    @Test fun cutleryIsOffByDefaultAndExtrasAreConditional() {
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(line)
        cart.setOptions { it.copy(giftNote = "hi", gstin = "33ABCDE1234F1Z5", addressId = 4) }
        val body = cart.orderBody()!!
        assertFalse(body.includeCutlery)
        assertNull(body.giftNote)
        assertNull(body.billingGstin)
        assertNull(body.addressId)
        assertEquals("PAY_AT_PICKUP", body.paymentMethod)
    }

    @Test fun checkoutBlockers() {
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        assertEquals("cart.empty", cart.blocker())
        cart.add(line)
        assertNull(cart.blocker())
        prefs.update { it.copy(mode = "DELIVERY") }
        assertEquals("checkout.needAddress", cart.blocker())
        prefs.update { it.copy(mode = "DINE_IN") }
        assertEquals("checkout.badTable", cart.blocker())
        prefs.update { it.copy(tableNumber = "7") }
        cart.setOptions { it.copy(gstInvoice = true, gstin = "bad") }
        assertEquals("checkout.badGstin", cart.blocker())
    }

    @Test fun placingAnOrderEmptiesTheCart() {
        reply("POST /orders", fixtureText("order.json"), 201)
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(line)
        var placed: Order? = null
        cart.place { placed = it }
        until { placed != null }
        assertEquals("NEW", placed!!.status)
        assertTrue(cart.state.value.lines.isEmpty())
    }

    @Test fun otpSignInStoresTokens() {
        tokens.clear()
        deps.signedIn.value = false
        reply("POST /auth/request-otp", """{"message":"OTP sent","devOtp":"123456"}""")
        reply("POST /auth/verify-otp", """{"accessToken":"x","refreshToken":"y","customer":{"phone":"9876543210"}}""")
        val account = AccountViewModel(deps)
        account.requestOtp("9876543210")
        assertEquals("123456", account.state.await { it.devOtp != null }.devOtp)
        account.verifyOtp("123456") {}
        deps.signedIn.await { it }
        assertEquals("x", tokens.read()!!.accessToken)
    }

    @Test fun deletionNeedsTheWordAndReportsActiveOrders() {
        reply("DELETE /me", """{"detail":"Order S-1 is still in progress."}""", 409)
        val account = AccountViewModel(deps)
        account.deleteAccount("delete please") {}
        assertTrue(bodies.none { it.first == "DELETE /me" })
        account.deleteAccount("DELETE") {}
        assertEquals("Order S-1 is still in progress.", account.state.await { it.deleteBlocked != null }.deleteBlocked)
        assertTrue(deps.signedIn.value)
        assertTrue(bodies.single { it.first == "DELETE /me" }.second.contains("\"confirmText\":\"DELETE\""))
    }

    @Test fun successfulDeletionEndsTheSession() {
        reply("DELETE /me", """{"ok":true}""")
        AccountViewModel(deps).deleteAccount("DELETE") {}
        deps.signedIn.await { !it }
        assertNull(tokens.read())
    }

    @Test fun failedFavouriteIsRolledBack() {
        val account = AccountViewModel(deps)
        account.toggleFavorite(5)
        deps.notice.await { it != null }
        until { account.state.value.favorites.isEmpty() }
    }

    @Test fun liveFramesUpdateTheTrackedOrder() {
        reply("GET /orders/7", """{"order":{"id":7,"status":"NEW"}}""")
        reply("GET /orders/7/messages", """{"messages":[],"presets":["Hi"]}""")
        val orders = OrdersViewModel(deps)
        orders.track(7)
        orders.state.await { it.current != null && it.presets.isNotEmpty() }
        orders.onFrame(LiveFrame(type = "ORDER_UPDATED", orderId = 7, order = Order(id = 7, status = "READY")))
        assertEquals("READY", orders.state.value.current!!.status)
        orders.onFrame(LiveFrame(type = "ORDER_UPDATED", orderId = 8, order = Order(id = 8, status = "NEW")))
        assertEquals(7, orders.state.value.current!!.id)
        orders.stopTracking()
    }

    @Test fun bareRiderFixMovesTheTrackedRiderAtOnce() {
        reply("GET /orders/7", """{"order":{"id":7,"status":"OUT_FOR_DELIVERY","etaMins":9}}""")
        reply("GET /orders/7/messages", """{"messages":[],"presets":["Hi"]}""")
        val orders = OrdersViewModel(deps)
        orders.track(7)
        orders.state.await { it.current != null && it.presets.isNotEmpty() }
        orders.onFrame(LiveFrame(type = "RIDER_LOCATION", orderId = 7, lat = 12.915, lng = 80.2, at = "2026-12-14T12:00:00+00:00", etaMins = 3))
        val moved = orders.state.value.current!!
        assertEquals(12.915, moved.riderLocation!!.lat, 1e-9)
        assertEquals(3, moved.etaMins)
        // A fix for someone else's order changes nothing here.
        orders.onFrame(LiveFrame(type = "RIDER_LOCATION", orderId = 8, lat = 13.0, lng = 80.3))
        assertEquals(12.915, orders.state.value.current!!.riderLocation!!.lat, 1e-9)
        orders.stopTracking()
    }

    @Test fun guestsRemoveOnlyTheirOwnGroupLines() {
        prefs.update { it.copy(participantName = "Ravi") }
        val cart = """{"code":"SND-AAAAAA","status":"OPEN","isHost":false}"""
        reply("GET /group-carts/SND-AAAAAA", """{"groupCart":$cart}""")
        reply("POST /group-carts/SND-AAAAAA/items", """{"itemId":3,"editKey":"k3","groupCart":$cart}""")
        val group = GroupViewModel(deps)
        group.open("SND-AAAAAA")
        group.state.await { it.cart != null && !it.busy }
        assertFalse(group.canRemove(3))
        group.add(1, emptyList(), null)
        until { group.canRemove(3) }
        assertFalse(group.canRemove(4))
    }

    @Test fun unreachableServerDoesNotBlockTheApp() {
        server.shutdown()
        val menu = MenuViewModel(deps, "2.1.0")
        menu.checkConfig()
        menu.refresh()
        val state = menu.state.await { it.error != null }
        assertFalse(state.blocked)
        assertNull(state.config)
    }

    @Test fun maintenanceAndForceUpdateBlock() {
        reply("GET /config", """{"maintenanceMode":true,"maintenanceMessage":"Back soon"}""")
        val menu = MenuViewModel(deps, "2.1.0")
        menu.checkConfig()
        assertTrue(menu.state.await { it.config != null }.blocked)
        reply("GET /config", """{"forceUpdate":true}""")
        menu.checkConfig()
        assertTrue(menu.state.await { it.config?.forceUpdate == true }.blocked)
    }

    @Test fun saveAddressSendsOptionalCoordinatesAndClearsWhenDetached() {
        val sample = """{"id":5,"label":"Home","recipientName":"Priya","recipientPhone":"9876500000","addressLine1":"4, Lake View","city":"Chennai","pincode":"600097","lat":12.94,"lng":80.23,"isDefault":true,"deliveryPresets":[]}"""
        reply("POST /addresses", """{"address":$sample}""", 201)
        reply("PATCH /addresses/5", """{"address":{"id":5,"label":"Home","recipientName":"Priya","recipientPhone":"9876500000","addressLine1":"4, Lake View","city":"Chennai","pincode":"600097","lat":null,"lng":null,"isDefault":true,"deliveryPresets":[]}}""")
        reply("GET /addresses", """{"addresses":[$sample]}""")

        val account = AccountViewModel(deps)
        var saved: Address? = null
        val body = AddressBody("Home", "Priya", "9876500000", "4, Lake View", city = "Chennai", pincode = "600097", lat = 12.94, lng = 80.23)
        account.saveAddress(null, body) { saved = it }
        until { saved != null }
        val postBody = bodies.single { it.first == "POST /addresses" }.second
        assertTrue(postBody.contains("\"lat\":12.94"))
        assertTrue(postBody.contains("\"lng\":80.23"))

        var cleared: Address? = null
        account.saveAddress(5, body.copy(lat = null, lng = null), clearPin = true) { cleared = it }
        until { cleared != null }
        val patchBody = bodies.single { it.first == "PATCH /addresses/5" }.second
        assertTrue(patchBody.contains("\"lat\":null"))
        assertTrue(patchBody.contains("\"lng\":null"))
    }
}
