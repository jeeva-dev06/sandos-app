package com.sandos.app.domain.features

import com.sandos.app.BrandConfig
import com.sandos.app.data.Order
import com.sandos.app.data.features.PaymentStatus
import com.sandos.app.data.features.PaymentsConfig
import com.sandos.app.data.features.RazorpayOrder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

// ---------------------------------------------------------------- methods

/** Online methods as the backend stores them on an app order: chosen as ONLINE_UPI, settled as UPI or card. */
val ONLINE_METHODS = setOf("ONLINE_UPI", "ONLINE_CARD")

fun isOnlineMethod(method: String?): Boolean = method?.uppercase() in ONLINE_METHODS

/** Methods paid at the door or counter: what 1-tap reorder may use, as it never opens a payment sheet. */
fun offlinePaymentMethods(methods: List<String>): List<String> = methods.filterNot(::isOnlineMethod)

/** The `pay.*` label for any stored method, including ONLINE_CARD and WALLET which are never offered as choices. */
fun paymentMethodLabelKey(method: String?): String = when (method?.uppercase()) {
    "ONLINE_UPI", "UPI" -> "pay.ONLINE_UPI"
    "ONLINE_CARD", "CARD" -> "pay.ONLINE_CARD"
    "COD" -> "pay.COD"
    "PAY_AT_PICKUP" -> "pay.PAY_AT_PICKUP"
    "WALLET" -> "pay.WALLET"
    else -> "pay.other"
}

/** The subtle "Test mode" badge: only when online payment is on and the server uses a Razorpay test key. */
fun showTestModeBadge(config: PaymentsConfig?): Boolean = config?.razorpayEnabled == true && config.mode.equals("test", ignoreCase = true)

/** Online payment can be offered only when the server has Razorpay set up. Unknown (still loading) counts as on. */
fun onlinePaymentAvailable(config: PaymentsConfig?): Boolean = config?.razorpayEnabled ?: true

/** An order needs the payment sheet unless the wallet (or anything else) already settled it. */
fun needsGateway(order: Order): Boolean =
    isOnlineMethod(order.paymentMethod) && !order.paymentStatus.equals("PAID", ignoreCase = true)

// ---------------------------------------------------------------- Razorpay Checkout options

const val RAZORPAY_THEME_COLOR = "#FF5722"

/**
 * The options handed to Razorpay Checkout: the amount, currency and key come from the server's
 * create-order reply (never from the app's own sums), UPI is listed first, and the sheet uses Ember.
 */
fun razorpayCheckoutOptions(
    rzp: RazorpayOrder,
    order: Order,
    description: String,
    merchantName: String = BrandConfig.BRAND_NAME,
): JsonObject = buildJsonObject {
    put("key", rzp.keyId)
    put("amount", rzp.amountPaise)
    put("currency", rzp.currency.ifBlank { "INR" })
    put("order_id", rzp.razorpayOrderId)
    put("name", merchantName)
    put("description", description)
    putJsonObject("prefill") {
        rzp.prefill.name?.takeIf { it.isNotBlank() }?.let { put("name", it) }
        rzp.prefill.contact?.takeIf { it.isNotBlank() }?.let { put("contact", it) }
        put("method", "upi")
    }
    putJsonObject("theme") { put("color", RAZORPAY_THEME_COLOR) }
    putJsonObject("notes") { put("sandos_order_id", order.id.toString()) }
    putJsonObject("retry") {
        put("enabled", true)
        put("max_count", 2)
    }
    put("send_sms_hash", true)
    putJsonObject("config") {
        putJsonObject("display") {
            putJsonObject("blocks") {
                putJsonObject("upi") {
                    put("name", "UPI")
                    putJsonArray("instruments") { addJsonObject { put("method", "upi") } }
                }
            }
            putJsonArray("sequence") { add("block.upi") }
            putJsonObject("preferences") { put("show_default_blocks", true) }
        }
    }
}

// ---------------------------------------------------------------- the checkout state machine

/** What Checkout handed back, free of the Razorpay SDK so the flow can be tested on the JVM. */
sealed interface GatewayResult {
    data class Success(val paymentId: String, val razorpayOrderId: String?, val signature: String?) : GatewayResult
    data object Cancelled : GatewayResult
    data class Failed(val code: Int, val description: String?) : GatewayResult
}

enum class PayInterrupt(val messageKey: String) {
    /** The customer closed the sheet or backed out of the UPI app. */
    CANCELLED("razorpay.cancelled"),
    /** Razorpay or the bank declined, or the network dropped. */
    FAILED("razorpay.failed"),
    /** The payment could not be confirmed with the server; it may still settle. */
    UNVERIFIED("razorpay.unverified"),
    /** Creating the order or the payment attempt failed before the sheet opened. */
    NOT_STARTED("razorpay.notStarted"),
    /** No usable sign-in (a guest, or a session the server ended): sign in with OTP, then UPI carries on. */
    SIGN_IN("razorpay.signInNeeded"),
}

/**
 * What a failed payment call means for the customer. A 401 is never shown as a raw "Not authenticated":
 * it asks for a sign-in instead, after which checkout continues with the cart as it was.
 */
fun interruptFor(httpStatus: Int?, otherwise: PayInterrupt): PayInterrupt =
    if (httpStatus == 401) PayInterrupt.SIGN_IN else otherwise

/** UPI needs a signed-in customer: the server ties the Razorpay order to the customer's own token. */
fun canStartOnlinePayment(signedIn: Boolean, hasAccessToken: Boolean): Boolean = signedIn && hasAccessToken

/**
 * Online checkout, step by step. The cart is cleared only in [Paid]: every other ending keeps it, so the
 * customer can retry or switch to cash without building the order again.
 */
sealed interface PayStep {
    data object Idle : PayStep
    data object PlacingOrder : PayStep
    data class CreatingAttempt(val order: Order) : PayStep
    /** The sheet should open (once): [opened] is set when it has been handed to Razorpay. */
    data class AwaitingGateway(val order: Order, val rzp: RazorpayOrder, val opened: Boolean = false) : PayStep
    data class Verifying(val order: Order, val rzp: RazorpayOrder) : PayStep
    data class Paid(val order: Order, val method: String) : PayStep
    data class Interrupted(val order: Order?, val reason: PayInterrupt, val detail: String? = null) : PayStep
}

val PayStep.busy: Boolean
    get() = this is PayStep.PlacingOrder || this is PayStep.CreatingAttempt || this is PayStep.AwaitingGateway || this is PayStep.Verifying

/** The order an interrupted or in-flight payment belongs to, if one was placed. */
val PayStep.pendingOrder: Order?
    get() = when (this) {
        is PayStep.CreatingAttempt -> order
        is PayStep.AwaitingGateway -> order
        is PayStep.Verifying -> order
        is PayStep.Interrupted -> order
        else -> null
    }

/** The sheet's answer applied to the step that opened it; anything else is a stale callback and is ignored. */
fun onGatewayResult(step: PayStep, result: GatewayResult): PayStep {
    val waiting = step as? PayStep.AwaitingGateway ?: return step
    return when (result) {
        is GatewayResult.Success ->
            if (result.signature.isNullOrBlank() || (result.razorpayOrderId != null && result.razorpayOrderId != waiting.rzp.razorpayOrderId)) {
                PayStep.Interrupted(waiting.order, PayInterrupt.UNVERIFIED)
            } else {
                PayStep.Verifying(waiting.order, waiting.rzp)
            }
        GatewayResult.Cancelled -> PayStep.Interrupted(waiting.order, PayInterrupt.CANCELLED)
        is GatewayResult.Failed -> PayStep.Interrupted(waiting.order, PayInterrupt.FAILED, result.description?.take(160))
    }
}

/** The server's verdict: paid moves on to the tracker, anything else keeps the cart for a retry. */
fun onServerStatus(order: Order, status: PaymentStatus): PayStep =
    if (status.isPaid) {
        val method = status.paymentMethod.takeIf(::isOnlineMethod) ?: order.paymentMethod ?: "ONLINE_UPI"
        PayStep.Paid(order.copy(paymentStatus = "PAID", paymentMethod = method), method)
    } else {
        PayStep.Interrupted(order, PayInterrupt.UNVERIFIED)
    }

/** Order description on the sheet: the kitchen token when there is one. */
fun razorpayDescription(order: Order): String =
    order.tokenNumber.takeIf { it.isNotBlank() }?.let { "Order $it" } ?: "Order #${order.id}"

// ---------------------------------------------------------------- Razorpay SDK callbacks, without the SDK

/** `com.razorpay.Checkout.PAYMENT_CANCELED` in checkout 1.6.40. */
const val RAZORPAY_PAYMENT_CANCELED = 0

/** `com.razorpay.Checkout.NETWORK_ERROR` in checkout 1.6.40. */
const val RAZORPAY_NETWORK_ERROR = 2

/** `onPaymentError(code, response, data)` as a [GatewayResult]; the response is Razorpay's error JSON. */
fun gatewayErrorResult(code: Int, response: String?): GatewayResult {
    if (code == RAZORPAY_PAYMENT_CANCELED) return GatewayResult.Cancelled
    val description = try {
        val root = response?.let { kotlinx.serialization.json.Json.parseToJsonElement(it) } as? JsonObject
        val error = root?.get("error") as? JsonObject
        (error?.get("description") as? kotlinx.serialization.json.JsonPrimitive)?.content
    } catch (_: IllegalArgumentException) {
        null
    } ?: response?.takeIf { it.isNotBlank() && !it.trimStart().startsWith("{") }
    return GatewayResult.Failed(code, description)
}

/** The tracker's payment line: ("tracker.paidVia" | "tracker.payDue", method label key), or null without a method. */
fun paymentSummary(order: Order): Pair<String, String>? {
    val method = order.paymentMethod?.takeIf { it.isNotBlank() } ?: return null
    val paid = order.paymentStatus.equals("PAID", ignoreCase = true)
    return (if (paid) "tracker.paidVia" else "tracker.payDue") to paymentMethodLabelKey(method)
}
