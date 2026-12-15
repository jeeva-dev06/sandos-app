package com.sandos.app.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.SandosJson
import com.sandos.app.data.Settings
import com.sandos.app.data.features.RazorpayOrder
import com.sandos.app.data.parseFrame
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.IST
import com.sandos.app.domain.Schedule
import com.sandos.app.domain.features.GatewayResult
import com.sandos.app.domain.features.MapPoint
import com.sandos.app.domain.features.PayStep
import com.sandos.app.domain.features.RiderMapPhase
import com.sandos.app.domain.features.customerDropPoint
import com.sandos.app.domain.features.etaPill
import com.sandos.app.domain.features.generateMealPlannerSlots
import com.sandos.app.domain.features.pointAlong
import com.sandos.app.domain.features.riderMapPhase
import com.sandos.app.domain.features.routeLine
import com.sandos.app.domain.features.splitRoute
import com.sandos.app.domain.features.statusKey
import com.sandos.app.domain.features.storeAnchorPoint
import com.sandos.app.i18n.tr
import com.sandos.app.ui.features.CateringSheet
import com.sandos.app.ui.features.LocalMapsApiKey
import com.sandos.app.ui.features.LocalRazorpayOpener
import com.sandos.app.ui.screens.CheckoutScreen
import com.sandos.app.ui.screens.DishSheet
import com.sandos.app.ui.screens.HomeScreen
import com.sandos.app.ui.screens.OrdersScreen
import com.sandos.app.ui.screens.TrackerScreen
import com.sandos.app.ui.theme.SandosTheme
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * End-to-end customer journeys through the real screens and view models, against a fake sandos-backend that
 * answers with the exact f98ceab payloads (HTTP) and pushes the exact /ws/app frames (fed to the order model
 * as the live socket does). The Razorpay sheet is the only stand-in: it records the attempt, and the test
 * hands back the gateway's result the way MainActivity does.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class CustomerJourneyTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var h: Harness
    private val screen = mutableStateOf("none")
    private var dish: MenuItem? = null
    private val sheetsOpened = mutableListOf<RazorpayOrder>()

    @After fun stop() {
        if (::h.isInitialized) h.backend.shutdown()
    }

    /** Boots the app on [settings] and shows whatever [screen] names; the theme follows the language setting. */
    private fun start(settings: Settings = Settings(storeCode = "THORAIPAKKAM", mode = "SELF_PICKUP")) {
        h = Harness(settings = settings)
        rule.setContent {
            val prefs by h.prefs.settings.collectAsState()
            SandosTheme("light", prefs.language) {
                CompositionLocalProvider(
                    LocalMapsApiKey provides "",
                    LocalRazorpayOpener provides { _, rzp, _ -> sheetsOpened += rzp; true },
                ) {
                    when (val s = screen.value) {
                        "none" -> Box {}
                        "home" -> HomeScreen(h.app)
                        "dish" -> DishSheet(h.app, dish!!, onDismiss = { screen.value = "checkout" })
                        "checkout" -> CheckoutScreen(h.app)
                        "catering" -> CateringSheet(h.app) {}
                        "orders" -> OrdersScreen(h.app)
                        else -> TrackerScreen(h.app, s.removePrefix("tracker/").toInt())
                    }
                }
            }
        }
        rule.awaitBoot(h)
    }

    private fun show(name: String) {
        screen.value = name
        rule.awaitState(what = { "screen $name" }) { true }
    }

    private fun idle() = rule.awaitState { true }

    /** Taps like a thumb: scrolls the control into view first when it sits in a scrolling page. */
    private fun SemanticsNodeInteraction.tap() {
        runCatching { performScrollTo() }
        performClick()
        idle()
    }

    private fun jsonBodies(key: String): List<JsonObject> = h.backend.bodiesOf(key).map { SandosJson.parseToJsonElement(it).jsonObject }

    private fun current(): Order = h.orders.state.value.current!!

    private fun statusText(order: Order = current()) = tr(h.prefs.value.language, statusKey(order))

    private fun assertStatusShown() = rule.onNodeWithTag("tracker-status", useUnmergedTree = true).assertTextEquals(statusText())

    private fun frame(json: String) {
        h.orders.onFrame(parseFrame(json)!!)
        idle()
    }

    /** The live map's pill for the tracked order, worked out the way the hero map does it. */
    private fun pillKey(): String {
        val o = current()
        val branch = storeAnchorPoint(h.menu.state.value.catalog?.store)
        val line = routeLine(null, branch, customerDropPoint(o, h.account.state.value.addresses, branch))
        val phase = riderMapPhase(o)
        val rider = o.riderLocation?.let { MapPoint(it.lat, it.lng) }?.takeIf { phase.showRider }
        return etaPill(phase, rider?.let { splitRoute(line, it).remainingMetres }, o.etaMins).key
    }

    // ------------------------------------------------------------------------------------------------ 1. UPI

    @Test fun prepaidUpiOrderFromDishToDoor() {
        start(Settings(storeCode = "THORAIPAKKAM", mode = "DELIVERY"))
        val placed = BackendPayloads.order(id = 7, token = "#S-007", fulfillment = "DELIVERY", paymentMethod = "ONLINE_UPI", paymentStatus = "UNPAID")
        h.backend.reply("GET /addresses", BackendPayloads.SAVED_ADDRESS)
        h.backend.reply("GET /payments/config", BackendPayloads.PAYMENTS_CONFIG)
        h.backend.reply("POST /orders", BackendPayloads.wrap(placed), code = 201)
        h.backend.reply("POST /payments/razorpay/create-order", BackendPayloads.razorpayOrder(7))
        h.backend.reply("POST /payments/razorpay/verify", BackendPayloads.razorpayPaid(7))
        val paid = BackendPayloads.order(id = 7, token = "#S-007", fulfillment = "DELIVERY", paymentMethod = "ONLINE_UPI", paymentStatus = "PAID")
        h.backend.reply("GET /orders/7", BackendPayloads.wrap(paid))
        h.account.load()
        rule.awaitState(what = { "saved address" }) { h.account.state.value.addresses.isNotEmpty() }

        // Dish -> customise: a paid flavour and an add-on.
        dish = h.menu.state.value.catalog!!.items.first { it.id == 1 }
        show("dish")
        rule.onNodeWithText("Peri-Peri Spice", substring = true, useUnmergedTree = true).tap()
        rule.onNodeWithText("Melted Cheddar Slice", substring = true, useUnmergedTree = true).tap()
        rule.onNodeWithText("Add item", substring = true).tap()
        rule.awaitState(what = { "the dish in the cart" }) { h.cart.state.value.lines.size == 1 }
        val line = h.cart.state.value.lines.single()
        assertEquals(setOf(2, 27), line.optionIds.toSet())
        assertEquals(325.0 + 20.0 + 35.0, line.unitPrice, 0.001)

        // Cart +/- on Checkout (the sheet closes onto it).
        rule.awaitState(what = { "checkout" }) { screen.value == "checkout" }
        rule.onAllNodesWithContentDescription("Increase")[0].tap()
        rule.awaitState(what = { "qty 2" }) { h.cart.state.value.lines.single().quantity == 2 }
        rule.onAllNodesWithContentDescription("Decrease")[0].tap()
        rule.awaitState(what = { "qty 1" }) { h.cart.state.value.lines.single().quantity == 1 }
        assertEquals("customisation survives +/-", setOf(2, 27), h.cart.state.value.lines.single().optionIds.toSet())

        // UPI -> place -> the Razorpay sheet opens on the server's gateway order.
        rule.awaitState(what = { "payments config" }) { h.cart.state.value.paymentsConfig != null && h.cart.state.value.quote != null }
        rule.onNodeWithText("UPI / Razorpay").tap()
        assertEquals("ONLINE_UPI", h.cart.state.value.options.payment)
        rule.onNodeWithText("via UPI", substring = true).tap()
        rule.awaitState(what = { "the Razorpay sheet" }) { sheetsOpened.isNotEmpty() }
        assertEquals("order_Abc123", sheetsOpened.single().razorpayOrderId)
        val body = jsonBodies("POST /orders").single()
        assertEquals("ONLINE_UPI", body["paymentMethod"]!!.jsonPrimitive.content)
        assertEquals("DELIVERY", body["fulfillmentType"]!!.jsonPrimitive.content)
        assertEquals(3, body["addressId"]!!.jsonPrimitive.int)
        val item = body["items"]!!.jsonArray.single().jsonObject
        assertEquals(1, item["menuItemId"]!!.jsonPrimitive.int)
        assertEquals(listOf(2, 27), item["optionIds"]!!.jsonArray.map { it.jsonPrimitive.int }.sorted())
        assertEquals(7, jsonBodies("POST /payments/razorpay/create-order").single()["order_id"]!!.jsonPrimitive.int)
        assertEquals("the cart waits for the verified payment", 1, h.cart.state.value.lines.size)

        // Razorpay reports success -> server verification -> tracker.
        h.cart.onGatewayResult(GatewayResult.Success("pay_Xyz", "order_Abc123", "sig_abc"))
        rule.awaitState(what = { "the tracker route" }) { "tracker/7" in h.routes }
        val verify = jsonBodies("POST /payments/razorpay/verify").single()
        assertEquals(setOf("order_id", "razorpay_order_id", "razorpay_payment_id", "razorpay_signature"), verify.keys)
        assertTrue(h.cart.state.value.lines.isEmpty())
        assertTrue(h.cart.state.value.pay is PayStep.Paid)

        // Live tracker: pre-dispatch.
        show("tracker/7")
        rule.awaitState(what = { "order 7" }) { h.orders.state.value.current?.id == 7 }
        assertEquals("PAID", current().paymentStatus)
        assertStatusShown()
        assertEquals("map.kitchenPrepping", pillKey())
        frame(BackendPayloads.statusFrame(BackendPayloads.order(id = 7, token = "#S-007", status = "PREPARING", fulfillment = "DELIVERY", paymentMethod = "ONLINE_UPI", paymentStatus = "PAID")))
        assertEquals("PREPARING", current().status)
        assertStatusShown()

        // Rider moving -> arriving soon -> at the door, from RIDER_LOCATION frames.
        val branch = storeAnchorPoint(h.menu.state.value.catalog?.store)
        val road = routeLine(null, branch, customerDropPoint(current(), h.account.state.value.addresses, branch))
        val total = splitRoute(road, road.first()).remainingMetres
        val out = BackendPayloads.outForDelivery(id = 7)
        val stages = listOf(minOf(2_000.0, total * 0.6) to 9, 150.0 to 2, 20.0 to 0).map { (togo, eta) ->
            val p = pointAlong(road, (1 - togo / total).toFloat())!!
            frame(BackendPayloads.riderFrameWithOrder(out, p.lat, p.lng, eta))
            assertEquals("OUT_FOR_DELIVERY", current().status)
            assertEquals(eta, current().etaMins)
            assertEquals(RiderMapPhase.LIVE_GPS, riderMapPhase(current()))
            assertStatusShown()
            pillKey()
        }
        assertEquals(listOf("live.arrivingIn", "live.arrivingSoon", "live.atDoor"), stages)

        // Delivered.
        frame(BackendPayloads.statusFrame(BackendPayloads.order(id = 7, token = "#S-007", status = "COMPLETED", fulfillment = "DELIVERY", paymentMethod = "ONLINE_UPI", paymentStatus = "PAID")))
        assertEquals("COMPLETED", current().status)
        assertStatusShown()
        assertEquals(RiderMapPhase.DELIVERED, riderMapPhase(current()))
        assertEquals("no cancel once delivered", 0, rule.onAllNodesWithTag("tracker-cancel").fetchSemanticsNodes().size)
    }

    // ------------------------------------------------------------------------------------------------ 2. bulk

    @Test fun bulkCateringRequestSendsTheExactBackendPayload() {
        start()
        h.backend.reply("POST /bulk-catering/quote", BackendPayloads.cateringQuote())
        h.backend.reply("POST /bulk-catering", BackendPayloads.cateringCreated(id = 31, headcount = 25), code = 201)
        h.backend.reply("GET /bulk-catering", "[]")
        show("catering")
        rule.onNodeWithTag("catering-headcount").performTextInput("25")
        repeat(25) { rule.onNodeWithTag("catering-plus-1").tap() }
        rule.onNodeWithTag("catering-qty-1", useUnmergedTree = true).assertTextEquals("25")
        rule.onNodeWithText(tr("en", "catering.submit")).tap()
        rule.awaitState(what = { "the catering POST" }) { h.backend.bodiesOf("POST /bulk-catering").isNotEmpty() }

        val body = jsonBodies("POST /bulk-catering").single()
        val tomorrow = LocalDate.now(IST).plusDays(1).toString()
        // CateringRequestIn: snake_case, store_code alias, one line per dish, no unknown keys.
        assertEquals(setOf("store_code", "headcount", "items", "event_date", "event_slot", "company_name", "note"), body.keys)
        assertEquals("THORAIPAKKAM", body["store_code"]!!.jsonPrimitive.content)
        assertEquals(25, body["headcount"]!!.jsonPrimitive.int)
        assertEquals(
            JsonArray(listOf(SandosJson.parseToJsonElement("""{"menu_item_id":1,"quantity":25}"""))),
            body["items"],
        )
        assertEquals(tomorrow, body["event_date"]!!.jsonPrimitive.content)
        assertEquals("LUNCH", body["event_slot"]!!.jsonPrimitive.content)

        val receipt = tr("en", "catering.submitted", "id" to 31, "status" to tr("en", "catering.status.NEW"))
        rule.awaitState(what = { "the receipt" }) { rule.onAllNodesWithText(receipt).fetchSemanticsNodes().isNotEmpty() }

        // Staff confirm it: the BULK kitchen order (#P-, upcoming) lists as Bulk + Scheduled, never "Preparing".
        h.backend.reply("GET /orders", BackendPayloads.list(BackendPayloads.bulkUpcoming()))
        h.backend.reply("GET /orders/12", BackendPayloads.wrap(BackendPayloads.bulkUpcoming()))
        show("orders")
        h.orders.load()
        rule.awaitState(what = { "the bulk order" }) { h.orders.state.value.orders.any { it.id == 12 } }
        idle()
        rule.onNodeWithTag("order-type-12", useUnmergedTree = true).assertExists()
        assertTrue(rule.onAllNodesWithText(tr("en", "order.type.BULK"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodesWithText(tr("en", "tracker.status.UPCOMING"), substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodesWithText(tr("en", "tracker.status.PREPARING"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        show("tracker/12")
        rule.awaitState(what = { "order 12" }) { h.orders.state.value.current?.id == 12 }
        rule.onNodeWithTag("tracker-status", useUnmergedTree = true).assertTextEquals(tr("en", "tracker.status.UPCOMING"))
        rule.onNodeWithTag("tracker-token", useUnmergedTree = true).assertTextEquals("#P-0042")
        rule.onNodeWithTag("tracker-order-type", useUnmergedTree = true).assertExists()
    }

    // ------------------------------------------------------------------------------------------------ 3. scheduled

    @Test fun scheduledOrderSendsTheIstSlotAndTracksAsScheduled() {
        start()
        val slot = generateMealPlannerSlots(ZonedDateTime.now(IST)).first { it.isTomorrow && it.label.contains("12:30") }
        val prep = slot.instant.minusSeconds(45 * 60).toString()
        h.backend.reply("POST /orders", BackendPayloads.wrap(BackendPayloads.scheduledUpcoming(slot = slot.iso, prep = prep)), code = 201)
        h.backend.reply("GET /orders/11", BackendPayloads.wrap(BackendPayloads.scheduledUpcoming(slot = slot.iso, prep = prep)))
        h.app.addToCart(CartLine(menuItemId = 5, name = "Crispy Veg Parotta Sandwich", unitPrice = 249.0))

        // A slot that has gone by, or one past the backend's 7 days, is stopped before any request.
        show("checkout")
        rule.awaitState(what = { "quote" }) { h.cart.state.value.quote != null }
        for (bad in listOf(Instant.now().minusSeconds(60), Instant.now().plusSeconds(8 * 86_400L))) {
            h.cart.setOptions { it.copy(schedule = Schedule.At(bad)) }
            idle()
            assertEquals("checkout.slotPassed", h.cart.blocker())
            rule.onNodeWithText(tr("en", "checkout.slotPassed")).assertExists()
            rule.onNodeWithText("Place order", substring = true).assertIsNotEnabled()
        }
        assertTrue(h.backend.bodiesOf("POST /orders").isEmpty())

        h.cart.setOptions { it.copy(schedule = Schedule.At(slot.instant)) }
        idle()
        assertNull(h.cart.blocker())
        rule.onNodeWithText("Place order", substring = true).tap()
        rule.awaitState(what = { "the tracker route" }) { "tracker/11" in h.routes }

        val scheduledFor = jsonBodies("POST /orders").single()["scheduledFor"]!!.jsonPrimitive.content
        assertEquals(slot.iso, scheduledFor)
        assertTrue("IST wall time with +05:30: $scheduledFor", Regex("""\d{4}-\d{2}-\d{2}T12:30:00\+05:30""").matches(scheduledFor))
        val at = Instant.from(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME.parse(scheduledFor))
        assertTrue(at.isAfter(Instant.now()) && at.isBefore(Instant.now().plusSeconds(7 * 86_400L)))

        show("tracker/11")
        rule.awaitState(what = { "order 11" }) { h.orders.state.value.current?.id == 11 }
        rule.onNodeWithTag("tracker-status", useUnmergedTree = true).assertTextEquals(tr("en", "tracker.status.UPCOMING"))
        rule.onNodeWithTag("tracker-token", useUnmergedTree = true).assertTextEquals("#P-0001")
        rule.onNodeWithTag("tracker-slot", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("tracker-upcoming", useUnmergedTree = true).assertExists()
        assertEquals("no live ETA before the kitchen starts", 0, rule.onAllNodesWithTag("live-eta-pill").fetchSemanticsNodes().size)
    }

    // ------------------------------------------------------------------------------------------------ 4. cancel

    @Test fun cancelAsksFirstThenCancels() {
        start()
        h.backend.reply("GET /orders/5", BackendPayloads.wrap(BackendPayloads.order(id = 5)))
        h.backend.reply("POST /orders/5/cancel", BackendPayloads.wrap(BackendPayloads.order(id = 5, status = "CANCELLED")))
        show("tracker/5")
        rule.awaitState(what = { "order 5" }) { h.orders.state.value.current?.id == 5 }

        rule.onNodeWithTag("tracker-cancel").tap()
        rule.onNodeWithText(tr("en", "tracker.cancelConfirmTitle")).assertExists()
        rule.onNodeWithText(tr("en", "tracker.cancelKeep")).performClick()
        idle()
        assertTrue("keeping the order sends nothing", h.backend.bodiesOf("POST /orders/5/cancel").isEmpty())
        assertEquals(0, rule.onAllNodesWithText(tr("en", "tracker.cancelConfirmTitle")).fetchSemanticsNodes().size)

        rule.onNodeWithTag("tracker-cancel").tap()
        rule.onNodeWithTag("tracker-cancel-confirm").performClick()
        rule.awaitState(what = { "cancelled" }) { current().status == "CANCELLED" }
        assertEquals("{}", h.backend.bodiesOf("POST /orders/5/cancel").single())
        assertEquals(tr("en", "tracker.cancelled"), h.deps.notice.value)
        assertStatusShown()
        assertEquals(0, rule.onAllNodesWithTag("tracker-cancel").fetchSemanticsNodes().size)
    }

    @Test fun refusedCancelReloadsTheOrderAndDropsTheButton() {
        start()
        val detail = "This order can no longer be cancelled: the kitchen has already started it"
        // The order stays NEW (however often the tracker polls it) until the refused cancel, then reads PREPARING.
        h.backend.reply("GET /orders/5", BackendPayloads.wrap(BackendPayloads.order(id = 5)))
        val preparing = BackendPayloads.wrap(BackendPayloads.order(id = 5, status = "PREPARING"))
        h.backend.onRequest = { key -> if (key == "POST /orders/5/cancel") h.backend.reply("GET /orders/5", preparing) }
        h.backend.replyError("POST /orders/5/cancel", 409, detail)
        show("tracker/5")
        rule.awaitState(what = { "order 5" }) { h.orders.state.value.current?.id == 5 }
        rule.onNodeWithTag("tracker-cancel").tap()
        rule.onNodeWithTag("tracker-cancel-confirm").performClick()

        rule.awaitState(what = { "the reloaded order" }) { current().status == "PREPARING" }
        assertEquals(detail, h.deps.notice.value)
        assertStatusShown()
        assertEquals("no stale Cancel after a 409", 0, rule.onAllNodesWithTag("tracker-cancel").fetchSemanticsNodes().size)
    }

    // ------------------------------------------------------------------------------------------------ 5. language

    @Test fun switchingToTamilMidCartKeepsEveryLineAndCustomisation() {
        start()
        val custom = CartLine(menuItemId = 1, name = "Chicken Loaded Fries", isVeg = false, unitPrice = 380.0, quantity = 2,
            optionIds = listOf(2, 27), optionLabels = listOf("Peri-Peri Spice", "Melted Cheddar Slice"), itemTag = "Extra crispy")
        h.app.addToCart(custom)
        h.app.addToCart(CartLine(menuItemId = 5, name = "Crispy Veg Parotta Sandwich", unitPrice = 249.0))
        val before = h.cart.state.value.lines

        show("home")
        rule.onNodeWithTag("language-ta").tap()
        assertEquals("ta", h.prefs.value.language)
        assertEquals(before, h.cart.state.value.lines)

        show("checkout")
        rule.awaitState(what = { "quote" }) { h.cart.state.value.quote != null }
        assertTrue(rule.onAllNodesWithText("ஆர்டர் செய்", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals(before, h.cart.state.value.lines)

        show("home")
        rule.onNodeWithTag("language-en").tap()
        assertEquals("en", h.prefs.value.language)
        show("checkout")
        idle()
        assertTrue(rule.onAllNodesWithText("Place order", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals(before, h.cart.state.value.lines)
        val requoted = jsonBodies("POST /quote").last()["items"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf(2, 27), requoted.first { it["menuItemId"]!!.jsonPrimitive.int == 1 }["optionIds"]!!.jsonArray.map { it.jsonPrimitive.int })
    }

    // ------------------------------------------------------------------------------------------------ 6. error + retry

    @Test fun aFailedOrderKeepsTheCartAndTheRetryReusesTheSameKey() {
        start()
        h.backend.replySequence(
            "POST /orders",
            503 to """{"detail":"Kitchen system is busy, please try again"}""",
            201 to BackendPayloads.wrap(BackendPayloads.order(id = 5)),
        )
        h.backend.reply("GET /orders/5", BackendPayloads.wrap(BackendPayloads.order(id = 5)))
        h.app.addToCart(CartLine(menuItemId = 5, name = "Crispy Veg Parotta Sandwich", unitPrice = 249.0, quantity = 2))
        show("checkout")
        rule.awaitState(what = { "quote" }) { h.cart.state.value.quote != null }

        rule.onNodeWithText("Place order", substring = true).tap()
        rule.awaitState(what = { "the failure" }) { h.backend.bodiesOf("POST /orders").size == 1 && !h.cart.state.value.placing }
        assertNotNull(h.deps.notice.value)
        assertEquals(2, h.cart.state.value.lines.single().quantity)
        assertFalse("tracker/5" in h.routes)

        rule.onNodeWithText("Place order", substring = true).tap()
        rule.awaitState(what = { "the tracker" }) { "tracker/5" in h.routes }
        val keys = jsonBodies("POST /orders").map { it["clientOrderId"]!!.jsonPrimitive.content }
        assertEquals(2, keys.size)
        assertEquals("one order, however many taps", keys[0], keys[1])
        assertTrue(h.cart.state.value.lines.isEmpty())
    }
}
