package com.sandos.app.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sandos.app.data.OrderBody
import com.sandos.app.data.Order
import com.sandos.app.data.QuoteBody
import com.sandos.app.data.Quote
import com.sandos.app.data.SandosJson
import com.sandos.app.data.TodaysOffer
import com.sandos.app.data.statusCode
import com.sandos.app.data.userMessage
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.MAX_ITEM_QTY
import com.sandos.app.domain.Schedule
import com.sandos.app.domain.Validate
import com.sandos.app.domain.addLine
import com.sandos.app.domain.FreebieView
import com.sandos.app.domain.cartFreebie
import com.sandos.app.domain.changeQuantity
import com.sandos.app.domain.features.appendCurbsideNote
import com.sandos.app.domain.features.mergeDeliveryInstructions
import com.sandos.app.domain.features.GatewayResult
import com.sandos.app.domain.features.PayInterrupt
import com.sandos.app.domain.features.PayStep
import com.sandos.app.domain.features.busy
import com.sandos.app.domain.features.canStartOnlinePayment
import com.sandos.app.domain.features.interruptFor
import com.sandos.app.domain.features.isOnlineMethod
import com.sandos.app.domain.features.needsGateway
import com.sandos.app.domain.features.normalisePromoCode
import com.sandos.app.domain.features.onServerStatus
import com.sandos.app.domain.features.onlinePaymentAvailable
import com.sandos.app.domain.features.onGatewayResult as stepAfterGateway
import com.sandos.app.data.CancelBody
import com.sandos.app.data.features.PayOrderBody
import com.sandos.app.data.features.PaymentsConfig
import com.sandos.app.data.features.VerifyPaymentBody
import com.sandos.app.domain.freebieView
import com.sandos.app.domain.previewTotal
import com.sandos.app.domain.orderClaimId
import com.sandos.app.domain.quoteClaimId
import com.sandos.app.domain.scheduledFor
import com.sandos.app.domain.toOrderLines
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import java.time.Instant
import java.util.UUID

data class CheckoutOptions(
    val offerCode: String? = null,
    val useWallet: Boolean = false,
    val useMealPack: Boolean = false,
    val flashDropId: Int? = null,
    val cutlery: Boolean = false,
    val sauceOnSide: Boolean = false,
    val dips: List<String> = emptyList(),
    val separateVegBag: Boolean = false,
    val gift: Boolean = false,
    val forSomeoneElse: Boolean = false,
    val giftNote: String = "",
    val hidePrices: Boolean = false,
    val recipientName: String = "",
    val recipientPhone: String = "",
    val gstInvoice: Boolean = false,
    val company: String = "",
    val gstin: String = "",
    val schedule: Schedule = Schedule.Asap,
    val addressId: Int? = null,
    val instructions: String = "",
    val payment: String? = null,
    val bulkCatering: Boolean = false,
    /** Today's Offer the customer chose not to take. Any other offer is claimed automatically once earned. */
    val declinedOfferId: Int? = null,
)

data class CartState(
    val lines: List<CartLine> = emptyList(),
    val options: CheckoutOptions = CheckoutOptions(),
    val quote: Quote? = null,
    val quoting: Boolean = false,
    val quoteError: String? = null,
    val placing: Boolean = false,
    /** Bumped by every re-price request; only the reply to the latest one is applied. */
    val quoteSeq: Int = 0,
    /** The request [quote] / [quoteError] answer. Equal to [quoteSeq] once the latest re-price has landed. */
    val quotedSeq: Int = 0,
    /** Online checkout progress; the cart is cleared only once the server has verified the payment. */
    val pay: PayStep = PayStep.Idle,
    /** `GET /api/v1/payments/config`; null until loaded. */
    val paymentsConfig: PaymentsConfig? = null,
    /** Set when UPI was asked for without a usable sign-in: once signed in, checkout carries on with UPI. */
    val resumeUpiAfterSignIn: Boolean = false,
)

/** Today's Offer for Home and the cart bar: the preview subtotal, refined by the last quote for the same offer. */
fun CartState.freebie(offer: TodaysOffer?): FreebieView? = freebieView(
    offer,
    previewTotal(lines),
    wantsClaim = offer != null && options.declinedOfferId != offer.id,
    server = quote?.dailyOfferProgress?.takeIf { offer != null && it.offerId == offer.id },
)

/** Today's Offer on the cart screen, where the server's quote has the final word. */
fun CartState.checkoutFreebie(offer: TodaysOffer?): FreebieView? =
    cartFreebie(offer, quote, previewTotal(lines), wantsClaim = offer == null || options.declinedOfferId != offer.id)

private val LINES = ListSerializer(CartLine.serializer())

class CartViewModel(private val deps: Deps, private val quoteDelayMs: Long = 250) : ViewModel() {
    private val mutable = MutableStateFlow(CartState(lines = restore()))
    val state: StateFlow<CartState> = mutable
    private var quoting: Job? = null

    /** Reused until an order is accepted, so retrying after a lost reply cannot place it twice. */
    private var clientOrderId = newOrderId()

    /** An online order placed but not yet paid, and the cart key it was placed with. */
    private var pendingOnline: Order? = null
    private var pendingOnlineKey: String? = null

    /** Where to go once an online payment is verified (the tracker). */
    private var afterPaid: ((Order) -> Unit)? = null

    init {
        // The merchant switching Today's Offer on, off or to another dish re-prices an open cart.
        viewModelScope.launch {
            deps.todaysOffer.drop(1).collect { if (mutable.value.lines.isNotEmpty()) requote() }
        }
    }

    private fun newOrderId() = "and-" + UUID.randomUUID().toString()

    private fun restore(): List<CartLine> = deps.prefs.value.cartJson.takeIf { it.isNotBlank() }?.let {
        try {
            SandosJson.decodeFromString(LINES, it)
        } catch (_: IllegalArgumentException) {
            null
        }
    }.orEmpty()

    private fun setLines(change: (List<CartLine>) -> List<CartLine>) {
        val before = mutable.value.lines
        val after = change(before)
        if (after == before) return
        clientOrderId = newOrderId()
        // The cart changed under an unpaid online order: that order no longer matches, so let it go.
        if (pendingOnline != null) viewModelScope.launch { abandonPendingOnline() }
        mutable.update { it.copy(lines = after, quote = null, quoteError = null) }
        deps.prefs.update { it.copy(cartJson = SandosJson.encodeToString(LINES, after)) }
        requote()
    }

    fun add(line: CartLine, capOf: (Int) -> Int = { MAX_ITEM_QTY }) = setLines { addLine(it, line, capOf) }
    fun replaceCart(lines: List<CartLine>) = setLines { lines }
    fun change(key: String, delta: Int, capOf: (Int) -> Int = { MAX_ITEM_QTY }) = setLines { changeQuantity(it, key, delta, capOf) }
    fun clear() {
        setLines { emptyList() }
        mutable.update { it.copy(options = CheckoutOptions()) }
    }

    fun setOptions(change: (CheckoutOptions) -> CheckoutOptions) {
        val before = mutable.value.options
        val after = change(before)
        mutable.update { it.copy(options = after) }
        if (before.offerCode != after.offerCode || before.useWallet != after.useWallet ||
            before.useMealPack != after.useMealPack || before.flashDropId != after.flashDropId ||
            before.declinedOfferId != after.declinedOfferId
        ) requote()
    }

    /**
     * Quick-apply from a promo pill or offer card: the code is kept on the checkout options, so the
     * next quote and the order both carry it, even when the cart is still empty. Returns the stored code.
     */
    fun applyPromo(code: String): String? {
        val stored = normalisePromoCode(code) ?: return null
        setOptions { it.copy(offerCode = stored) }
        return stored
    }

    /** Claim or give back Today's free dish. The server re-checks the threshold on every quote. */
    fun setFreebieClaimed(offerId: Int, claimed: Boolean) = setOptions {
        it.copy(declinedOfferId = if (claimed) it.declinedOfferId.takeIf { id -> id != offerId } else offerId)
    }

    private fun quoteBody(): QuoteBody? {
        val settings = deps.prefs.value
        val store = settings.storeCode ?: return null
        val s = mutable.value
        if (s.lines.isEmpty()) return null
        return QuoteBody(
            storeCode = store,
            fulfillmentType = settings.mode,
            items = toOrderLines(s.lines),
            offerCode = s.options.offerCode,
            tableNumber = settings.tableNumber.takeIf { settings.mode == "DINE_IN" && Validate.table(it) },
            useWalletBalance = s.options.useWallet,
            flashDropId = s.options.flashDropId,
            useMealPackCredit = s.options.useMealPack,
            claimDailyOfferId = quoteClaimId(deps.todaysOffer.value, s.options.declinedOfferId),
        )
    }

    fun requote() {
        quoting?.cancel()
        val body = quoteBody()
        // A reply that has already left OkHttp can outlive cancel(): the sequence number drops it.
        val seq = mutable.updateAndGet { it.copy(quoteSeq = it.quoteSeq + 1) }.quoteSeq
        if (body == null) {
            mutable.update { it.copy(quote = null, quoting = false, quoteError = null, quotedSeq = seq) }
            return
        }
        mutable.update { it.copy(quoting = true, quoteError = null) }
        quoting = viewModelScope.launch {
            delay(quoteDelayMs)
            try {
                val quote = deps.api.quote(body)
                mutable.update { if (it.quoteSeq != seq) it else it.copy(quote = quote, quoting = false, quotedSeq = seq) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mutable.value.quoteSeq != seq) return@launch
                mutable.update { if (it.quoteSeq != seq) it else it.copy(quote = null, quoting = false, quoteError = e.userMessage(deps.prefs.value.language), quotedSeq = seq) }
                // A rejected flash drop or meal credit must not keep the whole bill from pricing.
                val o = mutable.value.options
                if (e.statusCode() in listOf(404, 409) && (o.flashDropId != null || o.useMealPack)) {
                    deps.notice.value = e.userMessage(deps.prefs.value.language)
                    setOptions { it.copy(flashDropId = null, useMealPack = false) }
                }
            }
        }
    }

    /** The reason checkout cannot go ahead (a string key), or null when it can. */
    fun blocker(now: Instant = Instant.now()): String? {
        val settings = deps.prefs.value
        val s = mutable.value
        val o = s.options
        return when {
            s.lines.isEmpty() -> "cart.empty"
            settings.mode == "DELIVERY" && o.addressId == null -> "checkout.needAddress"
            settings.mode == "DINE_IN" && !Validate.table(settings.tableNumber) -> "checkout.badTable"
            o.gstInvoice && !Validate.gstin(o.gstin) -> "checkout.badGstin"
            !com.sandos.app.domain.scheduleInWindow(o.schedule, now) -> "checkout.slotPassed"
            else -> null
        }
    }

    fun orderBody(now: Instant = Instant.now()): OrderBody? {
        val q = quoteBody() ?: return null
        val settings = deps.prefs.value
        val o = mutable.value.options
        val delivery = settings.mode == "DELIVERY"
        val hasRecipient = o.gift || o.forSomeoneElse
        val payment = o.payment?.takeIf { it in com.sandos.app.domain.paymentMethods(settings.mode) }
            ?: com.sandos.app.domain.paymentMethods(settings.mode).first()
        return OrderBody(
            storeCode = q.storeCode,
            fulfillmentType = q.fulfillmentType,
            items = q.items,
            clientOrderId = clientOrderId,
            paymentMethod = payment,
            offerCode = q.offerCode,
            tableNumber = q.tableNumber,
            useWalletBalance = q.useWalletBalance,
            flashDropId = q.flashDropId,
            useMealPackCredit = q.useMealPackCredit,
            addressId = o.addressId.takeIf { delivery },
            scheduledFor = scheduledFor(o.schedule, now),
            deliveryInstructions = run {
                val base = mergeDeliveryInstructions(o.instructions, o.separateVegBag, o.forSomeoneElse)
                val withCurbside = appendCurbsideNote(base, settings.mode, deps.featurePrefs.value.curbsideVehicleTag)
                val bulkPrefix = if (o.bulkCatering) "[Bulk Catering]" else null
                listOfNotNull(bulkPrefix, withCurbside).joinToString(" · ").takeIf { it.isNotEmpty() }
            },
            includeCutlery = o.cutlery,
            sauceOnSide = o.sauceOnSide,
            dipSelections = o.dips,
            isGift = o.gift,
            giftNote = o.giftNote.trim().ifEmpty { null }.takeIf { o.gift },
            hidePricesOnReceipt = o.gift && o.hidePrices,
            billingCompanyName = o.company.trim().ifEmpty { null }.takeIf { o.gstInvoice },
            billingGstin = o.gstin.trim().uppercase().takeIf { o.gstInvoice },
            recipientName = o.recipientName.trim().ifEmpty { null }.takeIf { hasRecipient },
            recipientPhone = o.recipientPhone.takeIf { hasRecipient && Validate.phone(it) },
            claimDailyOfferId = orderClaimId(mutable.value.quote, o.declinedOfferId),
        )
    }

    fun place(onPlaced: (Order) -> Unit) {
        if (mutable.value.placing || mutable.value.pay.busy) return
        if (mutable.value.pay is PayStep.Paid) mutable.update { it.copy(pay = PayStep.Idle) }
        val first = orderBody() ?: return
        if (isOnlineMethod(first.paymentMethod)) {
            placeAndPay(onPlaced)
            return
        }
        val someoneElse = mutable.value.options.forSomeoneElse
        mutable.update { it.copy(placing = true, pay = PayStep.Idle) }
        viewModelScope.safely(deps, onError = { e ->
            mutable.update { it.copy(placing = false) }
            deps.notice.value = e.userMessage(deps.prefs.value.language)
            // Today's Offer ended or changed between the quote and the order: re-price before a retry.
            if (first.claimDailyOfferId != null && e.statusCode() in listOf(409, 422)) requote()
        }) {
            // Paying cash after an unpaid online attempt: that order is cancelled first, so the kitchen
            // never gets both, and this order gets its own key (the old one would replay the online order).
            if (pendingOnline != null && !abandonPendingOnline()) {
                mutable.update { it.copy(placing = false) }
                return@safely
            }
            val body = orderBody() ?: run { mutable.update { it.copy(placing = false) }; return@safely }
            val order = deps.api.placeOrder(body).order
            recordPlaced(order, body.includeCutlery, someoneElse)
            clear()
            mutable.update { it.copy(placing = false) }
            onPlaced(order)
        }
    }

    private fun recordPlaced(order: Order, includeCutlery: Boolean, someoneElse: Boolean) {
        deps.featurePrefs.update { cur ->
            cur.copy(
                excludedUsualOrderIds = if (someoneElse) cur.excludedUsualOrderIds + order.id else cur.excludedUsualOrderIds,
                ecoOrdersSaved = if (!includeCutlery) cur.ecoOrdersSaved + 1 else cur.ecoOrdersSaved,
            )
        }
    }

    // ---------------------------------------------------------------- online payment (Razorpay)

    /** On entering Cart/Checkout: read whether online payment is on and in test mode. */
    fun loadPaymentsConfig() {
        if (mutable.value.pay is PayStep.Paid) mutable.update { it.copy(pay = PayStep.Idle) }
        viewModelScope.launch {
            try {
                val config = deps.api.paymentsConfig()
                mutable.update { it.copy(paymentsConfig = config) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Unknown stays "available": the create-order call gives the real answer when tapped.
            }
        }
    }

    /**
     * Places the order as ONLINE_UPI, opens a Razorpay attempt for it and waits for the sheet. A retry after
     * a lost reply reuses the same order (same client key) and the server hands back the same open attempt.
     */
    private fun placeAndPay(onPaid: (Order) -> Unit) {
        if (!onlinePaymentAvailable(mutable.value.paymentsConfig)) {
            deps.notice.value = com.sandos.app.i18n.tr(deps.prefs.value.language, "razorpay.unavailable")
            return
        }
        val body = orderBody() ?: return
        val someoneElse = mutable.value.options.forSomeoneElse
        afterPaid = onPaid
        if (!canStartOnlinePayment(deps.signedIn.value, deps.tokens.read() != null)) {
            // A guest (or an ended session) would only meet a 401: ask for the OTP sign-in up front.
            mutable.update { it.copy(pay = PayStep.Interrupted(pendingOnline, PayInterrupt.SIGN_IN), resumeUpiAfterSignIn = true) }
            return
        }
        mutable.update { it.copy(placing = true, pay = PayStep.PlacingOrder, resumeUpiAfterSignIn = false) }
        viewModelScope.launch {
            val reuse = pendingOnline?.takeIf { pendingOnlineKey == body.clientOrderId }
            val order = reuse ?: try {
                deps.api.placeOrder(body).order.also {
                    pendingOnline = it
                    pendingOnlineKey = body.clientOrderId
                    recordPlaced(it, body.includeCutlery, someoneElse)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                interrupt(null, e, PayInterrupt.NOT_STARTED)
                if (body.claimDailyOfferId != null && e.statusCode() in listOf(409, 422)) requote()
                return@launch
            }
            if (!needsGateway(order)) {
                // The wallet covered it all: nothing for the sheet to take.
                finishPaid(order)
                return@launch
            }
            openAttempt(order)
        }
    }

    private suspend fun openAttempt(order: Order) {
        mutable.update { it.copy(placing = true, pay = PayStep.CreatingAttempt(order)) }
        try {
            val rzp = deps.api.razorpayCreateOrder(PayOrderBody(order.id))
            mutable.update { it.copy(pay = PayStep.AwaitingGateway(order, rzp)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 409 "already paid": a webhook may have settled it first.
            val status = if (e.statusCode() == 409) paymentStatusOrNull(order.id) else null
            if (status?.isPaid == true) {
                settle(onServerStatus(order, status))
            } else {
                interrupt(order, e, PayInterrupt.NOT_STARTED)
            }
        }
    }

    /** The sheet was handed to Razorpay; a recomposition must not open it again. */
    fun gatewayOpened() = mutable.update { s ->
        val step = s.pay
        if (step is PayStep.AwaitingGateway) s.copy(pay = step.copy(opened = true)) else s
    }

    /** From `MainActivity`'s `PaymentResultWithDataListener`. */
    fun onGatewayResult(result: GatewayResult) {
        val before = mutable.value.pay
        val next = stepAfterGateway(before, result)
        if (next == before) return
        mutable.update { it.copy(pay = next, placing = next.busy) }
        if (next is PayStep.Verifying && result is GatewayResult.Success) verify(next, result)
    }

    private fun verify(step: PayStep.Verifying, success: GatewayResult.Success) {
        viewModelScope.launch {
            val body = VerifyPaymentBody(step.order.id, step.rzp.razorpayOrderId, success.paymentId, success.signature.orEmpty())
            val status = try {
                deps.api.razorpayVerify(body)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The reply may have been lost after the server recorded the payment: ask once more.
                paymentStatusOrNull(step.order.id)?.takeIf { it.isPaid } ?: run {
                    interrupt(step.order, e, PayInterrupt.UNVERIFIED)
                    return@launch
                }
            }
            settle(onServerStatus(step.order, status))
        }
    }

    /** Try again after a cancel or failure, on the same order (unless it got paid meanwhile). */
    fun retryPayment() {
        val step = mutable.value.pay as? PayStep.Interrupted ?: return
        val order = step.order
        if (order == null) {
            mutable.update { it.copy(pay = PayStep.Idle) }
            afterPaid?.let { place(it) }
            return
        }
        mutable.update { it.copy(placing = true, pay = PayStep.CreatingAttempt(order)) }
        viewModelScope.launch {
            val status = paymentStatusOrNull(order.id)
            if (status?.isPaid == true) settle(onServerStatus(order, status)) else openAttempt(order)
        }
    }

    /** Pay at the door (or counter) instead: the unpaid online order is cancelled and a cash order placed. */
    fun switchToCash(onPlaced: (Order) -> Unit) {
        if (mutable.value.placing) return
        val cash = com.sandos.app.domain.paymentMethods(deps.prefs.value.mode).first { !isOnlineMethod(it) }
        mutable.update { it.copy(pay = PayStep.Idle, options = it.options.copy(payment = cash)) }
        place(onPlaced)
    }

    /** Close the retry prompt; the cart and any unpaid order stay as they are. */
    fun dismissPayment() = mutable.update { s ->
        if (s.pay is PayStep.Interrupted) s.copy(pay = PayStep.Idle, resumeUpiAfterSignIn = false) else s
    }

    /** A guest chose UPI and is off to sign in: checkout carries on with UPI when they are back. */
    fun requestUpiSignIn() = mutable.update {
        it.copy(resumeUpiAfterSignIn = true, options = it.options.copy(payment = "ONLINE_UPI"))
    }

    /**
     * Back on Checkout after the OTP sign-in: carry on with UPI where it stopped, on the same order when one
     * was already placed. The cart was never touched. Returns true when the payment was resumed.
     */
    fun resumeAfterSignIn(onPaid: (Order) -> Unit): Boolean {
        val s = mutable.value
        if (!s.resumeUpiAfterSignIn || s.placing || s.pay.busy) return false
        if (!canStartOnlinePayment(deps.signedIn.value, deps.tokens.read() != null)) return false
        mutable.update { it.copy(resumeUpiAfterSignIn = false) }
        val order = (s.pay as? PayStep.Interrupted)?.order
        if (order != null) {
            afterPaid = onPaid
            retryPayment()
        } else {
            mutable.update { it.copy(pay = PayStep.Idle, options = it.options.copy(payment = "ONLINE_UPI")) }
            place(onPaid)
        }
        return true
    }

    /** A failed payment call as a prompt: a 401 asks for a sign-in, anything else offers retry or cash. */
    private fun interrupt(order: Order?, e: Throwable, otherwise: PayInterrupt) {
        val reason = interruptFor(e.statusCode(), otherwise)
        val signIn = reason == PayInterrupt.SIGN_IN
        mutable.update {
            it.copy(
                placing = false,
                pay = PayStep.Interrupted(order, reason, if (signIn) null else e.userMessage(deps.prefs.value.language)),
                resumeUpiAfterSignIn = it.resumeUpiAfterSignIn || signIn,
            )
        }
    }

    private suspend fun paymentStatusOrNull(orderId: Int) = try {
        deps.api.razorpayStatus(orderId)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun settle(step: PayStep) {
        if (step is PayStep.Paid) finishPaid(step.order) else mutable.update { it.copy(placing = false, pay = step) }
    }

    private fun finishPaid(order: Order) {
        val go = afterPaid
        afterPaid = null
        pendingOnline = null
        pendingOnlineKey = null
        clear()
        mutable.update { it.copy(placing = false, pay = PayStep.Paid(order, order.paymentMethod.orEmpty())) }
        go?.invoke(order)
    }

    /**
     * Lets go of an unpaid online order: kept when it turns out to be paid (then it is the customer's order),
     * otherwise cancelled. False when it could not be cancelled, so a second order is not placed beside it.
     */
    private suspend fun abandonPendingOnline(): Boolean {
        val order = pendingOnline ?: return true
        val status = paymentStatusOrNull(order.id)
        if (status?.isPaid == true) {
            settle(onServerStatus(order, status))
            return false
        }
        return try {
            deps.api.cancelOrder(order.id, CancelBody("Switched payment method"))
            pendingOnline = null
            pendingOnlineKey = null
            clientOrderId = newOrderId()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            deps.notice.value = e.userMessage(deps.prefs.value.language)
            false
        }
    }

    /** 1-tap Slide-to-Reorder direct placement for Your Usual without wiping an unrelated open cart. */
    fun placeExpressUsual(
        lines: List<CartLine>,
        addressId: Int?,
        paymentMethod: String,
        onPlaced: (Order) -> Unit,
    ) {
        if (mutable.value.placing || lines.isEmpty()) return
        val settings = deps.prefs.value
        val storeCode = settings.storeCode ?: return
        val delivery = settings.mode == "DELIVERY"
        if (delivery && addressId == null) {
            deps.notice.value = "checkout.needAddress"
            return
        }
        val body = OrderBody(
            storeCode = storeCode,
            fulfillmentType = settings.mode,
            items = toOrderLines(lines),
            clientOrderId = newOrderId(),
            paymentMethod = paymentMethod,
            tableNumber = settings.tableNumber.takeIf { settings.mode == "DINE_IN" && Validate.table(it) },
            addressId = addressId.takeIf { delivery },
        )
        mutable.update { it.copy(placing = true) }
        viewModelScope.safely(deps, onError = { e ->
            mutable.update { it.copy(placing = false) }
            deps.notice.value = e.userMessage(deps.prefs.value.language)
        }) {
            val order = deps.api.placeOrder(body).order
            deps.featurePrefs.update { cur ->
                cur.copy(ecoOrdersSaved = if (!body.includeCutlery) cur.ecoOrdersSaved + 1 else cur.ecoOrdersSaved)
            }
            mutable.update { it.copy(placing = false) }
            onPlaced(order)
        }
    }

    /** Adds the cart to an order still inside its grace window. */
    fun addToOrder(orderId: Int, onDone: (Order) -> Unit) {
        val items = toOrderLines(mutable.value.lines).take(10)
        if (items.isEmpty()) return
        viewModelScope.safely(deps) {
            val order = deps.api.addon(orderId, com.sandos.app.data.AddonBody(items)).order
            clear()
            onDone(order)
        }
    }
}
