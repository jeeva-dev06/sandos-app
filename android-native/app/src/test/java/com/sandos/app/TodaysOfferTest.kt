package com.sandos.app

import com.sandos.app.data.Catalog
import com.sandos.app.data.DailyOfferProgress
import com.sandos.app.data.MemoryPreferences
import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.Network
import com.sandos.app.data.Order
import com.sandos.app.data.OrderBody
import com.sandos.app.data.Quote
import com.sandos.app.data.QuoteBody
import com.sandos.app.data.SandosJson
import com.sandos.app.data.Settings
import com.sandos.app.data.TodaysOffer
import com.sandos.app.data.TokenPair
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.FreebieStage
import com.sandos.app.domain.amountToUnlock
import com.sandos.app.domain.cartFreebie
import com.sandos.app.domain.displayName
import com.sandos.app.domain.freebieView
import com.sandos.app.domain.headline
import com.sandos.app.domain.isFreebie
import com.sandos.app.domain.orderClaimId
import com.sandos.app.domain.quoteClaimId
import com.sandos.app.domain.reorder
import com.sandos.app.domain.thresholdRatio
import com.sandos.app.domain.todaysOfferFrom
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import com.sandos.app.state.checkoutFreebie
import com.sandos.app.state.freebie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** The `todays_offer` / `daily_offer_progress` / `applied_freebie` contract, byte-for-byte as sandos-backend emits it. */
private const val OFFER_JSON = """{
  "id": 7, "badge_text": "TODAY'S OFFER", "badge_text_ta": "இன்றைய சலுகை",
  "title": "Free Mint Lemonade on ₹399+", "title_ta": "₹399+ க்கு புதினா லெமனேட் இலவசம்",
  "subtitle": "Worth ₹99 · Auto-unlocks in cart", "subtitle_ta": "",
  "offer_type": "FREE_ITEM_THRESHOLD", "min_order_amount": 399.0, "reward_qty": 1,
  "ends_at": "2026-12-11T23:59:00+05:30",
  "reward_item": {"id": 41, "name": "Mint Lemonade", "name_ta": "புதினா லெமனேட்", "image_url": "/uploads/mint.jpg",
                  "original_price": 99.0, "is_veg": true}
}"""

private fun progressJson(subtotal: Double, claimed: Boolean, offerId: Int = 7): String {
    val remaining = (399.0 - subtotal).coerceAtLeast(0.0)
    val ratio = (subtotal / 399.0).coerceAtMost(1.0)
    return """{"offer_id": $offerId, "title": "Free Mint Lemonade on ₹399+", "title_ta": "", "min_order_amount": 399.0,
      "current_subtotal": $subtotal, "remaining_amount": $remaining, "progress_ratio": $ratio,
      "is_unlocked": ${subtotal >= 399.0}, "is_claimed": $claimed,
      "reward_item": {"id": 41, "name": "Mint Lemonade", "name_ta": null, "image_url": null, "original_price": 99.0, "is_veg": true}}"""
}

private const val FREEBIE_JSON = """{"offer_id": 7, "menu_item_id": 41, "name": "Mint Lemonade", "name_ta": "புதினா லெமனேட்",
  "image_url": "/uploads/mint.jpg", "quantity": 1, "unit_price": 0.0, "line_total": 0.0, "original_price": 99.0,
  "savings": 99.0, "tag": "TODAY'S OFFER · FREE", "is_veg": true}"""

private fun quoteJson(subtotal: Double, progress: String?, freebie: String? = null) = buildString {
    append("""{"subtotal": $subtotal, "grandTotal": $subtotal""")
    append(""", "daily_offer_progress": ${progress ?: "null"}""")
    append(""", "applied_freebie": ${freebie ?: "null"}, "freebie_items": [${freebie.orEmpty()}]}""")
}

private val offer: TodaysOffer = SandosJson.decodeFromString(TodaysOffer.serializer(), OFFER_JSON)

class TodaysOfferParsingTest {
    @Test fun catalogCarriesTheBackendOfferShape() {
        val catalog = SandosJson.decodeFromString(Catalog.serializer(), """{"store": {"id": 1, "code": "THORAIPAKKAM"}, "todays_offer": $OFFER_JSON}""")
        val o = catalog.todaysOffer!!
        assertEquals(7, o.id)
        assertEquals("FREE_ITEM_THRESHOLD", o.offerType)
        assertEquals(399.0, o.minOrderAmount, 0.0)
        assertEquals(1, o.rewardQty)
        assertEquals("2026-12-11T23:59:00+05:30", o.endsAt)
        assertEquals(41, o.rewardItem!!.id)
        assertEquals("/uploads/mint.jpg", o.rewardItem!!.imageUrl)
        assertEquals(99.0, o.rewardItem!!.originalPrice, 0.0)
        assertTrue(o.isFreebie)
    }

    @Test fun aSwitchedOffOfferIsNullOrAbsent() {
        assertNull(SandosJson.decodeFromString(Catalog.serializer(), """{"store": {"id": 1, "code": "X"}, "todays_offer": null}""").todaysOffer)
        assertNull(SandosJson.decodeFromString(Catalog.serializer(), """{"store": {"id": 1, "code": "X"}}""").todaysOffer)
    }

    @Test fun camelCaseSpellingsAreAcceptedToo() {
        val catalog = SandosJson.decodeFromString(
            Catalog.serializer(),
            """{"store": {"id": 1, "code": "X"}, "todaysOffer": {"id": 2, "offerType": "FREE_ITEM_THRESHOLD", "minOrderAmount": 250,
               "rewardItem": {"id": 5, "name": "Brownie", "originalPrice": 80}}}""",
        )
        assertEquals(250.0, catalog.todaysOffer!!.minOrderAmount, 0.0)
        assertEquals(80.0, catalog.todaysOffer!!.rewardItem!!.originalPrice, 0.0)
    }

    @Test fun announcementsAndUnsellableRewardsAreNotFreebies() {
        assertFalse(offer.copy(offerType = "ANNOUNCEMENT", rewardItem = null).isFreebie)
        assertFalse(offer.copy(rewardItem = null).isFreebie)
    }

    @Test fun todaysOfferEndpointIsReadInAnyWrapping() {
        fun parse(text: String) = todaysOfferFrom(Json.parseToJsonElement(text))
        assertEquals(7, parse("""{"todays_offer": $OFFER_JSON}""")?.id)
        assertEquals(7, parse("""{"todaysOffer": $OFFER_JSON}""")?.id)
        assertEquals(7, parse(OFFER_JSON)?.id)
        assertNull(parse("""{"todays_offer": null}"""))
        assertNull(parse("""{}"""))
        assertNull(parse("""[]"""))
    }

    @Test fun quoteCarriesProgressAndTheFreeLine() {
        val quote = SandosJson.decodeFromString(Quote.serializer(), quoteJson(420.0, progressJson(420.0, true), FREEBIE_JSON))
        val p = quote.dailyOfferProgress!!
        assertEquals(7, p.offerId)
        assertTrue(p.isUnlocked && p.isClaimed)
        assertEquals(0.0, p.remainingAmount, 0.0)
        assertEquals(41, quote.freebie!!.menuItemId)
        assertEquals(0.0, quote.freebie!!.lineTotal, 0.0)
        assertEquals(99.0, quote.freebie!!.originalPrice, 0.0)
        // A v4.1 quote (no freebie keys at all) still parses.
        val old = SandosJson.decodeFromString(Quote.serializer(), """{"subtotal": 100.0, "grandTotal": 105.0}""")
        assertNull(old.dailyOfferProgress)
        assertNull(old.freebie)
    }

    @Test fun freeOrderLinesAreFlagged() {
        val order = SandosJson.decodeFromString(
            Order.serializer(),
            """{"id": 9, "items": [{"name": "Fries", "quantity": 2, "unitPrice": 120, "totalPrice": 240},
               {"menuItemId": 41, "name": "Mint Lemonade", "quantity": 1, "unitPrice": 0, "totalPrice": 0, "isFreebie": true}]}""",
        )
        assertEquals(listOf(false, true), order.items.map { it.isFreebie })
    }

    @Test fun claimIdIsSentOnlyWhenSet() {
        val plain = SandosJson.encodeToString(QuoteBody.serializer(), QuoteBody("X", "SELF_PICKUP", emptyList()))
        assertFalse(plain.contains("claim_daily_offer_id"))
        val claimed = SandosJson.encodeToString(QuoteBody.serializer(), QuoteBody("X", "SELF_PICKUP", emptyList(), claimDailyOfferId = 7))
        assertEquals(7, Json.parseToJsonElement(claimed).jsonObject["claim_daily_offer_id"]!!.jsonPrimitive.int)
        val order = SandosJson.encodeToString(OrderBody.serializer(), OrderBody("X", "SELF_PICKUP", emptyList(), "c1", "COD", claimDailyOfferId = 7))
        assertTrue(order.contains("\"claim_daily_offer_id\":7"))
    }

    @Test fun bilingualCopyFallsBackToEnglish() {
        assertEquals("புதினா லெமனேட்", offer.rewardItem!!.displayName("ta"))
        assertEquals("Mint Lemonade", offer.rewardItem!!.displayName("en"))
        assertEquals("Free Mint Lemonade on ₹399+", offer.copy(titleTa = "").headline("ta"))
    }
}

class TodaysOfferThresholdTest {
    @Test fun progressAndRemaining() {
        assertEquals(74.0, amountToUnlock(325.0, 399.0), 0.0)
        assertEquals(0.0, amountToUnlock(450.0, 399.0), 0.0)
        assertEquals(0.5f, thresholdRatio(199.5, 399.0), 0.0001f)
        assertEquals(1f, thresholdRatio(800.0, 399.0), 0f)
        assertEquals(0f, thresholdRatio(0.0, 0.0), 0f)
        assertEquals(1f, thresholdRatio(10.0, 0.0), 0f)
    }

    @Test fun stagesFromTheCartPreview() {
        assertEquals(FreebieStage.IDLE, freebieView(offer, 0.0, wantsClaim = true)!!.stage)
        val locked = freebieView(offer, 325.0, wantsClaim = true)!!
        assertEquals(FreebieStage.LOCKED, locked.stage)
        assertEquals(74.0, locked.remaining, 0.0)
        assertFalse(locked.isUnlocked)
        // Auto-claimed the moment the threshold is reached ...
        assertEquals(FreebieStage.CLAIMED, freebieView(offer, 399.0, wantsClaim = true)!!.stage)
        // ... unless the customer gave it back.
        assertEquals(FreebieStage.UNLOCKED, freebieView(offer, 399.0, wantsClaim = false)!!.stage)
    }

    @Test fun nullOrNonFreebieOffersShowNothing() {
        assertNull(freebieView(null, 500.0, wantsClaim = true))
        assertNull(freebieView(offer.copy(offerType = "ANNOUNCEMENT", rewardItem = null), 500.0, wantsClaim = true))
        assertNull(cartFreebie(null, null, 500.0, wantsClaim = true))
    }

    @Test fun theServerSubtotalWins() {
        // Coupon-free preview says ₹420, but the server's food subtotal is ₹380: still locked.
        val server = SandosJson.decodeFromString(DailyOfferProgress.serializer(), progressJson(380.0, false))
        val view = freebieView(offer, 420.0, wantsClaim = true, server = server)!!
        assertEquals(FreebieStage.LOCKED, view.stage)
        assertEquals(19.0, view.remaining, 0.0)
    }

    @Test fun cartTrustsTheQuoteOnceItArrives() {
        val withProgress = SandosJson.decodeFromString(Quote.serializer(), quoteJson(450.0, progressJson(450.0, true), FREEBIE_JSON))
        assertEquals(FreebieStage.CLAIMED, cartFreebie(offer, withProgress, 450.0, wantsClaim = true)!!.stage)
        // The merchant switched the offer off after the catalog loaded: the quote has no progress, the card goes.
        val ended = SandosJson.decodeFromString(Quote.serializer(), quoteJson(450.0, null))
        assertNull(cartFreebie(offer, ended, 450.0, wantsClaim = true))
        // Before the first quote the catalog offer stands in.
        assertEquals(FreebieStage.CLAIMED, cartFreebie(offer, null, 450.0, wantsClaim = true)!!.stage)
    }

    @Test fun claimIdsForQuoteAndOrder() {
        assertEquals(7, quoteClaimId(offer, declinedOfferId = null))
        assertNull(quoteClaimId(offer, declinedOfferId = 7))
        assertEquals(7, quoteClaimId(offer, declinedOfferId = 3)) // declined an older offer only
        assertNull(quoteClaimId(null, null))

        val claimed = SandosJson.decodeFromString(Quote.serializer(), quoteJson(450.0, progressJson(450.0, true), FREEBIE_JSON))
        val notEarned = SandosJson.decodeFromString(Quote.serializer(), quoteJson(300.0, progressJson(300.0, false)))
        assertEquals(7, orderClaimId(claimed, null))
        assertNull(orderClaimId(claimed, 7))
        assertNull(orderClaimId(notEarned, null))
        assertNull(orderClaimId(null, null))
    }

    @Test fun reorderNeverCopiesTheFreebie() {
        val order = SandosJson.decodeFromString(
            Order.serializer(),
            """{"id": 9, "items": [{"menuItemId": 1, "name": "Fries", "quantity": 2, "unitPrice": 120, "totalPrice": 240},
               {"menuItemId": 41, "name": "Mint Lemonade", "quantity": 1, "unitPrice": 0, "totalPrice": 0, "isFreebie": true}]}""",
        )
        val result = reorder(order, listOf(dish(1, 120.0, "Fries"), dish(41, 99.0, "Mint Lemonade")))
        assertEquals(listOf(1), result.lines.map { it.menuItemId })
        assertEquals(0, result.skipped)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodaysOfferStateTest {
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
        deps = Deps(Network(tokens, { server.url("/").toString() }).api, tokens, prefs)
    }

    @After fun stop() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun reply(key: String, body: String) {
        replies[key] = MockResponse().setResponseCode(200).setBody(body)
    }

    private fun until(test: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!test()) delay(10) } }

    private fun lastQuoteBody(): JsonObject = Json.parseToJsonElement(bodies.last { it.first == "POST /quote" }.second).jsonObject

    private val fries = CartLine(menuItemId = 1, name = "Fries", unitPrice = 225.0, quantity = 2)

    @Test fun anEarnedFreebieIsClaimedAutomaticallyAndCanBeGivenBack() {
        reply("POST /quote", quoteJson(450.0, progressJson(450.0, true), FREEBIE_JSON))
        deps.todaysOffer.value = offer
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(fries)
        until { cart.state.value.let { it.quote != null && it.quotedSeq == it.quoteSeq && !it.quoting } }
        assertEquals(7, lastQuoteBody()["claim_daily_offer_id"]!!.jsonPrimitive.int)
        assertEquals(FreebieStage.CLAIMED, cart.state.value.checkoutFreebie(offer)!!.stage)
        assertEquals(7, cart.orderBody()!!.claimDailyOfferId)

        reply("POST /quote", quoteJson(450.0, progressJson(450.0, false)))
        val before = bodies.count { it.first == "POST /quote" }
        cart.setFreebieClaimed(7, claimed = false)
        // Only the NEW reply says is_claimed=false, so this cannot pass while the old quote is still in state.
        until { cart.state.value.let { it.quote?.dailyOfferProgress?.isClaimed == false && it.quotedSeq == it.quoteSeq && !it.quoting } }
        assertTrue(bodies.count { it.first == "POST /quote" } > before)
        assertFalse(lastQuoteBody().containsKey("claim_daily_offer_id"))
        assertEquals(FreebieStage.UNLOCKED, cart.state.value.checkoutFreebie(offer)!!.stage)
        assertEquals(FreebieStage.UNLOCKED, cart.state.value.freebie(offer)!!.stage)
        assertNull(cart.orderBody()!!.claimDailyOfferId)

        cart.setFreebieClaimed(7, claimed = true)
        assertNull(cart.state.value.options.declinedOfferId)
    }

    @Test fun anUnearnedClaimIsNeverSentWithTheOrder() {
        reply("POST /quote", quoteJson(225.0, progressJson(225.0, false)))
        deps.todaysOffer.value = offer
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(fries.copy(quantity = 1))
        until { cart.state.value.let { it.quote != null && it.quotedSeq == it.quoteSeq && !it.quoting } }
        // /quote may ask (the server only adds the dish once earned); /orders must not, or the order is refused.
        assertEquals(7, lastQuoteBody()["claim_daily_offer_id"]!!.jsonPrimitive.int)
        assertNull(cart.orderBody()!!.claimDailyOfferId)
        val view = cart.state.value.checkoutFreebie(offer)!!
        assertEquals(FreebieStage.LOCKED, view.stage)
        assertEquals(174.0, view.remaining, 0.0)
    }

    @Test fun noOfferMeansAPlainV41Body() {
        reply("POST /quote", quoteJson(450.0, null))
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(fries)
        until { cart.state.value.let { it.quote != null && it.quotedSeq == it.quoteSeq && !it.quoting } }
        assertFalse(lastQuoteBody().containsKey("claim_daily_offer_id"))
        assertNull(cart.state.value.checkoutFreebie(null))
        assertNull(cart.state.value.freebie(null))
    }

    @Test fun switchingTheOfferOffRepricesTheCart() {
        reply("POST /quote", quoteJson(450.0, progressJson(450.0, true), FREEBIE_JSON))
        deps.todaysOffer.value = offer
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        cart.add(fries)
        until { cart.state.value.quote?.freebie != null }

        reply("POST /quote", quoteJson(450.0, null))
        deps.todaysOffer.value = null
        until { cart.state.value.let { it.quote != null && it.quote.freebie == null && it.quotedSeq == it.quoteSeq && !it.quoting } }
        assertFalse(lastQuoteBody().containsKey("claim_daily_offer_id"))
        assertNull(cart.state.value.checkoutFreebie(null))
        assertNotNull(cart.state.value.quote)
    }
}
