package com.sandos.app.data.features

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Map proxy and Razorpay checkout (backend `app/routers/maps.py`, `app/routers/razorpay.py`).
// Field names are the backend's own snake_case; no request carries an amount: the server reads it from the order.

// ---------------------------------------------------------------- maps

/** `GET /api/v1/maps/config`. */
@Serializable
data class MapsConfig(
    val provider: String = "osrm",
    @SerialName("places_enabled") val placesEnabled: Boolean = false,
    @SerialName("traffic_mode") val trafficMode: String = "essentials",
    @SerialName("daily_cap_reached") val dailyCapReached: Boolean = false,
)

/** A point the server accepts: within range and never (0, 0), which is what a phone without a fix sends. */
@Serializable data class MapsPoint(val lat: Double, val lng: Double)

/** `POST /api/v1/maps/route` body. */
@Serializable data class RouteBody(val origin: MapsPoint, val destination: MapsPoint)

/** `POST /api/v1/maps/route`: always answers (Google, then OSRM, then a straight line). */
@Serializable
data class MapsRoute(
    @SerialName("encoded_polyline") val encodedPolyline: String = "",
    @SerialName("distance_meters") val distanceMeters: Int = 0,
    @SerialName("duration_seconds") val durationSeconds: Int = 0,
    @SerialName("eta_minutes") val etaMinutes: Int = 0,
    /** google, osrm or haversine (a straight line). */
    val provider: String = "",
    val cached: Boolean = false,
)

@Serializable
data class MapsAddressComponent(
    @SerialName("long_name") val longName: String? = null,
    @SerialName("short_name") val shortName: String? = null,
    val types: List<String>? = null,
)

/** `GET /api/v1/maps/geocode`, `GET /api/v1/maps/reverse-geocode` and `GET /api/v1/maps/places/{place_id}`. */
@Serializable
data class MapsPlace(
    @SerialName("place_id") val placeId: String = "",
    @SerialName("formatted_address") val formattedAddress: String = "",
    val lat: Double,
    val lng: Double,
    @SerialName("address_components") val addressComponents: List<MapsAddressComponent> = emptyList(),
    val provider: String = "",
    val cached: Boolean = false,
)

/** `POST /api/v1/maps/places/autocomplete` body; the token ties one search session's calls into one bill. */
@Serializable
data class AutocompleteBody(
    val input: String,
    @SerialName("session_token") val sessionToken: String? = null,
)

@Serializable
data class PlaceSuggestion(
    @SerialName("place_id") val placeId: String,
    val text: String = "",
    @SerialName("main_text") val mainText: String = "",
    @SerialName("secondary_text") val secondaryText: String = "",
)

@Serializable data class AutocompleteResponse(val suggestions: List<PlaceSuggestion> = emptyList())

// ---------------------------------------------------------------- payments

/** `GET /api/v1/payments/config`. */
@Serializable
data class PaymentsConfig(
    @SerialName("razorpay_enabled") val razorpayEnabled: Boolean = false,
    @SerialName("key_id") val keyId: String? = null,
    /** test or live. */
    val mode: String = "live",
)

/** `POST /api/v1/payments/razorpay/create-order` body. */
@Serializable data class PayOrderBody(@SerialName("order_id") val orderId: Int)

@Serializable data class RazorpayPrefill(val name: String? = null, val contact: String? = null)

/** `POST /api/v1/payments/razorpay/create-order`: a second tap gets the same open attempt back. */
@Serializable
data class RazorpayOrder(
    @SerialName("razorpay_order_id") val razorpayOrderId: String,
    @SerialName("amount_paise") val amountPaise: Long,
    val currency: String = "INR",
    @SerialName("key_id") val keyId: String = "",
    @SerialName("order_id") val orderId: Int,
    val mode: String = "live",
    val prefill: RazorpayPrefill = RazorpayPrefill(),
)

/** `POST /api/v1/payments/razorpay/verify` body: what Checkout hands back on success. */
@Serializable
data class VerifyPaymentBody(
    @SerialName("order_id") val orderId: Int,
    @SerialName("razorpay_order_id") val razorpayOrderId: String,
    @SerialName("razorpay_payment_id") val razorpayPaymentId: String,
    @SerialName("razorpay_signature") val razorpaySignature: String,
)

/** Reply of verify and of `GET /api/v1/payments/razorpay/status/{order_id}`. */
@Serializable
data class PaymentStatus(
    @SerialName("order_id") val orderId: Int,
    @SerialName("payment_status") val paymentStatus: String = "UNPAID",
    @SerialName("is_paid") val isPaid: Boolean = false,
    /** ONLINE_UPI or ONLINE_CARD once paid online; the order's own method before that. */
    @SerialName("payment_method") val paymentMethod: String = "",
    @SerialName("amount_due_paise") val amountDuePaise: Long = 0,
    @SerialName("cod_amount_due") val codAmountDue: Double = 0.0,
    @SerialName("razorpay_payment_id") val razorpayPaymentId: String? = null,
    @SerialName("refund_due") val refundDue: Boolean = false,
)
