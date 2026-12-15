package com.sandos.app.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sandos.app.data.features.BoxQrClaimBody
import com.sandos.app.data.features.CateringQuoteBody
import com.sandos.app.data.features.CateringQuoteResponse
import com.sandos.app.data.features.CateringRequestBody
import com.sandos.app.data.features.CateringRequestResponse
import com.sandos.app.data.features.DineInTab
import com.sandos.app.data.features.HygieneProofResponse
import com.sandos.app.data.features.LunchDayBody
import com.sandos.app.data.features.LunchPlanResponse
import com.sandos.app.data.features.LunchSubscriptionBody
import com.sandos.app.data.features.LunchSwapBody
import com.sandos.app.data.features.MicroIssueBody
import com.sandos.app.data.features.MicroIssueResponse
import com.sandos.app.data.features.RewardsHubResponse
import com.sandos.app.data.features.RiderTipBody
import com.sandos.app.data.features.RiderTipResponse
import com.sandos.app.data.features.ScratchResultResponse
import com.sandos.app.data.features.SettlementBody
import com.sandos.app.data.features.SettlementResponse
import com.sandos.app.data.features.StoreLiveResponse
import com.sandos.app.data.features.TabOpenBody
import com.sandos.app.data.features.TabRoundBody
import com.sandos.app.data.features.TableQrResponse
import com.sandos.app.data.features.TasteLabPoll
import com.sandos.app.data.features.TasteLabVoteBody
import com.sandos.app.data.features.VoucherDto
import com.sandos.app.data.features.VoucherPurchaseBody
import com.sandos.app.data.features.VoucherPurchaseResponse
import com.sandos.app.data.features.VoucherRedeemBody
import com.sandos.app.data.orThrow
import com.sandos.app.data.statusCode
import com.sandos.app.data.userMessage
import com.sandos.app.domain.rupees
import com.sandos.app.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The outcome of one v4.5 action: [message] is the localized success text or the server's reason. */
data class V45Result(val ok: Boolean, val message: String, val status: Int? = null)

data class V45State(
    val hub: RewardsHubResponse? = null,
    val vouchers: List<VoucherDto> = emptyList(),
    /** null = no open poll / not loaded. */
    val tasteLab: TasteLabPoll? = null,
    val storeLive: StoreLiveResponse? = null,
    val hygiene: HygieneProofResponse? = null,
    /** null = no plan (404). */
    val lunch: LunchPlanResponse? = null,
    val catering: List<CateringRequestResponse> = emptyList(),
    val cateringQuote: CateringQuoteResponse? = null,
    /** null = no open tab today (404). */
    val tab: DineInTab? = null,
    /** By order id. */
    val settlements: Map<Int, SettlementResponse> = emptyMap(),
    /** Tips the server confirmed (2xx) this session, by order id. */
    val tips: Map<Int, RiderTipResponse> = emptyMap(),
    /** By order id. */
    val scratch: Map<Int, ScratchResultResponse> = emptyMap(),
    /** The latest server-reported wallet balance. */
    val walletBalance: Double? = null,
    /** In-flight action keys. */
    val busy: Set<String> = emptySet(),
    /** The last server or validation error per key, for inline UI. */
    val errors: Map<String, String> = emptyMap(),
    /** Load keys an older server answered 404/405 where 404 is not a domain answer. */
    val unsupported: Set<String> = emptySet(),
)

/**
 * v4.5 retention, order extras, lunch, catering and live branch information. Nothing is ever written
 * locally before the server says 2xx: loads treat only 404/405 as "empty", actions report every failure.
 */
class V45ViewModel(private val deps: Deps, private val onMoneyMoved: () -> Unit = {}) : ViewModel() {
    private val mutable = MutableStateFlow(V45State())
    val state: StateFlow<V45State> = mutable

    fun clear() {
        viewModelScope.coroutineContext.cancelChildren()
        mutable.value = V45State()
    }

    fun clearError(key: String) = mutable.update { it.copy(errors = it.errors - key) }

    private fun text(key: String, vararg vars: Pair<String, Any>) = tr(deps.prefs.value.language, key, *vars)
    private val tamil get() = deps.prefs.value.language == "ta"

    // ---------------------------------------------------------------- loads
    /**
     * GET [fetch] into state with [put]. 404/405 resets to [empty] without an error; [notFoundIsAnswer] marks
     * endpoints whose 404 means "nothing yet" rather than "older server". Other failures land in errors[key].
     */
    private fun <T> load(
        key: String,
        needsSignIn: Boolean,
        notFoundIsAnswer: Boolean,
        empty: (V45State) -> V45State,
        fetch: suspend () -> T,
        put: (V45State, T) -> V45State,
    ): Job {
        if (needsSignIn && !deps.signedIn.value) {
            mutable.update { empty(it).copy(errors = it.errors - key) }
            return Job().apply { complete() }
        }
        return viewModelScope.launch {
            try {
                val reply = fetch()
                mutable.update { s -> put(s, reply).let { it.copy(errors = it.errors - key, unsupported = it.unsupported - key) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val status = e.statusCode()
                if (status == 404 || status == 405) {
                    val older = status == 405 || !notFoundIsAnswer
                    mutable.update { s ->
                        empty(s).let { it.copy(errors = it.errors - key, unsupported = if (older) it.unsupported + key else it.unsupported - key) }
                    }
                } else {
                    mutable.update { it.copy(errors = it.errors + (key to e.userMessage(deps.prefs.value.language))) }
                }
            }
        }
    }

    fun loadRewards() {
        load("hub", true, false, { it.copy(hub = null) }, { deps.api.rewardsHub() }) { s, r -> s.copy(hub = r) }
        load("vouchers", true, false, { it.copy(vouchers = emptyList()) }, { deps.api.giftVouchers() }) { s, r -> s.copy(vouchers = r) }
    }

    fun loadTasteLab(storeCode: String?) =
        load("tasteLab", false, true, { it.copy(tasteLab = null) }, { deps.api.tasteLab(storeCode) }) { s, r -> s.copy(tasteLab = r) }

    fun loadStoreLive(storeCode: String?) =
        load("storeLive", false, false, { it.copy(storeLive = null) }, { deps.api.storeLive(storeCode) }) { s, r -> s.copy(storeLive = r) }

    fun loadHygiene(storeCode: String?) =
        load("hygiene", false, false, { it.copy(hygiene = null) }, { deps.api.kitchenHygiene(storeCode) }) { s, r -> s.copy(hygiene = r) }

    fun loadLunch() =
        load("lunch", true, true, { it.copy(lunch = null) }, { deps.api.lunchPlan() }) { s, r -> s.copy(lunch = r) }

    fun loadCatering() =
        load("catering", true, false, { it.copy(catering = emptyList()) }, { deps.api.cateringRequests() }) { s, r -> s.copy(catering = r) }

    fun loadTab() =
        load("tab", true, true, { it.copy(tab = null) }, { deps.api.currentDineInTab() }) { s, r -> s.copy(tab = r) }

    fun loadSettlement(orderId: Int) =
        load("settlement:$orderId", true, true, { it.copy(settlements = it.settlements - orderId) }, { deps.api.splitSettlement(orderId) }) { s, r ->
            s.copy(settlements = s.settlements + (orderId to r))
        }

    fun refreshWallet() =
        load("wallet", true, false, { it }, { deps.api.wallet() }) { s, r -> s.copy(walletBalance = r.walletBalance) }

    // ---------------------------------------------------------------- actions
    private fun fail(key: String, message: String, status: Int?): V45Result {
        mutable.update { it.copy(errors = it.errors + (key to message)) }
        deps.notice.value = message
        return V45Result(false, message, status)
    }

    /** Runs [call] with [key] busy. [ok] applies a 2xx reply to state and returns the success text. */
    private fun <T> act(key: String, done: (T?, V45Result) -> Unit, call: suspend () -> T, ok: (T) -> String) {
        // A second tap while the same action is in flight is ignored; its reply arrives through the first call.
        var started = false
        mutable.update { s ->
            started = key !in s.busy
            if (started) s.copy(busy = s.busy + key) else s
        }
        if (!started) return
        viewModelScope.launch {
            val outcome: Pair<T?, V45Result> = try {
                val reply = call()
                val message = ok(reply)
                mutable.update { it.copy(errors = it.errors - key) }
                reply to V45Result(true, message)
            } catch (e: CancellationException) {
                mutable.update { it.copy(busy = it.busy - key) }
                throw e
            } catch (e: Exception) {
                null to fail(key, e.userMessage(deps.prefs.value.language), e.statusCode())
            }
            mutable.update { it.copy(busy = it.busy - key) }
            done(outcome.first, outcome.second)
        }
    }

    private fun <T> act1(key: String, onResult: (V45Result) -> Unit, call: suspend () -> T, ok: (T) -> String) =
        act(key, { _: T?, r -> onResult(r) }, call, ok)

    fun tipRider(orderId: Int, amount: Int, walletBalance: Double?, onResult: (V45Result) -> Unit = {}) {
        val key = "tip:$orderId"
        if (amount !in 10..500) return onResult(fail(key, text("tip.range"), null))
        if (walletBalance != null && walletBalance < amount) {
            return onResult(fail(key, text("tip.insufficient", "amount" to rupees(walletBalance)), null))
        }
        act1(key, onResult, { deps.api.tipRider(orderId, RiderTipBody(amount.toDouble(), "WALLET")) }) { reply ->
            mutable.update { it.copy(tips = it.tips + (orderId to reply), walletBalance = reply.walletBalance) }
            deps.featurePrefs.update { it.copy(tippedOrders = it.tippedOrders + (orderId to amount.toDouble())) }
            onMoneyMoved()
            text("tip.done", "amount" to rupees(reply.amount), "name" to reply.riderName)
        }
    }

    fun scratch(orderId: Int, onResult: (V45Result) -> Unit = {}) =
        act1("scratch:$orderId", onResult, { deps.api.claimScratchCard(orderId) }) { reply ->
            mutable.update { it.copy(scratch = it.scratch + (orderId to reply)) }
            onMoneyMoved()
            if (tamil) reply.titleTa.ifBlank { reply.title } else reply.title
        }

    fun claimStamps(onResult: (V45Result) -> Unit = {}) =
        act1("stamps", onResult, { deps.api.claimStampReward() }) { reply ->
            loadRewards()
            text("stamp.claimed", "code" to reply.voucherCode)
        }

    fun claimBoxCode(code: String, onResult: (V45Result) -> Unit = {}) {
        val clean = code.trim().uppercase()
        act1("boxqr", onResult, { deps.api.claimBoxQr(BoxQrClaimBody(clean)) }) { reply ->
            loadRewards()
            text("qr.claimed", "amount" to rupees(reply.bonusAmount), "code" to reply.code)
        }
    }

    fun resolveTable(code: String, onResult: (TableQrResponse?, V45Result) -> Unit) =
        act("table", onResult, { deps.api.resolveTableQr(code.trim()) }) { reply ->
            text("qr.tableSwitched", "table" to reply.tableNumber)
        }

    fun claimBirthday(onResult: (V45Result) -> Unit = {}) =
        act1("birthday", onResult, { deps.api.claimBirthday() }) { coupon ->
            loadRewards()
            text("bday.coupon", "title" to (if (tamil) coupon.titleTa.ifBlank { coupon.title } else coupon.title), "code" to coupon.code)
        }

    fun purchaseVoucher(amount: Int, recipient: String, message: String, onResult: (VoucherPurchaseResponse?, V45Result) -> Unit) =
        act("voucherBuy", onResult, { deps.api.purchaseGiftVoucher(VoucherPurchaseBody(amount.toDouble(), recipient.trim(), message.trim())) }) { reply ->
            loadRewards()
            refreshWallet()
            onMoneyMoved()
            text("voucher.bought", "code" to reply.code, "amount" to rupees(reply.amount))
        }

    fun redeemVoucher(code: String, onResult: (V45Result) -> Unit = {}) {
        val clean = code.trim().uppercase()
        act1("voucherRedeem", onResult, { deps.api.redeemGiftVoucher(VoucherRedeemBody(clean)) }) { reply ->
            mutable.update { it.copy(walletBalance = reply.walletBalance) }
            onMoneyMoved()
            text("voucher.redeemedToast", "amount" to rupees(reply.amount), "code" to clean)
        }
    }

    fun voteTasteLab(optionId: String, storeCode: String?, onResult: (V45Result) -> Unit = {}) =
        act1("vote", onResult, { deps.api.voteTasteLab(TasteLabVoteBody(optionId)) }) {
            loadTasteLab(storeCode)
            text("tastelab.voted")
        }

    fun reportMicroIssue(
        orderId: Int,
        issueType: String,
        itemName: String,
        description: String,
        onResult: (MicroIssueResponse?, V45Result) -> Unit,
    ) = act("micro:$orderId", onResult, { deps.api.microIssue(orderId, MicroIssueBody(issueType, itemName.trim(), description.trim())) }) { reply ->
        mutable.update { it.copy(walletBalance = reply.walletBalance) }
        if (reply.credited) {
            onMoneyMoved()
            text("micro.credited", "amount" to rupees(reply.amount))
        } else {
            text("micro.review")
        }
    }

    fun markSettlement(orderId: Int, participantName: String, paid: Boolean, onResult: (V45Result) -> Unit = {}) =
        act1("settle:$orderId", onResult, { deps.api.markSplitSettlement(orderId, SettlementBody(participantName, paid)) }) { reply ->
            mutable.update { it.copy(settlements = it.settlements + (orderId to reply)) }
            text("split.collected", "collected" to rupees(reply.collected), "pending" to rupees(reply.pending))
        }

    fun openTab(storeCode: String, table: String, onResult: (V45Result) -> Unit = {}) =
        act1("tabOpen", onResult, { deps.api.openDineInTab(TabOpenBody(storeCode, table.trim())) }) { tab ->
            mutable.update { it.copy(tab = tab) }
            text("tab.openSub", "table" to tab.tableNumber)
        }

    fun addTabRound(orderId: Int, onResult: (V45Result) -> Unit = {}) =
        act1("tabRound", onResult, { deps.api.addDineInTabRound(TabRoundBody(orderId)) }) { tab ->
            mutable.update { it.copy(tab = tab) }
            text("tab.total", "amount" to rupees(tab.grandTotal), "due" to rupees(tab.amountDue))
        }

    fun settleTab(orderId: Int, onResult: (V45Result) -> Unit = {}) =
        act1("tabSettle", onResult, { deps.api.settleDineInTab(orderId) }) {
            loadTab()
            text("tab.settled")
        }

    fun saveLunch(body: LunchSubscriptionBody, onResult: (V45Result) -> Unit = {}) =
        act1("lunchSave", onResult, { deps.api.syncLunchSubscription(body) }) {
            loadLunch()
            text("lunch.saved")
        }

    fun stopLunch(onResult: (V45Result) -> Unit = {}) =
        act1("lunchStop", onResult, { deps.api.deleteLunchPlan().orThrow() }) {
            mutable.update { it.copy(lunch = null) }
            loadLunch()
            text("lunch.stopped")
        }

    fun skipLunch(day: LocalDate, onResult: (V45Result) -> Unit = {}) =
        act1("lunchSkip", onResult, { deps.api.skipLunchDay(LunchDayBody(day.toString())) }) { plan ->
            mutable.update { it.copy(lunch = plan) }
            text("lunch.skipped", "date" to (plan.skipDate ?: day.toString()))
        }

    fun swapLunch(day: LocalDate, menuItemId: Int, onResult: (V45Result) -> Unit = {}) =
        act1("lunchSwap", onResult, { deps.api.swapLunchDay(LunchSwapBody(day.toString(), menuItemId)) }) { plan ->
            mutable.update { it.copy(lunch = plan) }
            text("lunch.swapped", "date" to (plan.swapDate ?: day.toString()), "dish" to plan.swapDishName.orEmpty())
        }

    /** The local reason a catering body cannot be sent, or null. The server re-checks everything. */
    private fun cateringProblem(headcount: Int, dishes: Int): String? = when {
        headcount < 10 -> text("catering.minHeadcount")
        dishes == 0 -> text("catering.pickDish")
        else -> null
    }

    fun quoteCatering(body: CateringQuoteBody, onResult: (V45Result) -> Unit = {}) {
        cateringProblem(body.headcount, body.items.size)?.let { return onResult(fail("cateringQuote", it, null)) }
        act1("cateringQuote", onResult, { deps.api.cateringQuote(body) }) { quote ->
            mutable.update { it.copy(cateringQuote = quote) }
            text("catering.discount", "percent" to quote.discountPercent, "amount" to rupees(quote.discountAmount))
        }
    }

    fun requestCatering(body: CateringRequestBody, onResult: (CateringRequestResponse?, V45Result) -> Unit) {
        cateringProblem(body.headcount, body.items.size)?.let { return onResult(null, fail("cateringSend", it, null)) }
        act("cateringSend", onResult, { deps.api.requestCatering(body) }) { request ->
            loadCatering()
            text("catering.submitted", "id" to request.id, "status" to text("catering.status.${request.status}"))
        }
    }
}
