@file:OptIn(ExperimentalSerializationApi::class)

package com.sandos.app.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/*
 * v2.2 wire models, matching backend v4.3 (`app/schemas/v43.py`): response keys are snake_case and
 * money is a number in rupees. Every field has a default, so a v4.2 backend that omits one simply
 * hides the feature; domain/V22.kt falls back to the v4.2 fields where they exist.
 *
 * Dish references carry both `menu_item_id` (database id) and `sku`. The app catalog's `MenuItem.id`
 * is the database id, and order lines send it (the backend accepts it as well as the sku), so
 * [dishId] is what the app matches on and sends.
 */

/** The app catalog id of a dish reference: the database id, or a numeric sku if the id is missing. */
internal fun dishId(sku: String, menuItemId: Int): Int = menuItemId.takeIf { it > 0 } ?: sku.trim().toIntOrNull() ?: 0

// ---------------------------------------------------------------- kitchen pulse
/** `kitchen_pulse` on each `/stores` row and on `/catalog`. */
@Serializable
data class KitchenPulse(
    @SerialName("active_orders_count") val activeOrdersCount: Int = 0,
    @SerialName("estimated_prep_mins") val estimatedPrepMins: Int = 0,
    /** LOW | MODERATE | BUSY */
    @SerialName("load_level") val loadLevel: String = "LOW",
    /** "3 orders on the grill · ~18 min" */
    @SerialName("status_label") val statusLabel: String = "",
    @SerialName("status_label_ta") val statusLabelTa: String = "",
)

// ---------------------------------------------------------------- voice ordering
/** `POST /app/voice-parse`. The server caps the transcript at 500 characters. */
@Serializable
data class VoiceParseBody(
    val transcript: String,
    val storeCode: String? = null,
)

@Serializable
data class VoiceItem(
    @SerialName("menu_item_id") val menuItemId: Int = 0,
    val sku: String = "",
    val name: String = "",
    @SerialName("name_ta") val nameTa: String = "",
    @SerialName("image_url") val imageUrl: String = "",
    @SerialName("unit_price") val unitPrice: Double = 0.0,
    val quantity: Int = 1,
    /** MILD | MEDIUM | SPICY, or null when the phrase named no spice. */
    @SerialName("spice_level") val spiceLevel: String? = null,
    /** KOT note ("" when none): sent as the line's `modifiers.kitchenNote`. */
    val notes: String = "",
    /** 0..1 */
    val confidence: Double = 1.0,
) {
    val dishId: Int get() = dishId(sku, menuItemId)
}

@Serializable
data class VoiceSoldOut(
    @SerialName("menu_item_id") val menuItemId: Int = 0,
    val name: String = "",
    val phrase: String = "",
)

@Serializable
data class VoiceParseResult(
    val items: List<VoiceItem> = emptyList(),
    @SerialName("unmatched_phrases") val unmatchedPhrases: List<String> = emptyList(),
    @SerialName("sold_out") val soldOut: List<VoiceSoldOut> = emptyList(),
    @SerialName("raw_transcript") val rawTranscript: String = "",
)

// ---------------------------------------------------------------- personalization
@Serializable
data class UsualDish(
    @SerialName("menu_item_id") val menuItemId: Int = 0,
    val sku: String = "",
    val name: String = "",
    @SerialName("name_ta") val nameTa: String = "",
    @SerialName("image_url") val imageUrl: String = "",
    @SerialName("unit_price") val unitPrice: Double = 0.0,
    val quantity: Int = 1,
) {
    val dishId: Int get() = dishId(sku, menuItemId)
}

/** `your_usual`: the basket this customer orders most often. */
@Serializable
data class YourUsual(
    @SerialName("order_id") val orderId: Int = 0,
    /** "Your usual: 2 × Chicken Parotta Sando + Loaded Fries" */
    val label: String = "",
    val items: List<UsualDish> = emptyList(),
    /** Today's menu prices × quantities, before fees and offers. */
    @SerialName("total_price") val totalPrice: Double = 0.0,
    /** Completed orders with exactly this basket. */
    @SerialName("order_count") val orderCount: Int = 0,
)

/** `GET /app/personalization?store_id=`. */
@Serializable
data class Personalization(
    @SerialName("your_usual") val yourUsual: YourUsual? = null,
    @SerialName("lifetime_direct_savings") val lifetimeDirectSavings: Double = 0.0,
)

// ---------------------------------------------------------------- smart pairings
/** `POST /app/pairings`. */
@Serializable
data class PairingsBody(
    val storeCode: String? = null,
    val storeId: Int? = null,
    val cartItemIds: List<Int> = emptyList(),
)

@Serializable
data class Pairing(
    @SerialName("menu_item_id") val menuItemId: Int = 0,
    val sku: String = "",
    val name: String = "",
    @SerialName("name_ta") val nameTa: String = "",
    @SerialName("image_url") val imageUrl: String = "",
    @SerialName("unit_price") val unitPrice: Double = 0.0,
    /** "Most paired with Chicken Loaded Fries" */
    val reason: String = "",
) {
    val dishId: Int get() = dishId(sku, menuItemId)
}

/** At most three. */
@Serializable
data class PairingsResponse(val pairings: List<Pairing> = emptyList())

// ---------------------------------------------------------------- direct savings
/** `direct_savings` on `/quote` and `/orders`; [totalSaved] equals the v4.2 `directSavingsVsAggregator`. */
@Serializable
data class DirectSavings(
    @SerialName("platform_fee_saved") val platformFeeSaved: Double = 0.0,
    @SerialName("menu_markup_saved") val menuMarkupSaved: Double = 0.0,
    @SerialName("delivery_markup_saved") val deliveryMarkupSaved: Double = 0.0,
    @SerialName("total_saved") val totalSaved: Double = 0.0,
)

// ---------------------------------------------------------------- group UPI split
@Serializable
data class SplitLine(
    val name: String = "",
    val quantity: Int = 1,
    @SerialName("line_total") val lineTotal: Double = 0.0,
)

/** One participant's share: items_total + tax_share + fee_share - discount_share = total. */
@Serializable
data class SplitPart(
    @SerialName("participant_name") val participantName: String = "",
    /** Masked ("98•••••210"), never the full number. */
    @SerialName("participant_phone") val participantPhone: String? = null,
    @SerialName("is_host") val isHost: Boolean = false,
    val items: List<SplitLine> = emptyList(),
    @SerialName("items_total") val itemsTotal: Double = 0.0,
    @SerialName("tax_share") val taxShare: Double = 0.0,
    /** Delivery + packaging. */
    @SerialName("fee_share") val feeShare: Double = 0.0,
    /** Offer, loyalty, flash and meal-pack discounts (>= 0). */
    @SerialName("discount_share") val discountShare: Double = 0.0,
    val total: Double = 0.0,
    /** Null for the host. */
    @SerialName("upi_deep_link") val upiDeepLink: String? = null,
    @SerialName("whatsapp_text") val whatsappText: String = "",
)

/** `GET /app/group/{code}/split` and `GET /app/orders/{id}/split`; shares always add up to [grandTotal]. */
@Serializable
data class GroupSplit(
    val code: String? = null,
    @SerialName("order_id") val orderId: Int? = null,
    @SerialName("token_number") val tokenNumber: String? = null,
    @SerialName("grand_total") val grandTotal: Double = 0.0,
    @SerialName("payee_vpa") val payeeVpa: String? = null,
    @SerialName("payee_name") val payeeName: String = "",
    @SerialName("is_paid") @JsonNames("isPaid") val isPaid: Boolean = false,
    @SerialName("payment_status") @JsonNames("paymentStatus") val paymentStatus: String = "UNPAID",
    val shares: List<SplitPart> = emptyList(),
)

// ---------------------------------------------------------------- order line modifiers
/** The parts of a kiosk line's `modifiers` the app sends (voice orders: spice and a KOT note). */
@Serializable
data class LineModifiersInput(
    val spiceLevel: String? = null,
    val kitchenNote: String? = null,
)
