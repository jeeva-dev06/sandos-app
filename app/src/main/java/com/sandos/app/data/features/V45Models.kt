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
