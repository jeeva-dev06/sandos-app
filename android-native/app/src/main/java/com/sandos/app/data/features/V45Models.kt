package com.sandos.app.data.features

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * v4.5 wire shapes, field for field as the server's schemas/v45.py sends them (snake_case JSON).
 * Response defaults are only empty / zero / false / null so a missing field never invents a value.
 * Money is a JSON number; dates and datetimes stay ISO strings.
 */

// ---------------------------------------------------------------- rewards
@Serializable
data class ScratchResultResponse(
    val title: String = "",
    @SerialName("title_ta") val titleTa: String = "",
    val code: String = "",
    @SerialName("expires_days") val expiresDays: Int = 0,
)

@Serializable
data class StampCardResponse(
    val stamps: Int = 0,
    val target: Int = 0,
    @SerialName("redeemed_count") val redeemedCount: Int = 0,
)

@Serializable
data class StampClaimResponse(
    val claimed: Boolean = false,
    @SerialName("voucher_code") val voucherCode: String = "",
)

@Serializable
data class BoxQrClaimBody(val code: String)

@Serializable
data class BoxQrClaimResponse(
    val credited: Boolean = false,
    @SerialName("bonus_amount") val bonusAmount: Double = 0.0,
    val code: String = "",
    val message: String = "",
)

@Serializable
data class TableQrResponse(
    @SerialName("store_code") val storeCode: String = "",
    @SerialName("store_name") val storeName: String = "",
    @SerialName("table_number") val tableNumber: String = "",
)

@Serializable
data class CouponDto(
    val code: String = "",
    val source: String = "",
    val title: String = "",
    @SerialName("title_ta") val titleTa: String = "",
    val amount: Double = 0.0,
    @SerialName("min_order_amount") val minOrderAmount: Double = 0.0,
    @SerialName("expires_at") val expiresAt: String = "",
    /** ACTIVE | USED | EXPIRED */
    val status: String = "",
)

@Serializable
data class RewardsHubResponse(
    val stamps: StampCardResponse = StampCardResponse(),
    val coupons: List<CouponDto> = emptyList(),
    @SerialName("eco_orders_count") val ecoOrdersCount: Int = 0,
    @SerialName("eco_orders_to_next") val ecoOrdersToNext: Int = 0,
    @SerialName("eco_bonus_points") val ecoBonusPoints: Int = 0,
    @SerialName("birthday_claimable") val birthdayClaimable: Boolean = false,
)

@Serializable
data class VoucherPurchaseBody(
    val amount: Double,
    @SerialName("recipient_name") val recipientName: String = "",
    val message: String = "",
)

@Serializable
data class VoucherPurchaseResponse(
    val code: String = "",
    val amount: Double = 0.0,
    @SerialName("share_text") val shareText: String = "",
    @SerialName("share_text_ta") val shareTextTa: String = "",
    @SerialName("expires_at") val expiresAt: String = "",
)

@Serializable
data class VoucherRedeemBody(val code: String)

@Serializable
data class VoucherRedeemResponse(
    val redeemed: Boolean = false,
    val amount: Double = 0.0,
    @SerialName("wallet_balance") val walletBalance: Double = 0.0,
)

@Serializable
data class VoucherDto(
    val code: String = "",
    val amount: Double = 0.0,
    @SerialName("recipient_name") val recipientName: String = "",
    val message: String = "",
    val status: String = "",
    @SerialName("expires_at") val expiresAt: String = "",
    @SerialName("redeemed_at") val redeemedAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

// ---------------------------------------------------------------- orders
/** SandosJson encodes defaults, so payment_mode is always sent. */
@Serializable
data class RiderTipBody(
    val amount: Double,
    @SerialName("payment_mode") val paymentMode: String = "WALLET",
)

@Serializable
data class RiderTipResponse(
    val tipped: Boolean = false,
    @SerialName("order_id") val orderId: Int = 0,
    val amount: Double = 0.0,
    @SerialName("rider_name") val riderName: String = "",
    @SerialName("wallet_balance") val walletBalance: Double = 0.0,
)

@Serializable
data class MicroIssueBody(
    /** MISSING | SPILLED | WRONG_ITEM | COLD | OTHER */
    @SerialName("issue_type") val issueType: String,
    /** "Whole order" or the exact dish name on the order. */
    @SerialName("affected_item_name") val affectedItemName: String,
    val description: String = "",
)

@Serializable
data class MicroIssueResponse(
    /** false: the credit limit is used up, so the branch reviews the ticket instead. */
    val credited: Boolean = false,
    val amount: Double = 0.0,
    @SerialName("ticket_id") val ticketId: Int = 0,
    @SerialName("wallet_balance") val walletBalance: Double = 0.0,
    val message: String = "",
)

@Serializable
data class SettlementBody(
    @SerialName("participant_name") val participantName: String,
    val paid: Boolean,
)

@Serializable
data class SettlementRow(
    @SerialName("participant_name") val participantName: String = "",
    @SerialName("is_host") val isHost: Boolean = false,
    val total: Double = 0.0,
    val paid: Boolean = false,
    @SerialName("marked_paid_at") val markedPaidAt: String? = null,
)

@Serializable
data class SettlementResponse(
    @SerialName("order_id") val orderId: Int = 0,
    @SerialName("grand_total") val grandTotal: Double = 0.0,
    val collected: Double = 0.0,
    val pending: Double = 0.0,
    val participants: List<SettlementRow> = emptyList(),
)

@Serializable
data class TabOpenBody(
    @SerialName("store_code") val storeCode: String,
    @SerialName("table_number") val tableNumber: String,
)

@Serializable
data class TabRoundBody(@SerialName("order_id") val orderId: Int)

@Serializable
data class TabRound(
    @SerialName("round_no") val roundNo: Int = 0,
    @SerialName("order_id") val orderId: Int = 0,
    @SerialName("token_number") val tokenNumber: String = "",
    @SerialName("grand_total") val grandTotal: Double = 0.0,
    @SerialName("payment_status") val paymentStatus: String = "",
)

@Serializable
data class DineInTab(
    val id: Int = 0,
    @SerialName("store_code") val storeCode: String = "",
    @SerialName("table_number") val tableNumber: String = "",
    /** OPEN | SETTLED */
    val status: String = "",
    val rounds: List<TabRound> = emptyList(),
    @SerialName("taxable_amount") val taxableAmount: Double = 0.0,
    val cgst: Double = 0.0,
    val sgst: Double = 0.0,
    @SerialName("grand_total") val grandTotal: Double = 0.0,
    @SerialName("amount_due") val amountDue: Double = 0.0,
    @SerialName("settled_at") val settledAt: String? = null,
)

@Serializable
data class SettleTabResponse(
    val settled: Boolean = false,
    @SerialName("order_id") val orderId: Int = 0,
    val message: String = "",
)

// ---------------------------------------------------------------- lunch plan
@Serializable
data class LunchSubscriptionBody(
    val enabled: Boolean,
    /** "12:00 PM" | "12:30 PM" | "1:00 PM" | "1:30 PM" */
    @SerialName("slot_label") val slotLabel: String,
    @SerialName("dish_id") val dishId: Int? = null,
    @SerialName("dish_name") val dishName: String = "",
    /** Home | Work | Other */
    @SerialName("address_label") val addressLabel: String = "Work",
    @SerialName("skipped_iso_date") val skippedIsoDate: String? = null,
    @SerialName("store_code") val storeCode: String? = null,
)

@Serializable
data class LunchSubscriptionResponse(
    val synced: Boolean = false,
    val status: String = "",
)

@Serializable
data class LunchDayBody(val day: String)

@Serializable
data class LunchSwapBody(
    val day: String,
    @SerialName("menu_item_id") val menuItemId: Int,
)

@Serializable
data class LunchPlanResponse(
    val status: String = "",
    @SerialName("slot_label") val slotLabel: String = "",
    @SerialName("dish_id") val dishId: Int? = null,
    @SerialName("dish_name") val dishName: String = "",
    @SerialName("address_label") val addressLabel: String = "",
    @SerialName("cutoff_hour_ist") val cutoffHourIst: Int = 0,
    @SerialName("next_lunch_on") val nextLunchOn: String? = null,
    @SerialName("skip_date") val skipDate: String? = null,
    @SerialName("swap_date") val swapDate: String? = null,
    @SerialName("swap_menu_item_id") val swapMenuItemId: Int? = null,
    @SerialName("swap_dish_name") val swapDishName: String? = null,
)

// ---------------------------------------------------------------- bulk catering
@Serializable
data class CateringLine(
    @SerialName("menu_item_id") val menuItemId: Int,
    val quantity: Int,
)

@Serializable
data class CateringQuoteBody(
    @SerialName("store_code") val storeCode: String,
    val headcount: Int,
    val items: List<CateringLine>,
)

@Serializable
data class CateringRequestBody(
    @SerialName("store_code") val storeCode: String,
    val headcount: Int,
    val items: List<CateringLine>,
    @SerialName("event_date") val eventDate: String,
    /** BREAKFAST | LUNCH | HIGH_TEA | DINNER */
    @SerialName("event_slot") val eventSlot: String,
    @SerialName("company_name") val companyName: String = "",
    val gstin: String? = null,
    val note: String = "",
)

@Serializable
data class CateringLineOut(
    @SerialName("menu_item_id") val menuItemId: Int = 0,
    val name: String = "",
    val quantity: Int = 0,
    @SerialName("unit_price") val unitPrice: Double = 0.0,
    @SerialName("line_total") val lineTotal: Double = 0.0,
)

@Serializable
data class CateringQuoteResponse(
    val headcount: Int = 0,
    @SerialName("discount_percent") val discountPercent: Int = 0,
    val items: List<CateringLineOut> = emptyList(),
    val subtotal: Double = 0.0,
    @SerialName("discount_amount") val discountAmount: Double = 0.0,
    @SerialName("gst_amount") val gstAmount: Double = 0.0,
    @SerialName("estimated_total") val estimatedTotal: Double = 0.0,
)

@Serializable
data class CateringRequestResponse(
    val id: Int = 0,
    /** NEW | CONFIRMED | COMPLETED | CANCELLED */
    val status: String = "",
    val headcount: Int = 0,
    @SerialName("discount_percent") val discountPercent: Int = 0,
    val items: List<CateringLineOut> = emptyList(),
    val subtotal: Double = 0.0,
    @SerialName("discount_amount") val discountAmount: Double = 0.0,
    @SerialName("gst_amount") val gstAmount: Double = 0.0,
    @SerialName("estimated_total") val estimatedTotal: Double = 0.0,
    @SerialName("event_date") val eventDate: String = "",
    @SerialName("event_slot") val eventSlot: String = "",
    @SerialName("company_name") val companyName: String? = null,
    val gstin: String? = null,
    val note: String = "",
    @SerialName("staff_note") val staffNote: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

// ---------------------------------------------------------------- taste lab
@Serializable
data class TasteLabVoteBody(@SerialName("dish_id") val dishId: String)

@Serializable
data class TasteLabVoteResponse(
    val recorded: Boolean = false,
    val tallies: Map<String, Int> = emptyMap(),
)

@Serializable
data class TasteLabOption(
    val id: String = "",
    val name: String = "",
    @SerialName("name_ta") val nameTa: String = "",
    val votes: Int = 0,
    val percent: Int = 0,
)

@Serializable
data class TasteLabPoll(
    val id: Int = 0,
    val question: String = "",
    @SerialName("question_ta") val questionTa: String = "",
    @SerialName("total_votes") val totalVotes: Int = 0,
    @SerialName("my_vote") val myVote: String? = null,
    val options: List<TasteLabOption> = emptyList(),
)

// ---------------------------------------------------------------- public live information
@Serializable
data class HygieneProofResponse(
    @SerialName("fssai_license") val fssaiLicense: String = "",
    @SerialName("sanitized_at_ist") val sanitizedAtIst: String = "",
    @SerialName("oil_changed_at_ist") val oilChangedAtIst: String = "",
    @SerialName("shift_chef") val shiftChef: String = "",
    @SerialName("hygiene_score") val hygieneScore: Int = 0,
)

@Serializable
data class HappyHourInfo(
    val enabled: Boolean = false,
    @SerialName("live_now") val liveNow: Boolean = false,
    @SerialName("start_hour") val startHour: Int? = null,
    @SerialName("end_hour") val endHour: Int? = null,
    @SerialName("discount_percent") val discountPercent: Int = 0,
    @SerialName("max_discount") val maxDiscount: Double? = null,
    @SerialName("offer_code") val offerCode: String = "",
)

@Serializable
data class NightOwlBox(
    val id: Int = 0,
    val title: String = "",
    @SerialName("title_ta") val titleTa: String = "",
    val price: Double = 0.0,
    @SerialName("discount_percent") val discountPercent: Int = 0,
    @SerialName("final_price") val finalPrice: Double = 0.0,
    val quantity: Int = 0,
    @SerialName("start_hour") val startHour: Int = 0,
    @SerialName("end_hour") val endHour: Int = 0,
    @SerialName("is_active") val isActive: Boolean = false,
    @SerialName("live_now") val liveNow: Boolean = false,
)

@Serializable
data class RainInfo(
    val active: Boolean = false,
    /** Always 0: Sandos never adds a rain surcharge. */
    @SerialName("surge_amount") val surgeAmount: Int = 0,
    @SerialName("banner_message") val bannerMessage: String = "",
)

@Serializable
data class StoreLiveResponse(
    @SerialName("store_code") val storeCode: String = "",
    val rain: RainInfo = RainInfo(),
    @SerialName("happy_hour") val happyHour: HappyHourInfo = HappyHourInfo(),
    @SerialName("night_owl_boxes") val nightOwlBoxes: List<NightOwlBox> = emptyList(),
)
