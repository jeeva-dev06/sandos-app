package com.sandos.app

import com.sandos.app.data.MemoryPreferences
import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.Network
import com.sandos.app.data.Settings
import com.sandos.app.data.TokenPair
import com.sandos.app.data.features.CateringLine
import com.sandos.app.data.features.CateringQuoteBody
import com.sandos.app.data.features.CateringRequestBody
import com.sandos.app.data.features.CateringRequestResponse
import com.sandos.app.data.features.LunchSubscriptionBody
import com.sandos.app.data.features.MicroIssueResponse
import com.sandos.app.data.features.TableQrResponse
import com.sandos.app.data.features.VoucherPurchaseResponse
import com.sandos.app.state.Deps
import com.sandos.app.state.V45Result
import com.sandos.app.state.V45State
import com.sandos.app.state.V45ViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The v4.5 actions against a fake backend that answers with the exact JSON and status codes sandos-backend
 * emits. Every non-2xx must surface the server's own `detail` and leave state exactly as it was.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class V45ContractTest {
    private val server = MockWebServer()
    private val seen = CopyOnWriteArrayList<Triple<String, String, String?>>() // "METHOD /path", body, query
    private val replies = ConcurrentHashMap<String, MockResponse>()
    private val prefs = MemoryPreferences(Settings(storeCode = "THORAIPAKKAM", mode = "DINE_IN"))
    private val tokens = MemoryTokenStore(TokenPair("a", "r"))
    private val moneyMoved = AtomicInteger()
    private lateinit var deps: Deps
    private lateinit var vm: V45ViewModel

    @Before fun start() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val key = request.method + " " + request.requestUrl!!.encodedPath.removePrefix("/api/v1/app")
                seen += Triple(key, request.body.readUtf8(), request.requestUrl!!.query)
                return replies[key]?.clone() ?: MockResponse().setResponseCode(404).setBody("""{"detail":"missing $key"}""")
            }
        }
        server.start()
        deps = Deps(Network(tokens, { server.url("/").toString() }).api, tokens, prefs)
        vm = V45ViewModel(deps) { moneyMoved.incrementAndGet() }
    }

    @After fun stop() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    // ---------------------------------------------------------------- harness
    private fun reply(key: String, body: String, code: Int = 200) {
        replies[key] = MockResponse().setResponseCode(code).setBody(body)
    }

    private fun detail(text: String) = """{"detail":"$text"}"""

    private val state: V45State get() = vm.state.value

    private fun until(test: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!test()) delay(10) } }

    /** Runs an action and waits for its callback; a callback that never fires fails the test. */
    private fun <T> call(start: ((T) -> Unit) -> Unit): T {
        val done = CompletableFuture<T>()
        start { done.complete(it) }
        return done.get(5, TimeUnit.SECONDS)
    }

    private fun requests(key: String) = seen.filter { it.first == key }

    private fun bodyOf(key: String) = requests(key).single().second

    private fun assertJson(expected: String, actual: String) =
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(actual))

    /** The server's detail must reach the caller, the notice bar and the inline error, and the call must be a failure. */
    private fun assertFailed(result: V45Result, detail: String, status: Int, key: String? = null) {
        assertFalse(result.ok)
        assertEquals(detail, result.message)
        assertEquals(status, result.status)
        assertEquals(detail, deps.notice.value)
        if (key != null) assertEquals(detail, state.errors[key])
    }

    private fun assertNoRequestAt(vararg keys: String) = keys.forEach { assertTrue("unexpected $it", requests(it).isEmpty()) }

    /**
     * Loads have no callback. After a 404 load, a following load that answers 200 gives the earlier reply time to be
     * processed before "no notice, no error" is asserted.
     */
    // ---------------------------------------------------------------- rider tip
    private val tipOk = """{"tipped":true,"order_id":5,"amount":20.0,"rider_name":"Murugan","wallet_balance":480.0}"""

    @Test fun tipSuccessUpdatesWalletPrefsAndMovesMoney() {
        reply("POST /orders/5/tip", tipOk)
        val result = call<V45Result> { vm.tipRider(5, 20, 500.0, it) }
        assertTrue(result.message, result.ok)
        assertEquals("""{"amount":20.0,"payment_mode":"WALLET"}""", bodyOf("POST /orders/5/tip"))
        assertEquals("Murugan", state.tips[5]!!.riderName)
        assertEquals(480.0, state.walletBalance!!, 0.0)
        assertEquals(20.0, deps.featurePrefs.value.tippedOrders[5]!!, 0.0)
        assertEquals(1, moneyMoved.get())
        assertFalse(state.busy.contains("tip:5"))
    }

    @Test fun tipWalletShort409IsHonestAndRecordsNothing() {
        val text = "Your Sandos Wallet balance is short by 15.00"
        reply("POST /orders/5/tip", detail(text), 409)
        val result = call<V45Result> { vm.tipRider(5, 20, 500.0, it) }
        assertFailed(result, text, 409, "tip:5")
        assertTrue(state.tips.isEmpty())
        assertNull(state.walletBalance)
        assertTrue(deps.featurePrefs.value.tippedOrders.isEmpty())
        assertEquals(0, moneyMoved.get())
    }

    @Test fun tip422IsHonestAndRecordsNothing() {
        reply("POST /orders/5/tip", detail("tips are whole rupees"), 422)
        val result = call<V45Result> { vm.tipRider(5, 20, null, it) }
        assertFailed(result, "tips are whole rupees", 422, "tip:5")
        assertTrue(state.tips.isEmpty())
        assertTrue(deps.featurePrefs.value.tippedOrders.isEmpty())
        assertEquals(0, moneyMoved.get())
    }

    @Test fun tipAlreadyTipped409ShowsTheServerReason() {
        val text = "You have already tipped for this order"
        reply("POST /orders/5/tip", detail(text), 409)
        assertFailed(call { vm.tipRider(5, 50, 500.0, it) }, text, 409, "tip:5")
        assertTrue(deps.featurePrefs.value.tippedOrders.isEmpty())
    }

    @Test fun tipLocalGuardsSendNothing() {
        val poor = call<V45Result> { vm.tipRider(5, 20, 19.0, it) }
        assertFalse(poor.ok)
        assertTrue(poor.message.isNotBlank())
        assertEquals(poor.message, state.errors["tip:5"])
        assertEquals(poor.message, deps.notice.value)
        val low = call<V45Result> { vm.tipRider(5, 5, 500.0, it) }
        val high = call<V45Result> { vm.tipRider(5, 600, 5000.0, it) }
        assertFalse(low.ok)
        assertFalse(high.ok)
        assertNotEquals(poor.message, low.message) // range copy differs from the insufficient-wallet copy
        assertEquals(high.message, low.message)
        assertEquals(0, server.requestCount)
        assertTrue(state.tips.isEmpty())
        assertTrue(deps.featurePrefs.value.tippedOrders.isEmpty())
    }

    @Test fun tipBoundariesAreInclusiveAndAnUnknownBalanceStillAsksTheServer() {
        reply("POST /orders/5/tip", tipOk)
        assertTrue(call<V45Result> { vm.tipRider(5, 10, 10.0, it) }.ok) // balance exactly equals the tip
        assertTrue(call<V45Result> { vm.tipRider(5, 500, null, it) }.ok)
        assertEquals(
            listOf("""{"amount":10.0,"payment_mode":"WALLET"}""", """{"amount":500.0,"payment_mode":"WALLET"}"""),
            requests("POST /orders/5/tip").map { it.second },
        )
    }

    // ---------------------------------------------------------------- scratch card and stamps
    @Test fun scratchSuccessStoresTheServersCode() {
        reply("POST /orders/9/scratch", """{"title":"Free brownie","title_ta":"இலவச பிரவுனி","code":"SCR-9X","expires_days":7}""")
        assertTrue(call<V45Result> { vm.scratch(9, it) }.ok)
        assertEquals("SCR-9X", state.scratch[9]!!.code)
        assertEquals(7, state.scratch[9]!!.expiresDays)
        assertEquals(1, moneyMoved.get())
    }

    @Test fun scratch409GivesNoCard() {
        val text = "The scratch card of this order has expired"
        reply("POST /orders/9/scratch", detail(text), 409)
        assertFailed(call { vm.scratch(9, it) }, text, 409, "scratch:9")
        assertTrue(state.scratch.isEmpty())
        assertEquals(0, moneyMoved.get())
    }

    @Test fun stampClaimNeedsRealStamps() {
        val text = "You have 3 of 6 stamps. Keep ordering to fill your card."
        reply("POST /stamps/claim", detail(text), 409)
        assertFailed(call { vm.claimStamps(it) }, text, 409, "stamps")
        assertNoRequestAt("GET /rewards-hub")
        assertNull(state.hub)
    }

    @Test fun stampClaimSuccessReloadsTheHub() {
        reply("POST /stamps/claim", """{"claimed":true,"voucher_code":"STAMP-AB12"}""")
        reply("GET /rewards-hub", hubJson)
        reply("GET /vouchers", "[]")
        assertTrue(call<V45Result> { vm.claimStamps(it) }.ok)
        until { state.hub != null }
        assertEquals(6, state.hub!!.stamps.target)
    }

    // ---------------------------------------------------------------- box QR and table QR
    @Test fun boxQrSuccessSendsTheTrimmedUpperCasedCode() {
        reply("POST /box-qr/claim", """{"credited":true,"bonus_amount":75.0,"code":"SANDOS-DIRECT-75","message":"Direct bonus unlocked"}""")
        reply("GET /rewards-hub", hubJson)
        reply("GET /vouchers", "[]")
        val result = call<V45Result> { vm.claimBoxCode("  sandos-direct-75 ", it) }
        assertTrue(result.message, result.ok)
        assertEquals("""{"code":"SANDOS-DIRECT-75"}""", bodyOf("POST /box-qr/claim"))
        assertTrue(result.message, result.message.contains("SANDOS-DIRECT-75") && result.message.contains("75"))
        until { state.hub != null }
    }

    @Test fun boxQrUnknownCode404IsSurfacedAndNothingIsClaimed() {
        val text = "We do not recognise that code"
        reply("POST /box-qr/claim", detail(text), 404)
        assertFailed(call { vm.claimBoxCode("SANDOS-DIRECT-100", it) }, text, 404, "boxqr")
        assertNull(state.hub)
        assertNoRequestAt("GET /rewards-hub")
        assertEquals(0, moneyMoved.get())
    }

    @Test fun boxQrAlreadyUsed409IsSurfacedAndNothingIsClaimed() {
        val text = "You have already used this code"
        reply("POST /box-qr/claim", detail(text), 409)
        assertFailed(call { vm.claimBoxCode("SANDOS-DIRECT-75", it) }, text, 409, "boxqr")
        assertNull(state.hub)
        assertNoRequestAt("GET /rewards-hub")
    }

    @Test fun boxQrThrottle429IsSurfaced() {
        val text = "Too many codes tried; try again later"
        reply("POST /box-qr/claim", detail(text), 429)
        assertFailed(call { vm.claimBoxCode("SANDOS-DIRECT-75", it) }, text, 429, "boxqr")
    }

    @Test fun tableStickerResolvesThroughTheServer() {
        reply("GET /table-qr/resolve", """{"store_code":"THORAIPAKKAM","store_name":"Sandos Thoraipakkam","table_number":"T7"}""")
        val (table, result) = call<Pair<TableQrResponse?, V45Result>> { cb -> vm.resolveTable("t7") { t, r -> cb(t to r) } }
        assertTrue(result.message, result.ok)
        assertEquals("T7", table!!.tableNumber)
        assertEquals("THORAIPAKKAM", table.storeCode)
        assertTrue(requests("GET /table-qr/resolve").single().third!!.contains("code="))
    }

    @Test fun unknownTableSticker404HasNoTable() {
        val text = "We do not recognise that table code"
        reply("GET /table-qr/resolve", detail(text), 404)
        val (table, result) = call<Pair<TableQrResponse?, V45Result>> { cb -> vm.resolveTable("ZZZZ") { t, r -> cb(t to r) } }
        assertNull(table)
        assertFailed(result, text, 404, "table")
    }

    // ---------------------------------------------------------------- micro-issue
    private fun microIssue(item: String = "Whole order") =
        call<Pair<MicroIssueResponse?, V45Result>> { cb -> vm.reportMicroIssue(5, "MISSING", item, "no dip") { r, v -> cb(r to v) } }

    @Test fun microIssueCreditedMovesMoney() {
        reply("POST /orders/5/micro-issue", """{"credited":true,"amount":40.0,"ticket_id":12,"wallet_balance":540.0,"message":"Credited to your wallet"}""")
        val (resp, result) = microIssue()
        assertTrue(result.message, result.ok)
        assertTrue(resp!!.credited)
        assertEquals(12, resp.ticketId)
        assertEquals(540.0, state.walletBalance!!, 0.0)
        assertEquals(1, moneyMoved.get())
        assertJson("""{"issue_type":"MISSING","affected_item_name":"Whole order","description":"no dip"}""", bodyOf("POST /orders/5/micro-issue"))
    }

    @Test fun microIssueOverTheCapIsSuccessfulButNotCredited() {
        reply("POST /orders/5/micro-issue", """{"credited":false,"amount":0.0,"ticket_id":13,"wallet_balance":500.0,"message":"The branch will review"}""")
        val (resp, result) = microIssue("Fries")
        assertTrue(result.ok)
        assertFalse(resp!!.credited)
        assertEquals(13, resp.ticketId)
        assertEquals(0, moneyMoved.get())
    }

    @Test fun microIssue409AndItem422AreSurfacedWithoutCredit() {
        val late = "Issues can be reported within 24 hours of completion"
        reply("POST /orders/5/micro-issue", detail(late), 409)
        val (r1, v1) = microIssue()
        assertNull(r1)
        assertFailed(v1, late, 409, "micro:5")

        val bad = "affected_item_name must be a dish from this order (or 'Whole order')"
        reply("POST /orders/5/micro-issue", detail(bad), 422)
        val (r2, v2) = microIssue("Pizza")
        assertNull(r2)
        assertFailed(v2, bad, 422, "micro:5")
        assertNull(state.walletBalance)
        assertEquals(0, moneyMoved.get())
    }

    // ---------------------------------------------------------------- group split settlement
    private fun settlementJson(collected: Double, pending: Double, ravi: Boolean) =
        """{"order_id":5,"grand_total":300.0,"collected":$collected,"pending":$pending,"participants":[
        {"participant_name":"Host","is_host":true,"total":150.0,"paid":true,"marked_paid_at":"2026-12-12T10:00:00Z"},
        {"participant_name":"Ravi","is_host":false,"total":150.0,"paid":$ravi,"marked_paid_at":${if (ravi) "\"2026-12-12T10:05:00+05:30\"" else "null"}}]}"""

    @Test fun settlementLoadsThenPatchesWithTheExactBody() {
        reply("GET /orders/5/split/settlement", settlementJson(150.0, 150.0, false))
        vm.loadSettlement(5)
        until { state.settlements[5] != null }
        assertEquals(150.0, state.settlements[5]!!.pending, 0.0)
        reply("PATCH /orders/5/split/settlement", settlementJson(300.0, 0.0, true))
        assertTrue(call<V45Result> { vm.markSettlement(5, "Ravi", true, it) }.ok)
        assertEquals("""{"participant_name":"Ravi","paid":true}""", bodyOf("PATCH /orders/5/split/settlement"))
        assertEquals(0.0, state.settlements[5]!!.pending, 0.0)
        assertTrue(state.settlements[5]!!.participants.single { it.participantName == "Ravi" }.paid)
    }

    @Test fun settlement404And409KeepTheLastServerAnswer() {
        reply("GET /orders/5/split/settlement", settlementJson(150.0, 150.0, false))
        vm.loadSettlement(5)
        until { state.settlements[5] != null }
        val before = state.settlements[5]

        reply("PATCH /orders/5/split/settlement", detail("Participant not found"), 404)
        assertFailed(call { vm.markSettlement(5, "Nobody", true, it) }, "Participant not found", 404, "settle:5")
        assertEquals(before, state.settlements[5])

        val host = "The host paid the bill, so their share is always settled"
        reply("PATCH /orders/5/split/settlement", detail(host), 409)
        assertFailed(call { vm.markSettlement(5, "Host", false, it) }, host, 409, "settle:5")
        assertEquals(before, state.settlements[5])
    }

    @Test fun settlementGet404IsEmptyNotAnError() {
        reply("GET /orders/77/split/settlement", settlementJson(150.0, 150.0, false))
        runBlocking { vm.loadSettlement(77).join() }
        assertNotNull(state.settlements[77])
        replies.remove("GET /orders/77/split/settlement")
        runBlocking { vm.loadSettlement(77).join() }
        assertEquals(2, requests("GET /orders/77/split/settlement").size)
        assertTrue(state.errors.isEmpty())
        assertNull(state.settlements[77])
        assertNull(deps.notice.value)
    }

    // ---------------------------------------------------------------- bulk catering
    private val lineOut = """{"menu_item_id":3,"name":"Veg Sando","quantity":12,"unit_price":120.0,"line_total":1440.0}"""
    private val quoteJson = """{"headcount":12,"discount_percent":10,"items":[$lineOut],"subtotal":1440.0,"discount_amount":144.0,"gst_amount":64.8,"estimated_total":1360.8}"""
    private val quoteBody = CateringQuoteBody("THORAIPAKKAM", 12, listOf(CateringLine(3, 12)))
    private val requestBody = CateringRequestBody("THORAIPAKKAM", 12, listOf(CateringLine(3, 12)), "2026-12-20", "LUNCH", "Acme", "33ABCDE1234F1Z5", "No onion")

    @Test fun cateringQuoteSendsTheBackendFieldNames() {
        reply("POST /bulk-catering/quote", quoteJson)
        assertTrue(call<V45Result> { vm.quoteCatering(quoteBody, it) }.ok)
        assertJson("""{"store_code":"THORAIPAKKAM","headcount":12,"items":[{"menu_item_id":3,"quantity":12}]}""", bodyOf("POST /bulk-catering/quote"))
        val quote = state.cateringQuote!!
        assertEquals(10, quote.discountPercent)
        assertEquals(1360.8, quote.estimatedTotal, 0.001)
        assertEquals("Veg Sando", quote.items.single().name)
    }

    @Test fun cateringQuote422IsPropagatedAndKeepsTheOldQuote() {
        reply("POST /bulk-catering/quote", quoteJson)
        assertTrue(call<V45Result> { vm.quoteCatering(quoteBody, it) }.ok)
        val before = state.cateringQuote
        val text = "That dish is not on this branch's menu"
        reply("POST /bulk-catering/quote", detail(text), 422)
        assertFailed(call { vm.quoteCatering(quoteBody.copy(items = listOf(CateringLine(999, 12))), it) }, text, 422, "cateringQuote")
        assertEquals(before, state.cateringQuote)
    }

    @Test fun cateringUnderTenSendsNothing() {
        val result = call<V45Result> { vm.quoteCatering(quoteBody.copy(headcount = 9), it) }
        assertFalse(result.ok)
        assertTrue(result.message.isNotBlank())
        assertEquals(0, server.requestCount)
        assertNull(state.cateringQuote)
    }

    @Test fun cateringRequestSendsTheFullBodyAndReloadsMyRequests() {
        val created = """{"id":31,"status":"NEW","headcount":12,"discount_percent":10,"items":[$lineOut],"subtotal":1440.0,"discount_amount":144.0,
            "gst_amount":64.8,"estimated_total":1360.8,"event_date":"2026-12-20","event_slot":"LUNCH","company_name":"Acme","gstin":"33ABCDE1234F1Z5",
            "note":"No onion","staff_note":"","created_at":"2026-12-13T09:00:00Z"}"""
        reply("POST /bulk-catering", created, 201)
        reply("GET /bulk-catering", "[$created]")
        val (resp, result) = call<Pair<CateringRequestResponse?, V45Result>> { cb -> vm.requestCatering(requestBody) { r, v -> cb(r to v) } }
        assertTrue(result.message, result.ok)
        assertEquals(31, resp!!.id)
        assertEquals("NEW", resp.status)
        assertJson(
            """{"store_code":"THORAIPAKKAM","headcount":12,"items":[{"menu_item_id":3,"quantity":12}],"event_date":"2026-12-20",
               "event_slot":"LUNCH","company_name":"Acme","gstin":"33ABCDE1234F1Z5","note":"No onion"}""",
            bodyOf("POST /bulk-catering"),
        )
        until { state.catering.isNotEmpty() }
        assertEquals(31, state.catering.single().id)
    }

    @Test fun cateringRequest422And409AreSurfacedAndListStaysEmpty() {
        val date = "Choose an event date from tomorrow up to 90 days ahead"
        reply("POST /bulk-catering", detail(date), 422)
        val (r1, v1) = call<Pair<CateringRequestResponse?, V45Result>> { cb -> vm.requestCatering(requestBody) { r, v -> cb(r to v) } }
        assertNull(r1)
        assertFailed(v1, date, 422, "cateringSend")

        val cap = "You already have 3 requests waiting; we will get back to you soon"
        reply("POST /bulk-catering", detail(cap), 409)
        val (r2, v2) = call<Pair<CateringRequestResponse?, V45Result>> { cb -> vm.requestCatering(requestBody) { r, v -> cb(r to v) } }
        assertNull(r2)
        assertFailed(v2, cap, 409, "cateringSend")
        assertTrue(state.catering.isEmpty())
        assertNoRequestAt("GET /bulk-catering")
    }

    // ---------------------------------------------------------------- birthday
    private val hubJson = """{"stamps":{"stamps":2,"target":6,"redeemed_count":1},"coupons":[
        {"code":"BDAY-AB12","source":"BIRTHDAY","title":"Birthday treat","title_ta":"பிறந்தநாள் ட்ரீட்","amount":100.0,"min_order_amount":199.0,
         "expires_at":"2026-12-30T18:29:59Z","status":"ACTIVE"}],"eco_orders_count":3,"eco_orders_to_next":2,"eco_bonus_points":50,"birthday_claimable":true}"""

    @Test fun birthdayClaimShowsTheServerCoupon() {
        reply(
            "POST /birthday/claim",
            """{"code":"BDAY-AB12","source":"BIRTHDAY","title":"Birthday treat","title_ta":"பிறந்தநாள் ட்ரீட்","amount":100.0,
            "min_order_amount":199.0,"expires_at":"2026-12-30T18:29:59Z","status":"ACTIVE"}""",
        )
        reply("GET /rewards-hub", hubJson)
        reply("GET /vouchers", "[]")
        val result = call<V45Result> { vm.claimBirthday(it) }
        assertTrue(result.message, result.ok)
        assertTrue(result.message, result.message.contains("BDAY-AB12"))
        until { state.hub != null }
        assertTrue(state.hub!!.birthdayClaimable)
    }

    @Test fun birthday409IsSurfacedAndNothingIsClaimed() {
        val text = "Your birthday treat opens 7 days before your birthday"
        reply("POST /birthday/claim", detail(text), 409)
        assertFailed(call { vm.claimBirthday(it) }, text, 409, "birthday")
        assertNull(state.hub)
        assertNoRequestAt("GET /rewards-hub")
    }

    // ---------------------------------------------------------------- dine-in tab
    private fun tabJson(rounds: Int, due: Double = 210.0, status: String = "OPEN") =
        """{"id":4,"store_code":"THORAIPAKKAM","table_number":"T7","status":"$status","rounds":[${
            (1..rounds).joinToString(",") { """{"round_no":$it,"order_id":${80 + it},"token_number":"A$it","grand_total":105.0,"payment_status":"PENDING"}""" }
        }],"taxable_amount":200.0,"cgst":5.0,"sgst":5.0,"grand_total":210.0,"amount_due":$due,"settled_at":null}"""

    @Test fun openingATabPostsTheTableAndKeepsTheServerTab() {
        reply("POST /dine-in-tabs", tabJson(0, 0.0), 201)
        assertTrue(call<V45Result> { vm.openTab("THORAIPAKKAM", "T7", it) }.ok)
        assertJson("""{"store_code":"THORAIPAKKAM","table_number":"T7"}""", bodyOf("POST /dine-in-tabs"))
        assertEquals("T7", state.tab!!.tableNumber)
        assertEquals("OPEN", state.tab!!.status)
    }

    @Test fun openingATab409LeavesNoTab() {
        val text = "Your tab at table T3 is still open. Settle it first."
        reply("POST /dine-in-tabs", detail(text), 409)
        assertFailed(call { vm.openTab("THORAIPAKKAM", "T7", it) }, text, 409, "tabOpen")
        assertNull(state.tab)
    }

    @Test fun noCurrentTab404IsEmptyWithoutANotice() {
        reply("GET /dine-in-tabs/current", tabJson(1))
        runBlocking { vm.loadTab().join() }
        assertNotNull(state.tab)
        replies.remove("GET /dine-in-tabs/current")
        runBlocking { vm.loadTab().join() }
        assertEquals(2, requests("GET /dine-in-tabs/current").size)
        assertNull(state.tab)
        assertNull(deps.notice.value)
        assertTrue(state.errors.isEmpty())
    }

    @Test fun roundsAreAddedAndFailuresKeepTheCurrentTab() {
        reply("GET /dine-in-tabs/current", tabJson(1))
        vm.loadTab()
        until { state.tab != null }
        reply("POST /dine-in-tabs/rounds", tabJson(2, 420.0))
        assertTrue(call<V45Result> { vm.addTabRound(82, it) }.ok)
        assertEquals("""{"order_id":82}""", bodyOf("POST /dine-in-tabs/rounds"))
        assertEquals(2, state.tab!!.rounds.size)
        val before = state.tab

        val text = "Only a dine-in order can join a table's tab"
        reply("POST /dine-in-tabs/rounds", detail(text), 409)
        assertFailed(call { vm.addTabRound(99, it) }, text, 409, "tabRound")
        assertEquals(before, state.tab)
    }

    @Test fun settleTabClosesOnlyOnSuccessAndKeepsTheTabOtherwise() {
        reply("GET /dine-in-tabs/current", tabJson(1))
        vm.loadTab()
        until { state.tab != null }
        val before = state.tab

        val text = "Only a dine-in order has a table bill"
        reply("POST /orders/81/settle-tab", detail(text), 409)
        assertFailed(call { vm.settleTab(81, it) }, text, 409, "tabSettle")
        assertEquals(before, state.tab)

        reply("POST /orders/81/settle-tab", """{"settled":true,"order_id":81,"message":"Bill requested"}""")
        replies.remove("GET /dine-in-tabs/current") // a settled tab is no longer "current": the reload answers 404
        assertTrue(call<V45Result> { vm.settleTab(81, it) }.ok)
        until { state.tab == null }
    }

    // ---------------------------------------------------------------- lunch plan
    private fun lunchJson(skip: String? = null, swapDate: String? = null, swapId: Int? = null) =
        """{"status":"ACTIVE","slot_label":"12:30 PM","dish_id":41,"dish_name":"Mint Lemonade","address_label":"Work","cutoff_hour_ist":10,
        "next_lunch_on":"2026-12-14","skip_date":${skip?.let { "\"$it\"" }},"swap_date":${swapDate?.let { "\"$it\"" }},
        "swap_menu_item_id":$swapId,"swap_dish_name":${if (swapId != null) "\"Veg Sando\"" else "null"}}"""

    @Test fun noLunchPlan404IsEmptyWithoutANotice() {
        reply("GET /lunch-subscriptions", lunchJson())
        runBlocking { vm.loadLunch().join() }
        assertNotNull(state.lunch)
        replies.remove("GET /lunch-subscriptions")
        runBlocking { vm.loadLunch().join() }
        assertEquals(2, requests("GET /lunch-subscriptions").size)
        assertNull(state.lunch)
        assertNull(deps.notice.value)
        assertTrue(state.errors.isEmpty())
    }

    @Test fun lunchPlanLoadsFromTheServer() {
        reply("GET /lunch-subscriptions", lunchJson())
        vm.loadLunch()
        until { state.lunch != null }
        assertEquals("ACTIVE", state.lunch!!.status)
        assertEquals(10, state.lunch!!.cutoffHourIst)
        assertEquals("2026-12-14", state.lunch!!.nextLunchOn)
    }

    @Test fun lunchSaveSendsTheBranchAndSlot() {
        reply("POST /lunch-subscriptions", """{"synced":true,"status":"ACTIVE"}""")
        reply("GET /lunch-subscriptions", lunchJson())
        val body = LunchSubscriptionBody(true, "12:30 PM", 41, "Mint Lemonade", "Work", null, "THORAIPAKKAM")
        assertTrue(call<V45Result> { vm.saveLunch(body, it) }.ok)
        assertJson(
            """{"enabled":true,"slot_label":"12:30 PM","dish_id":41,"dish_name":"Mint Lemonade","address_label":"Work","store_code":"THORAIPAKKAM"}""",
            bodyOf("POST /lunch-subscriptions"),
        )
        until { state.lunch != null }
    }

    @Test fun lunchSkipAndSwapSendTheDayAndShowTheServerPlan() {
        reply("GET /lunch-subscriptions", lunchJson())
        vm.loadLunch()
        until { state.lunch != null }
        reply("POST /lunch-subscriptions/skip", lunchJson(skip = "2026-12-14"))
        assertTrue(call<V45Result> { vm.skipLunch(LocalDate.of(2026, 12, 14), it) }.ok)
        assertEquals("""{"day":"2026-12-14"}""", bodyOf("POST /lunch-subscriptions/skip"))
        assertEquals("2026-12-14", state.lunch!!.skipDate)

        reply("POST /lunch-subscriptions/swap", lunchJson(swapDate = "2026-12-15", swapId = 3))
        assertTrue(call<V45Result> { vm.swapLunch(LocalDate.of(2026, 12, 15), 3, it) }.ok)
        assertJson("""{"day":"2026-12-15","menu_item_id":3}""", bodyOf("POST /lunch-subscriptions/swap"))
        assertEquals("Veg Sando", state.lunch!!.swapDishName)
    }

    @Test fun lunchCutoff409IsPropagatedAndThePlanIsUntouched() {
        reply("GET /lunch-subscriptions", lunchJson())
        vm.loadLunch()
        until { state.lunch != null }
        val before = state.lunch
        val text = "Today's lunch is already being prepared"
        reply("POST /lunch-subscriptions/skip", detail(text), 409)
        assertFailed(call { vm.skipLunch(LocalDate.of(2026, 12, 14), it) }, text, 409, "lunchSkip")
        reply("POST /lunch-subscriptions/swap", detail(text), 409)
        assertFailed(call { vm.swapLunch(LocalDate.of(2026, 12, 14), 3, it) }, text, 409, "lunchSwap")
        assertEquals(before, state.lunch)
    }

    @Test fun lunchStopClearsThePlanOnlyAfter204() {
        reply("GET /lunch-subscriptions", lunchJson())
        vm.loadLunch()
        until { state.lunch != null }
        reply("DELETE /lunch-subscriptions", detail("Lunch is being prepared"), 409)
        assertFailed(call { vm.stopLunch(it) }, "Lunch is being prepared", 409, "lunchStop")
        assertEquals("ACTIVE", state.lunch!!.status)

        replies["DELETE /lunch-subscriptions"] = MockResponse().setResponseCode(204)
        replies.remove("GET /lunch-subscriptions") // after a stop the reload answers 404
        assertTrue(call<V45Result> { vm.stopLunch(it) }.ok)
        until { state.lunch == null }
    }

    // ---------------------------------------------------------------- taste lab
    private val pollJson = """{"id":2,"question":"Next flavour?","question_ta":"அடுத்த சுவை?","total_votes":4,"my_vote":null,"options":[
        {"id":"a","name":"Peri peri","name_ta":"பெரி பெரி","votes":3,"percent":75},{"id":"b","name":"Cheese","name_ta":"சீஸ்","votes":1,"percent":25}]}"""

    @Test fun tasteLabNoPoll404IsNullWithoutANotice() {
        runBlocking { vm.loadTasteLab("THORAIPAKKAM").join() }
        assertNull(state.tasteLab)
        assertNull(deps.notice.value)
        assertTrue(state.errors.isEmpty())
        assertTrue(requests("GET /taste-lab").single().third!!.contains("store_code=THORAIPAKKAM"))
    }

    @Test fun tasteLabVoteIsRecordedAndReloaded() {
        reply("GET /taste-lab", pollJson)
        reply("POST /taste-lab/vote", """{"recorded":true,"tallies":{"a":4,"b":1}}""")
        assertTrue(call<V45Result> { vm.voteTasteLab("a", "THORAIPAKKAM", it) }.ok)
        assertEquals("""{"dish_id":"a"}""", bodyOf("POST /taste-lab/vote"))
        until { state.tasteLab != null }
        assertEquals(75, state.tasteLab!!.options.first().percent)
    }

    @Test fun tasteLabVote404IsSurfacedAndTalliesStay() {
        reply("GET /taste-lab", pollJson)
        vm.loadTasteLab("THORAIPAKKAM")
        until { state.tasteLab != null }
        val before = state.tasteLab
        val text = "No poll is open for that dish"
        reply("POST /taste-lab/vote", detail(text), 404)
        assertFailed(call { vm.voteTasteLab("zzz", "THORAIPAKKAM", it) }, text, 404, "vote")
        assertEquals(before, state.tasteLab)
    }

    // ---------------------------------------------------------------- gift vouchers
    @Test fun voucherPurchaseSendsTheBodyAndMovesMoney() {
        reply("POST /vouchers/purchase", """{"code":"GIFT-AB12","amount":500.0,"share_text":"A gift","share_text_ta":"பரிசு","expires_at":"2027-03-13T00:00:00Z"}""")
        reply("GET /wallet", """{"walletBalance":1500.0,"transactions":[]}""")
        reply("GET /rewards-hub", hubJson)
        reply("GET /vouchers", "[]")
        val (resp, result) = call<Pair<VoucherPurchaseResponse?, V45Result>> { cb ->
            vm.purchaseVoucher(500, "Priya", "Happy birthday") { r, v -> cb(r to v) }
        }
        assertTrue(result.message, result.ok)
        assertEquals("GIFT-AB12", resp!!.code)
        assertJson("""{"amount":500.0,"recipient_name":"Priya","message":"Happy birthday"}""", bodyOf("POST /vouchers/purchase"))
        assertEquals(1, moneyMoved.get())
    }

    @Test fun voucherPurchase409GivesNoCodeAndNoMoneyMoves() {
        val text = "You can buy 3 gift vouchers in 24 hours; try again tomorrow"
        reply("POST /vouchers/purchase", detail(text), 409)
        val (resp, result) = call<Pair<VoucherPurchaseResponse?, V45Result>> { cb ->
            vm.purchaseVoucher(500, "Priya", "") { r, v -> cb(r to v) }
        }
        assertNull(resp)
        assertFailed(result, text, 409, "voucherBuy")
        assertEquals(0, moneyMoved.get())
        assertNoRequestAt("GET /wallet", "GET /rewards-hub")
    }

    @Test fun voucherRedeemUpdatesTheWalletFrom200() {
        reply("POST /vouchers/redeem", """{"redeemed":true,"amount":500.0,"wallet_balance":1000.0}""")
        assertTrue(call<V45Result> { vm.redeemVoucher("GIFT-AB12", it) }.ok)
        assertEquals("""{"code":"GIFT-AB12"}""", bodyOf("POST /vouchers/redeem"))
        assertEquals(1000.0, state.walletBalance!!, 0.0)
        assertEquals(1, moneyMoved.get())
    }

    @Test fun voucherRedeem409And404ChangeNothing() {
        val used = "This voucher has already been redeemed"
        reply("POST /vouchers/redeem", detail(used), 409)
        assertFailed(call { vm.redeemVoucher("GIFT-AB12", it) }, used, 409, "voucherRedeem")
        val unknown = "We do not recognise that voucher code"
        reply("POST /vouchers/redeem", detail(unknown), 404)
        assertFailed(call { vm.redeemVoucher("GIFT-ZZZZ", it) }, unknown, 404, "voucherRedeem")
        assertNull(state.walletBalance)
        assertEquals(0, moneyMoved.get())
    }

    // ---------------------------------------------------------------- live information and hub
    @Test fun storeLiveParsesRainHappyHourAndNightOwlBoxes() {
        reply(
            "GET /store-live",
            """{"store_code":"THORAIPAKKAM","rain":{"active":true,"surge_amount":0,"banner_message":"Raining? Hot food is on the way"},
            "happy_hour":{"enabled":true,"live_now":false,"start_hour":16,"end_hour":18,"discount_percent":15,"max_discount":60.0,"offer_code":"HAPPY15"},
            "night_owl_boxes":[{"id":8,"title":"Night Owl Box","title_ta":"நைட் ஆல் பாக்ஸ்","price":249.0,"discount_percent":40,"final_price":149.4,
            "quantity":6,"start_hour":22,"end_hour":24,"is_active":true,"live_now":false}]}""",
        )
        vm.loadStoreLive("THORAIPAKKAM")
        until { state.storeLive != null }
        val live = state.storeLive!!
        assertTrue(live.rain.active)
        assertEquals(0, live.rain.surgeAmount)
        assertEquals("Raining? Hot food is on the way", live.rain.bannerMessage)
        assertTrue(live.happyHour.enabled && !live.happyHour.liveNow)
        assertEquals(16, live.happyHour.startHour)
        assertEquals(60.0, live.happyHour.maxDiscount!!, 0.0)
        assertEquals("HAPPY15", live.happyHour.offerCode)
        val box = live.nightOwlBoxes.single()
        assertEquals(149.4, box.finalPrice, 0.0)
        assertEquals(22, box.startHour)
        assertEquals(24, box.endHour)
        assertTrue(box.isActive && !box.liveNow)
        assertTrue(requests("GET /store-live").single().third!!.contains("store_code=THORAIPAKKAM"))
    }

    @Test fun rewardsHubAndVouchersLoadFromTheServer() {
        reply("GET /rewards-hub", hubJson)
        reply(
            "GET /vouchers",
            """[{"code":"GIFT-AB12","amount":500.0,"recipient_name":"Priya","message":"Hi","status":"ACTIVE","expires_at":"2027-03-13T00:00:00Z",
            "redeemed_at":null,"created_at":"2026-12-13T09:00:00Z"}]""",
        )
        vm.loadRewards()
        until { state.hub != null && state.vouchers.isNotEmpty() }
        assertEquals(3, state.hub!!.ecoOrdersCount)
        assertEquals(2, state.hub!!.ecoOrdersToNext)
        assertEquals(50, state.hub!!.ecoBonusPoints)
        assertEquals("BDAY-AB12", state.hub!!.coupons.single().code)
        assertEquals("ACTIVE", state.vouchers.single().status)
        assertNull(state.vouchers.single().redeemedAt)
    }

    @Test fun hygieneShowsOnlyServerValues() {
        reply("GET /hygiene", """{"fssai_license":"12345678901234","sanitized_at_ist":"10:30 AM","oil_changed_at_ist":"09:00 AM","shift_chef":"Kumar","hygiene_score":96}""")
        vm.loadHygiene("THORAIPAKKAM")
        until { state.hygiene != null }
        assertEquals(96, state.hygiene!!.hygieneScore)
        assertEquals("Kumar", state.hygiene!!.shiftChef)
    }

    @Test fun hygiene404LeavesTheCardHidden() {
        runBlocking { vm.loadHygiene("THORAIPAKKAM").join() }
        assertEquals(1, requests("GET /hygiene").size)
        assertNull(state.hygiene)
        assertNull(deps.notice.value)
    }
}
