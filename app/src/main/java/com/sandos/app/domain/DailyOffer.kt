package com.sandos.app.domain

import com.sandos.app.data.DailyOfferProgress
import com.sandos.app.data.Quote
import com.sandos.app.data.RewardItem
import com.sandos.app.data.SandosJson
import com.sandos.app.data.TodaysOffer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

const val FREE_ITEM_THRESHOLD = "FREE_ITEM_THRESHOLD"

/** A freebie offer with a dish to hand out. An ANNOUNCEMENT, or a reward the branch cannot sell, is not one. */
val TodaysOffer.isFreebie: Boolean get() = offerType == FREE_ITEM_THRESHOLD && rewardItem != null

/**
 * Where the customer stands against the threshold.
 * IDLE: empty cart. LOCKED: below the minimum. UNLOCKED: earned but declined. CLAIMED: in the order at ₹0.
 */
enum class FreebieStage { IDLE, LOCKED, UNLOCKED, CLAIMED }

data class FreebieView(
    val offerId: Int,
    val reward: RewardItem,
    val minOrder: Double,
    val subtotal: Double,
    val remaining: Double,
    /** 0..1 towards the minimum. */
    val ratio: Float,
    val stage: FreebieStage,
) {
    val isUnlocked: Boolean get() = stage == FreebieStage.UNLOCKED || stage == FreebieStage.CLAIMED
}

private fun stageOf(subtotal: Double, unlocked: Boolean, claimed: Boolean) = when {
    subtotal <= 0 -> FreebieStage.IDLE
    !unlocked -> FreebieStage.LOCKED
    claimed -> FreebieStage.CLAIMED
    else -> FreebieStage.UNLOCKED
}

/** 0..1; a ₹0 minimum is reached as soon as anything is in the cart. */
fun thresholdRatio(subtotal: Double, minimum: Double): Float =
    if (minimum <= 0) (if (subtotal > 0) 1f else 0f) else (subtotal / minimum).toFloat().coerceIn(0f, 1f)

/** What is still needed to reach [minimum], never negative, rounded to paise. */
fun amountToUnlock(subtotal: Double, minimum: Double): Double = money((minimum - subtotal).coerceAtLeast(0.0))

/**
 * The offer as the customer sees it right now. [server] (a quote's `daily_offer_progress`) wins when given:
 * the threshold is checked against the server's own subtotal. Without it, [subtotal] is the cart preview
 * and the freebie counts as claimed once earned unless the customer declined it ([wantsClaim]).
 * Null = nothing to show.
 */
fun freebieView(offer: TodaysOffer?, subtotal: Double, wantsClaim: Boolean, server: DailyOfferProgress? = null): FreebieView? {
    if (server != null) {
        val reward = server.rewardItem ?: offer?.rewardItem?.takeIf { offer.id == server.offerId } ?: return null
        val minimum = server.minOrderAmount
        val current = server.currentSubtotal
        return FreebieView(
            offerId = server.offerId,
            reward = reward,
            minOrder = minimum,
            subtotal = current,
            remaining = money(server.remainingAmount.coerceAtLeast(0.0)),
            ratio = server.progressRatio.toFloat().coerceIn(0f, 1f),
            stage = stageOf(current, server.isUnlocked, server.isClaimed),
        )
    }
    if (offer == null || !offer.isFreebie) return null
    val minimum = offer.minOrderAmount
    val unlocked = subtotal > 0 && subtotal >= minimum
    return FreebieView(
        offerId = offer.id,
        reward = offer.rewardItem!!,
        minOrder = minimum,
        subtotal = subtotal,
        remaining = amountToUnlock(subtotal, minimum),
        ratio = thresholdRatio(subtotal, minimum),
        stage = stageOf(subtotal, unlocked, unlocked && wantsClaim),
    )
}

/**
 * The cart screen trusts the latest quote: once one is in, a missing `daily_offer_progress` means the
 * server no longer runs a freebie for this branch, so the card goes away. Before the first quote the
 * catalog's offer and the preview subtotal stand in.
 */
fun cartFreebie(offer: TodaysOffer?, quote: Quote?, previewSubtotal: Double, wantsClaim: Boolean): FreebieView? =
    if (quote != null) {
        quote.dailyOfferProgress?.let { freebieView(offer, previewSubtotal, wantsClaim, it) }
    } else {
        freebieView(offer, previewSubtotal, wantsClaim)
    }

/** The id to send on `/quote`: the live freebie offer, unless the customer declined that very offer. */
fun quoteClaimId(offer: TodaysOffer?, declinedOfferId: Int?): Int? =
    offer?.takeIf { it.isFreebie && it.id != declinedOfferId }?.id

/**
 * The id to send on `/orders`. Only an offer the last quote actually priced in is claimed: the server
 * refuses (422/409) a claim it cannot honour, and an unearned claim must never block checkout.
 */
fun orderClaimId(quote: Quote?, declinedOfferId: Int?): Int? {
    val q = quote ?: return null
    val id = q.dailyOfferProgress?.takeIf { it.isClaimed }?.offerId ?: q.freebie?.offerId ?: return null
    return id.takeIf { it != declinedOfferId }
}

/** `/app/todays-offer` may answer `{"todays_offer": {...}}`, `{"todaysOffer": ...}` or the offer itself. */
fun todaysOfferFrom(body: JsonElement): TodaysOffer? {
    val obj = body as? JsonObject ?: return null
    val inner = obj["todays_offer"] ?: obj["todaysOffer"]
    val target = when {
        inner != null -> inner
        "id" in obj -> obj
        else -> return null
    }
    if (target is JsonNull) return null
    return try {
        SandosJson.decodeFromJsonElement(TodaysOffer.serializer(), target)
    } catch (_: IllegalArgumentException) {
        null
    }
}

// ---------------------------------------------------------------- bilingual copy from the backend
private fun pick(language: String, en: String?, ta: String?): String =
    if (language == "ta" && !ta.isNullOrBlank()) ta else en.orEmpty()

fun RewardItem.displayName(language: String): String = pick(language, name, nameTa)
fun TodaysOffer.badge(language: String): String = pick(language, badgeText, badgeTextTa)
fun TodaysOffer.headline(language: String): String = pick(language, title, titleTa)
fun TodaysOffer.blurb(language: String): String = pick(language, subtitle, subtitleTa)
