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
        val body = quoteBody() ?: run {
            mutable.update { it.copy(quote = null, quoting = false, quoteError = null) }
            return
        }
        mutable.update { it.copy(quoting = true, quoteError = null) }
        quoting = viewModelScope.launch {
            delay(quoteDelayMs)
            try {
                val quote = deps.api.quote(body)
                mutable.update { it.copy(quote = quote, quoting = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.update { it.copy(quote = null, quoting = false, quoteError = e.userMessage()) }
                // A rejected flash drop or meal credit must not keep the whole bill from pricing.
                val o = mutable.value.options
                if (e.statusCode() in listOf(404, 409) && (o.flashDropId != null || o.useMealPack)) {
                    deps.notice.value = e.userMessage()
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
        if (mutable.value.placing) return
        val body = orderBody() ?: return
        val someoneElse = mutable.value.options.forSomeoneElse
        mutable.update { it.copy(placing = true) }
        viewModelScope.safely(deps, onError = { e ->
            mutable.update { it.copy(placing = false) }
            deps.notice.value = e.userMessage()
            // Today's Offer ended or changed between the quote and the order: re-price before a retry.
            if (body.claimDailyOfferId != null && e.statusCode() in listOf(409, 422)) requote()
        }) {
            val order = deps.api.placeOrder(body).order
            deps.featurePrefs.update { cur ->
                cur.copy(
                    excludedUsualOrderIds = if (someoneElse) cur.excludedUsualOrderIds + order.id else cur.excludedUsualOrderIds,
                    ecoOrdersSaved = if (!body.includeCutlery) cur.ecoOrdersSaved + 1 else cur.ecoOrdersSaved,
                )
            }
            clear()
            mutable.update { it.copy(placing = false) }
            onPlaced(order)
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
            deps.notice.value = e.userMessage()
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
