@file:OptIn(ExperimentalSerializationApi::class)

package com.sandos.app.data.features

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Optional future v4.5 API contracts with safe defaults and clean 404/405 client fallback. */
@Serializable
data class ScratchResultResponse(
    val title: String = "",
    @SerialName("title_ta") val titleTa: String = "",
    val code: String = "",
    @SerialName("expires_days") val expiresDays: Int = 7,
)

@Serializable
data class StampCardResponse(
    val stamps: Int = 0,
    val target: Int = 5,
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
    @SerialName("bonus_amount") val bonusAmount: Double = 50.0,
    val code: String = "",
    val message: String = "",
)

@Serializable
data class TasteLabVoteBody(@SerialName("dish_id") val dishId: String)

@Serializable
data class TasteLabVoteResponse(
    val recorded: Boolean = true,
    val tallies: Map<String, Int> = emptyMap(),
)

@Serializable
data class RiderTipBody(val amount: Double)

// Milestone 4 optional v4.5 endpoints
@Serializable
data class LunchSubscriptionBody(
    val enabled: Boolean,
    @SerialName("slot_label") val slotLabel: String,
    @SerialName("dish_id") val dishId: Int? = null,
    @SerialName("dish_name") val dishName: String = "",
    @SerialName("address_label") val addressLabel: String = "Work",
    @SerialName("skipped_iso_date") val skippedIsoDate: String? = null,
)

@Serializable
data class LunchSubscriptionResponse(
    val synced: Boolean = true,
    val status: String = "ACTIVE",
)

@Serializable
data class SettleTabResponse(
    val settled: Boolean = true,
    @SerialName("order_id") val orderId: Int = 0,
    val message: String = "",
)

@Serializable
data class HygieneProofResponse(
    @SerialName("fssai_license") val fssaiLicense: String = "",
    @SerialName("sanitized_at_ist") val sanitizedAtIst: String = "",
    @SerialName("oil_changed_at_ist") val oilChangedAtIst: String = "",
    @SerialName("shift_chef") val shiftChef: String = "",
    @SerialName("hygiene_score") val hygieneScore: Int = 99,
)

@Serializable
data class VoucherPurchaseBody(
    val amount: Double,
    @SerialName("recipient_name") val recipientName: String,
    val message: String = "",
)

@Serializable
data class VoucherPurchaseResponse(
    val code: String = "",
    val amount: Double = 0.0,
)

@Serializable
data class VoucherRedeemBody(val code: String)

@Serializable
data class VoucherRedeemResponse(
    val redeemed: Boolean = true,
    val amount: Double = 0.0,
    @SerialName("wallet_balance") val walletBalance: Double? = null,
)

