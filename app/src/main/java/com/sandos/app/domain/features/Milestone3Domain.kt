package com.sandos.app.domain.features

import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.features.ScratchPerkRecord
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.DeepLink
import com.sandos.app.domain.parseDeepLink
import com.sandos.app.domain.rupees
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

// ---------------------------------------------------------------- #29 Instant UPI Intent Checkout
const val DEFAULT_SANDOS_VPA = "sandos@okicici"

fun buildUpiIntentUri(
    payeeVpa: String?,
    payeeName: String?,
    amount: Double,
    tokenNumber: String,
): String {
    val vpa = payeeVpa?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_SANDOS_VPA
    val pn = payeeName?.trim()?.takeIf { it.isNotEmpty() } ?: "Sandos"
    val cleanToken = tokenNumber.removePrefix("#").ifBlank { "Order" }
    val am = String.format(Locale.US, "%.2f", amount.coerceAtLeast(1.0))
    fun enc(v: String) = URLEncoder.encode(v, StandardCharsets.UTF_8.name()).replace("+", "%20")
    return "upi://pay?pa=${enc(vpa)}&pn=${enc(pn)}&am=$am&cu=INR&tn=${enc("Order $cleanToken")}"
}

fun needsUpiPayment(order: Order?): Boolean {
    if (order == null) return false
    if (order.status == "CANCELLED") return false
    val isUpi = order.paymentMethod.equals("ONLINE_UPI", ignoreCase = true)
    val paid = order.paymentStatus.equals("PAID", ignoreCase = true)
    return isUpi && !paid
}

// ---------------------------------------------------------------- #30 Post-Order Scratch Card
const val SCRATCH_MIN_ORDER_AMOUNT = 350.0
const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000

private data class ScratchPreset(val titleEn: String, val titleTa: String, val code: String)

private val SCRATCH_PRESETS = listOf(
    ScratchPreset("₹50 Off Next Sando Order", "அடுத்த சான்டோ ஆர்டரில் ₹50 தள்ளுபடி", "SCRATCH50"),
    ScratchPreset("Free Peri-Peri Dip on Next Order", "அடுத்த ஆர்டரில் இலவச பெரி-பெரி டிப்", "FREEDIP"),
    ScratchPreset("10% Off Weekend Craving", "வார இறுதி ஆர்டரில் 10% தள்ளுபடி", "SANDOS10"),
)

fun isScratchEligible(order: Order?, scratchedOrderIds: Set<Int>): Boolean {
    if (order == null || order.status == "CANCELLED") return false
    if (order.id in scratchedOrderIds) return false
    val value = order.amountPayable ?: order.grandTotal
    return value >= SCRATCH_MIN_ORDER_AMOUNT
}

fun deterministicScratchPerk(orderId: Int, nowMs: Long): ScratchPerkRecord {
    val preset = SCRATCH_PRESETS[abs(orderId) % SCRATCH_PRESETS.size]
    return ScratchPerkRecord(
        id = "scratch-$orderId",
        orderId = orderId,
        titleEn = preset.titleEn,
        titleTa = preset.titleTa,
        code = preset.code,
        expiresAtEpochMs = nowMs + SEVEN_DAYS_MS,
        redeemed = false,
    )
}

fun activeScratchPerks(perks: List<ScratchPerkRecord>, nowMs: Long): List<ScratchPerkRecord> =
    perks.filter { !it.redeemed && it.expiresAtEpochMs > nowMs }

// ---------------------------------------------------------------- #31 Digital Stamp Card ("Buy 5 Sandos, 6th Free")
const val STAMP_TARGET = 5

data class StampProgress(
    val totalEarned: Int,
    val filledSlots: Int,
    val readyToClaim: Boolean,
    val redeemedCount: Int,
)

fun computeStampProgress(
    completedOrdersCount: Int,
    localExtraStamps: Int,
    redeemedCount: Int,
): StampProgress {
    val totalEarned = (completedOrdersCount + localExtraStamps).coerceAtLeast(0)
    val available = (totalEarned - redeemedCount * STAMP_TARGET).coerceAtLeast(0)
    return StampProgress(
        totalEarned = totalEarned,
        filledSlots = available.coerceAtMost(STAMP_TARGET),
        readyToClaim = available >= STAMP_TARGET,
        redeemedCount = redeemedCount.coerceAtLeast(0),
    )
}

// ---------------------------------------------------------------- #32 Swiggy/Zomato Box QR Converter + Table QR
sealed interface QrScanAction {
    data class Table(val storeCode: String?, val tableNumber: String) : QrScanAction
    data class BoxBonus(val code: String) : QrScanAction
    data object Invalid : QrScanAction
}

fun classifyScannedQr(raw: String?): QrScanAction {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return QrScanAction.Invalid
    val parsed = parseDeepLink(trimmed)
    if (parsed is DeepLink.TableQr) {
        return QrScanAction.Table(parsed.storeCode, parsed.tableNumber)
    }
    val upper = trimmed.uppercase(Locale.ROOT)
    val validBox = upper.startsWith("SANDOS-DIRECT") ||
        upper.startsWith("BOX-") ||
        (upper.length >= 6 && upper.all { it.isLetterOrDigit() || it == '-' || it == '_' } &&
            (upper.contains("SANDOS") || upper.contains("BOX") || upper.contains("DIRECT")))
    return if (validBox) QrScanAction.BoxBonus(upper) else QrScanAction.Invalid
}

// ---------------------------------------------------------------- #33 Birthday / Craving-Day Treat
fun isBirthdayWeek(birthMonth: Int?, birthDay: Int?, today: LocalDate = LocalDate.now()): Boolean {
    if (birthMonth == null || birthDay == null) return false
    if (birthMonth !in 1..12 || birthDay !in 1..31) return false
    val years = listOf(today.year - 1, today.year, today.year + 1)
    return years.any { yr ->
        val safeDay = birthDay.coerceAtMost(LocalDate.of(yr, birthMonth, 1).lengthOfMonth())
        val bday = LocalDate.of(yr, birthMonth, safeDay)
        abs(ChronoUnit.DAYS.between(today, bday)) <= 3L
    }
}

// ---------------------------------------------------------------- #34 Abandoned Cart Nudge (WorkManager)
const val ABANDONED_CART_MIN_AMOUNT = 300.0
const val ABANDONED_CART_COOLDOWN_MS = 7L * 24 * 60 * 60 * 1000

fun shouldScheduleAbandonedCartNudge(subtotal: Double): Boolean = subtotal >= ABANDONED_CART_MIN_AMOUNT

fun shouldFireAbandonedCartNudge(subtotal: Double, nowMs: Long, lastNudgeEpochMs: Long): Boolean {
    if (subtotal < ABANDONED_CART_MIN_AMOUNT) return false
    if (lastNudgeEpochMs <= 0L) return true
    return (nowMs - lastNudgeEpochMs) >= ABANDONED_CART_COOLDOWN_MS
}

// ---------------------------------------------------------------- #35 Post-Delivery Care Tip + Micro-Issue Auto-Credit
fun careTipKeyForOrder(order: Order): String {
    val names = order.items.joinToString(" ") { it.name.lowercase(Locale.ROOT) }
    return when {
        "parotta" in names -> "care.parotta"
        "cooler" in names || "coffee" in names || "tea" in names || "shake" in names -> "care.cooler"
        else -> "care.sando"
    }
}

fun estimateMicroCredit(issueType: String, itemPrice: Double, orderTotal: Double): Double = when (issueType.uppercase(Locale.ROOT)) {
    "MISSING" -> itemPrice.takeIf { it > 0 }?.coerceAtMost(150.0) ?: minOf(orderTotal * 0.35, 150.0).coerceAtLeast(40.0)
    "SPILLED" -> minOf(orderTotal * 0.30, 150.0).coerceAtLeast(30.0)
    "WRONG_ITEM" -> itemPrice.takeIf { it > 0 }?.coerceAtMost(150.0) ?: minOf(orderTotal * 0.35, 150.0).coerceAtLeast(40.0)
    "COLD" -> minOf(orderTotal * 0.20, 100.0).coerceAtLeast(25.0)
    else -> 0.0
}

// ---------------------------------------------------------------- #36 Sandos Taste Lab
data class TasteLabDish(
    val id: String,
    val nameEn: String,
    val nameTa: String,
    val descEn: String,
    val descTa: String,
    val baseVotes: Int,
)

val TASTE_LAB_DISHES = listOf(
    TasteLabDish(
        id = "madurai-kari",
        nameEn = "Madurai Kari Bun Sando",
        nameTa = "மதுரை கறி பன் சான்டோ",
        descEn = "Slow-braised pepper mutton on toasted butter milk bun",
        descTa = "மிளகு மட்டன் கறி & டோஸ்ட் பட்டர் பன்",
        baseVotes = 142,
    ),
    TasteLabDish(
        id = "ghee-roast-parotta",
        nameEn = "Kundapur Ghee Roast Parotta Fold",
        nameTa = "நெய் ரோஸ்ட் பரோட்டா ஃபோல்டு",
        descEn = "Crispy flaky parotta stuffed with spicy ghee roast paneer/chicken",
        descTa = "நெய் ரோஸ்ட் மசாலாவுடன் மொறுமொறு பரோட்டா",
        baseVotes = 118,
    ),
    TasteLabDish(
        id = "filter-kaapi-tiramisu",
        nameEn = "Madras Filter Kaapi Tiramisu Cup",
        nameTa = "மெட்ராஸ் ஃபில்டர் காபி டிரமிசு",
        descEn = "Kumbakonam degree decoction soaked sponge & mascarpone cream",
        descTa = "கும்பகோணம் டிகிரி காபி ஸ்பாஞ்ச் & கிரீம்",
        baseVotes = 95,
    ),
)

fun tasteLabTallies(userVoteId: String?): Map<String, Int> {
    val counts = TASTE_LAB_DISHES.associate { d ->
        d.id to d.baseVotes + if (d.id == userVoteId) 1 else 0
    }
    val total = counts.values.sum().coerceAtLeast(1)
    return counts.mapValues { (_, v) -> ((v * 100.0) / total).toInt() }
}

fun secretMenuUnlocked(loyaltyTier: String?): Boolean =
    loyaltyTier.equals("SILVER", ignoreCase = true) || loyaltyTier.equals("GOLD", ignoreCase = true)

// ---------------------------------------------------------------- #37 Eco-Impact Counter
fun ecoHeroBadgeUnlocked(savedCount: Int): Boolean = savedCount >= 10

// ---------------------------------------------------------------- #38 Group Split "Who Paid" Settlement Tracker
fun settlementKey(code: String?, orderId: Int?): String = when {
    !code.isNullOrBlank() -> "group:$code"
    orderId != null -> "order:$orderId"
    else -> "unknown"
}

fun nudgeParticipantMessage(
    participantName: String,
    amount: Double,
    upiLink: String?,
    language: String,
): String {
    val amt = rupees(amount)
    val base = if (language == "ta") {
        "வணக்கம் $participantName! நமது Sandos குழு ஆர்டரில் உங்கள் பங்கு $amt."
    } else {
        "Hey $participantName! Quick reminder for your Sandos Group Order share of $amt."
    }
    return listOfNotNull(base, upiLink?.takeIf { it.isNotBlank() }).joinToString("\n")
}

// ---------------------------------------------------------------- #39 1-Tap "Hand Off My Cart" Deep Link
fun buildSharedCartLink(storeCode: String?, lines: List<CartLine>): String? {
    val spec = lines.mapNotNull { line ->
        val id = line.menuItemId ?: return@mapNotNull null
        "$id:${line.quantity.coerceAtLeast(1)}"
    }.joinToString(",")
    if (spec.isEmpty()) return null
    val storePart = storeCode?.takeIf { it.isNotBlank() }?.let { "store=${URLEncoder.encode(it, StandardCharsets.UTF_8.name())}&" }.orEmpty()
    return "sandos://cart?${storePart}items=$spec"
}

// ---------------------------------------------------------------- #40 Severe Allergen "Hard Lock" Shield
val HARD_LOCK_ALLERGENS = listOf("Nuts", "Egg", "Dairy", "Gluten", "Soy", "Sesame")

fun hardLockedAllergenConflicts(
    item: MenuItem,
    enabled: Boolean,
    lockedAllergens: Set<String>,
): List<String> {
    if (!enabled || lockedAllergens.isEmpty()) return emptyList()
    val lockedLower = lockedAllergens.map { it.trim().lowercase(Locale.ROOT) }.toSet()
    val fromExplicit = item.allergens.filter { allergen ->
        val low = allergen.trim().lowercase(Locale.ROOT)
        lockedLower.any { it in low || low in it }
    }
    val hay = "${item.name} ${item.description.orEmpty()}".lowercase(Locale.ROOT)
    val inferred = lockedAllergens.filter { lock ->
        val key = lock.trim().lowercase(Locale.ROOT)
        key in hay && fromExplicit.none { key in it.lowercase(Locale.ROOT) }
    }
    return (fromExplicit + inferred).distinct()
}

// ---------------------------------------------------------------- #41 Rider Tipping
val RIDER_TIP_PRESETS = listOf(10, 20, 30)
