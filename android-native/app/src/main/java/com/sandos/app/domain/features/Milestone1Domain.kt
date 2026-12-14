package com.sandos.app.domain.features

import com.sandos.app.data.Address
import com.sandos.app.data.Catalog
import com.sandos.app.data.MenuItem
import com.sandos.app.data.ModifierGroup
import com.sandos.app.data.Offer
import com.sandos.app.data.Order
import com.sandos.app.data.Quote
import com.sandos.app.data.Store
import com.sandos.app.data.TodaysOffer
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.clockLabel
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.kitchenPulseOf
import com.sandos.app.domain.money
import com.sandos.app.domain.parseTime
import com.sandos.app.domain.rupees
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- #1 Ready in 10 Mins Express Strip
private val FAST_CATEGORY_REGEX = Regex("drink|beverage|shake|cooler|coffee|tea|fries|side|snack|dessert|quick", RegexOption.IGNORE_CASE)

fun isExpressPulseFriendly(store: Store?, catalog: Catalog?): Boolean {
    val load = kitchenPulseOf(store, catalog)?.loadLevel ?: store?.liveKitchenLoad ?: "LOW"
    return load == "LOW" || load == "MODERATE"
}

fun isExpressDish(item: MenuItem, categoryName: String = ""): Boolean {
    if (!item.isAvailable) return false
    val prep = item.prepTimeMins
    if (prep != null) return prep <= 12
    return FAST_CATEGORY_REGEX.containsMatchIn(categoryName) ||
        FAST_CATEGORY_REGEX.containsMatchIn(item.name)
}

fun expressDishes(catalog: Catalog?): List<MenuItem> {
    if (catalog == null) return emptyList()
    val categoryMap = catalog.categories.associateBy({ it.id }, { it.name })
    return catalog.items.filter { isExpressDish(it, categoryMap[it.categoryId].orEmpty()) }
        .sortedWith(compareBy<MenuItem> { it.prepTimeMins ?: 12 }.thenByDescending { it.isBestseller })
}

fun expressEtaMinutes(item: MenuItem, store: Store?, catalog: Catalog?): Int {
    val prep = item.prepTimeMins ?: 10
    val pulsePrep = kitchenPulseOf(store, catalog)?.estimatedPrepMins
    return if (pulsePrep != null) minOf(12, maxOf(prep, (pulsePrep * 0.65).roundToInt().coerceAtLeast(6))) else prep.coerceAtMost(12)
}

// ---------------------------------------------------------------- #3 Live Mini-Map coordinates & normalization
data class MapPoint(val lat: Double, val lng: Double)

/**
 * Where the server itself puts a branch that has no saved coordinates (`BRANCH_FALLBACK_LAT/LNG` in the
 * backend's config): the Thoraipakkam kitchen. Riders, ETAs and the route proxy all start from this point, so
 * the customer's kitchen pin must too.
 */
val BACKEND_BRANCH_FALLBACK = MapPoint(12.9416, 80.2362)

private val CHENNAI_BRANCH_ANCHORS = linkedMapOf(
    "THORAIPAKKAM" to BACKEND_BRANCH_FALLBACK,
    "ANNA" to MapPoint(13.0850, 80.2101),
    "ADYAR" to MapPoint(13.0012, 80.2565),
    "VELACHERY" to MapPoint(12.9792, 80.2206),
    "TNAGAR" to MapPoint(13.0418, 80.2341),
    "OMR" to MapPoint(12.9165, 80.2275),
    "NUNGAM" to MapPoint(13.0569, 80.2425),
)

/**
 * The kitchen pin for the active branch: its own coordinates whenever the server sends them, otherwise a
 * known anchor for the branch name, otherwise the server's own fallback branch point (never a point in
 * central Chennai, which put the Thoraipakkam kitchen pin about 13 km off).
 */
fun storeAnchorPoint(store: Store?): MapPoint {
    val lat = store?.storeLat
    val lng = store?.storeLng
    if (lat != null && lng != null && isRoutable(MapPoint(lat, lng))) return MapPoint(lat, lng)
    val hay = "${store?.code.orEmpty()} ${store?.name.orEmpty()}".uppercase()
    return CHENNAI_BRANCH_ANCHORS.entries.firstOrNull { (key, _) -> key in hay }?.value ?: BACKEND_BRANCH_FALLBACK
}

fun customerDropPoint(order: Order, savedAddresses: List<Address>, branch: MapPoint): MapPoint {
    val snap = order.deliveryAddress
    if (snap?.lat != null && snap.lng != null) return MapPoint(snap.lat, snap.lng)
    val matched = savedAddresses.firstOrNull { it.lat != null && it.lng != null && it.isDefault }
        ?: savedAddresses.firstOrNull { it.lat != null && it.lng != null }
    if (matched?.lat != null && matched.lng != null) return MapPoint(matched.lat, matched.lng)
    return MapPoint(branch.lat + 0.014, branch.lng + 0.018)
}

fun riderProgressFraction(order: Order): Float = when (order.status) {
    "NEW" -> 0.08f
    "PREPARING" -> 0.25f
    "READY" -> 0.45f
    "OUT_FOR_DELIVERY" -> (order.progressPercent / 100f).coerceIn(0.45f, 0.92f)
    "COMPLETED" -> 1f
    else -> 0.5f
}

/** Projects branch, drop, and rider onto normalized [0..1] canvas coordinates with safe padding. */
data class NormalizedMapFrame(
    val branchX: Float,
    val branchY: Float,
    val customerX: Float,
    val customerY: Float,
    val riderX: Float,
    val riderY: Float,
    val liveGpsActive: Boolean,
)

fun projectMiniMap(branch: MapPoint, customer: MapPoint, order: Order): NormalizedMapFrame {
    val live = order.riderLocation?.let { MapPoint(it.lat, it.lng) }
    val rider = live ?: run {
        val f = riderProgressFraction(order)
        MapPoint(
            branch.lat + (customer.lat - branch.lat) * f,
            branch.lng + (customer.lng - branch.lng) * f,
        )
    }
    val all = listOf(branch, customer, rider)
    val minLat = all.minOf { it.lat }
    val maxLat = all.maxOf { it.lat }
    val minLng = all.minOf { it.lng }
    val maxLng = all.maxOf { it.lng }
    val spanLat = maxOf(maxLat - minLat, 0.006)
    val spanLng = maxOf(maxLng - minLng, 0.006)

    fun nx(lng: Double) = (0.16 + 0.68 * ((lng - minLng) / spanLng)).toFloat().coerceIn(0.10f, 0.90f)
    fun ny(lat: Double) = (0.82 - 0.64 * ((lat - minLat) / spanLat)).toFloat().coerceIn(0.12f, 0.88f)

    return NormalizedMapFrame(
        branchX = nx(branch.lng),
        branchY = ny(branch.lat),
        customerX = nx(customer.lng),
        customerY = ny(customer.lat),
        riderX = nx(rider.lng),
        riderY = ny(rider.lat),
        liveGpsActive = live != null,
    )
}

// ---------------------------------------------------------------- #4 Craving & Mood Picker
enum class CravingMood(val labelKey: String) {
    SPICY_FIERY("mood.spicyFiery"),
    HIGH_PROTEIN("mood.highProtein"),
    RAINY_COMFORT("mood.rainyComfort"),
    UNDER_250_FILLING("mood.under250"),
}

private val PROTEIN_NAME_REGEX = Regex("chicken|paneer|egg|mutton|fish|tikka|kebab|grill|protein", RegexOption.IGNORE_CASE)
private val COMFORT_REGEX = Regex("parotta|sando|soup|fries|tea|chai|coffee|crispy|melt|cheese|bun|toast", RegexOption.IGNORE_CASE)
private val LIGHT_DRINK_REGEX = Regex("water|soda|lime|mojito|cooler|ice tea|lemon", RegexOption.IGNORE_CASE)

fun matchesMood(item: MenuItem, mood: CravingMood): Boolean = when (mood) {
    CravingMood.SPICY_FIERY -> {
        val lvl = item.spiceLevel?.uppercase()
        lvl == "SPICY" || lvl == "MEDIUM" ||
            item.name.contains("spicy", ignoreCase = true) ||
            item.name.contains("peri", ignoreCase = true) ||
            item.name.contains("fiery", ignoreCase = true) ||
            item.name.contains("chilli", ignoreCase = true)
    }
    CravingMood.HIGH_PROTEIN -> {
        "HIGH_PROTEIN" in item.dietaryTags ||
            (item.proteinG ?: 0.0) >= 18.0 ||
            PROTEIN_NAME_REGEX.containsMatchIn(item.name)
    }
    CravingMood.RAINY_COMFORT -> {
        COMFORT_REGEX.containsMatchIn(item.name) ||
            COMFORT_REGEX.containsMatchIn(item.description.orEmpty())
    }
    CravingMood.UNDER_250_FILLING -> {
        effectivePrice(item) <= 250.0 &&
            ((item.caloriesKcal ?: 380) >= 280 || !LIGHT_DRINK_REGEX.containsMatchIn(item.name))
    }
}

// ---------------------------------------------------------------- #6 Smart Dietary Passport
val DIETARY_PASSPORT_TAGS = listOf(
    "VEG_ONLY",
    "EGGLESS",
    "HIGH_PROTEIN",
    "JAIN",
    "NUT_FREE",
    "DAIRY_FREE",
    "GLUTEN_FREE",
    "LOW_CARB",
)

val SPICE_LEVEL_OPTIONS = listOf("MILD", "MEDIUM", "SPICY")

fun matchesDietaryPassport(item: MenuItem, prefs: List<String>): Boolean {
    if (prefs.isEmpty()) return false
    if ("VEG_ONLY" in prefs && !item.isVeg) return false
    val nonVegOnly = prefs.filter { it != "VEG_ONLY" }
    if (nonVegOnly.isEmpty()) return item.isVeg
    val hasMatchingTag = nonVegOnly.any { it in item.dietaryTags }
    val hasConflict = conflictingAllergens(item, prefs).isNotEmpty()
    return !hasConflict && (hasMatchingTag || ("VEG_ONLY" in prefs && item.isVeg))
}

fun conflictingAllergens(item: MenuItem, prefs: List<String>): List<String> {
    if (prefs.isEmpty() || item.allergens.isEmpty()) return emptyList()
    val allergenLower = item.allergens.map { it.trim() }
    return allergenLower.filter { a ->
        val low = a.lowercase()
        ("NUT_FREE" in prefs && ("nut" in low || "peanut" in low || "cashew" in low || "almond" in low)) ||
            ("EGGLESS" in prefs && "egg" in low) ||
            ("DAIRY_FREE" in prefs && ("dairy" in low || "milk" in low || "cheese" in low || "butter" in low)) ||
            ("GLUTEN_FREE" in prefs && ("gluten" in low || "wheat" in low))
    }
}

fun preferredSpiceOptionId(group: ModifierGroup, defaultSpiceLevel: String?): Int? {
    val wanted = defaultSpiceLevel?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: return null
    if (!group.name.contains("spice", ignoreCase = true)) return null
    val available = group.options.filter { it.isAvailable }
    if (available.isEmpty()) return null
    return available.firstOrNull { opt ->
        val name = opt.name.uppercase()
        when (wanted) {
            "MILD" -> "MILD" in name || "LOW" in name || "LIGHT" in name
            "MEDIUM" -> "MEDIUM" in name || "REGULAR" in name || "NORMAL" in name
            "SPICY" -> "SPICY" in name || "HOT" in name || "FIERY" in name || "EXTRA" in name
            else -> wanted in name
        }
    }?.id
}

// ---------------------------------------------------------------- #7 Exact-Gap Micro-Upsell Drawer
data class UpsellGapPlan(
    val targetType: String, // FREEBIE | FREE_DELIVERY
    val gapAmount: Double,
    val suggestions: List<MenuItem>,
)

fun computeUpsellGapPlan(
    subtotal: Double,
    freeDeliveryAbove: Double,
    todaysOffer: TodaysOffer?,
    items: List<MenuItem>,
    cartItemIds: Set<Int>,
): UpsellGapPlan? {
    val freebieGap = todaysOffer?.takeIf { it.minOrderAmount > subtotal }?.let { money(it.minOrderAmount - subtotal) }
    val deliveryGap = if (freeDeliveryAbove > subtotal) money(freeDeliveryAbove - subtotal) else null
    val (targetType, gap) = when {
        freebieGap != null && deliveryGap != null -> {
            if (freebieGap <= deliveryGap) "FREEBIE" to freebieGap else "FREE_DELIVERY" to deliveryGap
        }
        freebieGap != null -> "FREEBIE" to freebieGap
        deliveryGap != null -> "FREE_DELIVERY" to deliveryGap
        else -> return null
    }
    if (gap <= 0.0) return null
    val candidates = items.filter { it.isAvailable && it.id !in cartItemIds }
    if (candidates.isEmpty()) return UpsellGapPlan(targetType, gap, emptyList())
    val aboveOrEqual = candidates.filter { effectivePrice(it) >= gap }.sortedBy { effectivePrice(it) }
    val below = candidates.filter { effectivePrice(it) < gap }.sortedByDescending { effectivePrice(it) }
    val picks = (aboveOrEqual.take(3) + below.take(2)).distinctBy { it.id }.take(4)
    return UpsellGapPlan(targetType, gap, picks)
}

// ---------------------------------------------------------------- #8 Interactive Direct vs Aggregator Comparator
data class AggregatorComparison(
    val directTotal: Double,
    val aggregatorTotal: Double,
    val menuMarkupSaved: Double,
    val platformFeeSaved: Double,
    val deliveryMarkupSaved: Double,
    val totalSaved: Double,
)

fun compareDirectVsAggregator(quote: Quote?, fallbackSubtotal: Double): AggregatorComparison {
    val directTotal = quote?.grandTotal ?: fallbackSubtotal
    val ds = quote?.directSavings
    if (ds != null && ds.totalSaved > 0.0) {
        return AggregatorComparison(
            directTotal = money(directTotal),
            aggregatorTotal = money(directTotal + ds.totalSaved),
            menuMarkupSaved = money(ds.menuMarkupSaved),
            platformFeeSaved = money(ds.platformFeeSaved),
            deliveryMarkupSaved = money(ds.deliveryMarkupSaved),
            totalSaved = money(ds.totalSaved),
        )
    }
    val base = (quote?.subtotal ?: fallbackSubtotal).coerceAtLeast(0.0)
    val menuMarkup = money(base * 0.22)
    val platformFee = 12.0
    val deliveryMarkup = 25.0
    val totalSaved = money(menuMarkup + platformFee + deliveryMarkup)
    return AggregatorComparison(
        directTotal = money(directTotal),
        aggregatorTotal = money(directTotal + totalSaved),
        menuMarkupSaved = menuMarkup,
        platformFeeSaved = platformFee,
        deliveryMarkupSaved = deliveryMarkup,
        totalSaved = totalSaved,
    )
}

fun formatComparisonShareText(language: String, comparison: AggregatorComparison): String =
    if (language == "ta") {
        "நான் Sandos Direct மூலம் ஆர்டர் செய்து ${rupees(comparison.totalSaved)} சேமித்தேன்! அக்ரிகேட்டர் விலை ${rupees(comparison.aggregatorTotal)} vs Sandos Direct ${rupees(comparison.directTotal)} (₹0 பிளாட்ஃபார்ம் கட்டணம்)."
    } else {
        "I just saved ${rupees(comparison.totalSaved)} ordering direct on Sandos! Aggregator estimate: ${rupees(comparison.aggregatorTotal)} vs Sandos Direct: ${rupees(comparison.directTotal)} (₹0 platform fee)."
    }

// ---------------------------------------------------------------- #9 All-In True Price Mode
fun truePriceAmount(basePrice: Double, truePriceMode: Boolean, gstPercent: Double = 5.0): Double =
    if (!truePriceMode) basePrice else (basePrice * (1.0 + gstPercent / 100.0)).roundToInt().toDouble()

// ---------------------------------------------------------------- #10 Veg / Non-Veg Separate Bag Packaging
const val SEPARATE_VEG_BAG_TAG = "[PACKAGING: Separate sealed Veg & Non-Veg bags]"
const val FOR_SOMEONE_ELSE_TAG = "[ORDER_FOR_FAMILY_FRIEND]"

fun hasMixedDietCart(lines: List<CartLine>): Boolean =
    lines.any { it.isVeg } && lines.any { !it.isVeg }

fun mergeDeliveryInstructions(
    instructions: String,
    separateVegBag: Boolean,
    forSomeoneElse: Boolean = false,
): String? {
    val parts = mutableListOf<String>()
    val trimmed = instructions.trim()
    if (trimmed.isNotEmpty()) parts += trimmed
    if (separateVegBag && SEPARATE_VEG_BAG_TAG !in trimmed) parts += SEPARATE_VEG_BAG_TAG
    if (forSomeoneElse && FOR_SOMEONE_ELSE_TAG !in trimmed) parts += FOR_SOMEONE_ELSE_TAG
    if (parts.isEmpty()) return null
    return parts.joinToString(" · ").take(300)
}

// ---------------------------------------------------------------- #12 4-Level Chennai Spice Scale
data class ChennaiSpiceLevel(val level: Int, val labelKey: String)

fun chennaiSpiceLevel(item: MenuItem): ChennaiSpiceLevel {
    val hay = "${item.spiceLevel.orEmpty()} ${item.name} ${item.description.orEmpty()}".uppercase()
    val level = when {
        "FIERY" in hay || "EXTRA SPICY" in hay || "GHOST" in hay || "GUNTUR" in hay -> 4
        "SPICY" in hay || "CHILLI" in hay || "PERI" in hay || "CHETTINAD" in hay -> 3
        "MEDIUM" in hay || "PEPPER" in hay || "MASALA" in hay -> 2
        else -> 1
    }
    return ChennaiSpiceLevel(level, "spice.level$level")
}

// ---------------------------------------------------------------- #13 Farm-to-Door Freshness Timestamp Ledger
data class FreshnessMilestone(
    val labelKey: String,
    val timeLabel: String?,
    val completed: Boolean,
    val active: Boolean,
)

fun freshnessLedger(
    order: Order,
    liveTransitions: Map<String, String> = emptyMap(),
): List<FreshnessMilestone> {
    val firedAt = liveTransitions["NEW"] ?: order.createdAtIst
    val sealedAt = liveTransitions["READY"] ?: order.packingVerifiedAtIst
    val departedAt = liveTransitions["OUT_FOR_DELIVERY"] ?: order.riderLocation?.updatedAtIst
    val deliveredAt = liveTransitions["COMPLETED"] ?: order.updatedAtIst.takeIf { order.status == "COMPLETED" }

    val status = order.status
    val firedDone = true
    val sealedDone = order.sealVerified || status in setOf("READY", "OUT_FOR_DELIVERY", "COMPLETED")
    val departedDone = status in setOf("OUT_FOR_DELIVERY", "COMPLETED")
    val deliveredDone = status == "COMPLETED"

    fun fmt(iso: String?): String? = parseTime(iso)?.let(::clockLabel)

    return listOf(
        FreshnessMilestone("freshness.fired", fmt(firedAt), firedDone, status == "NEW" || status == "PREPARING"),
        FreshnessMilestone("freshness.sealed", fmt(sealedAt), sealedDone, status == "READY"),
        FreshnessMilestone("freshness.departed", fmt(departedAt), departedDone, status == "OUT_FOR_DELIVERY"),
        FreshnessMilestone("freshness.delivered", fmt(deliveredAt), deliveredDone, status == "COMPLETED"),
    )
}

// ---------------------------------------------------------------- #14 Honest Rain & Peak-Rush Surge Promise
fun shouldShowSurgePromise(store: Store?, catalog: Catalog?, rainDemoMode: Boolean): Boolean {
    if (rainDemoMode) return true
    val load = kitchenPulseOf(store, catalog)?.loadLevel ?: store?.liveKitchenLoad
    return load == "BUSY"
}

fun surgePromiseEtaMins(store: Store?, catalog: Catalog?, mode: String, rainDemoMode: Boolean): Int {
    val base = when {
        mode == "DELIVERY" -> store?.liveDeliveryEtaMins ?: store?.estimatedDeliveryMins ?: 30
        else -> store?.livePickupEtaMins ?: kitchenPulseOf(store, catalog)?.estimatedPrepMins ?: 15
    }
    return if (rainDemoMode) base + 8 else base
}
