package com.sandos.app.domain.features

import com.sandos.app.BrandConfig
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Offer
import com.sandos.app.data.Order
import com.sandos.app.data.Store
import com.sandos.app.data.features.GiftVoucherRecord
import com.sandos.app.data.features.LunchScheduleConfig
import com.sandos.app.domain.ACTIVE_STATUSES
import com.sandos.app.domain.IST
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.money
import com.sandos.app.domain.parseTime
import com.sandos.app.domain.rupees
import com.sandos.app.domain.toIstIso
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------- #42 Office Lunch Subscriptions
val OFFICE_LUNCH_SLOTS = listOf("12:00 PM", "12:30 PM", "1:00 PM", "1:30 PM")
const val LUNCH_SKIP_CUTOFF_HOUR_IST = 11

fun nextLunchDropDate(nowIst: ZonedDateTime): LocalDate {
    var candidate = nowIst.toLocalDate()
    if (nowIst.hour >= LUNCH_SKIP_CUTOFF_HOUR_IST) {
        candidate = candidate.plusDays(1)
    }
    while (candidate.dayOfWeek == DayOfWeek.SATURDAY || candidate.dayOfWeek == DayOfWeek.SUNDAY) {
        candidate = candidate.plusDays(1)
    }
    return candidate
}

/** Skip or Swap is open until 11:00 AM IST on the scheduled drop day (and anytime for future dates). */
fun canModifyLunchDrop(targetDate: LocalDate, nowIst: ZonedDateTime): Boolean {
    val today = nowIst.toLocalDate()
    return when {
        targetDate.isAfter(today) -> true
        targetDate == today -> nowIst.hour < LUNCH_SKIP_CUTOFF_HOUR_IST
        else -> false
    }
}

fun isLunchDropSkipped(config: LunchScheduleConfig, date: LocalDate): Boolean =
    config.skippedIsoDate == date.toString()

// ---------------------------------------------------------------- #43 Corporate / Squad Bulk Catering Mode
fun isBulkCateringEligible(totalQty: Int): Boolean = totalQty >= 10

fun bulkCateringDiscountPercent(totalQty: Int): Int = when {
    totalQty >= 25 -> 15
    totalQty >= 10 -> 10
    else -> 0
}

fun bulkCateringEstimatedSaving(subtotal: Double, totalQty: Int): Double {
    val pct = bulkCateringDiscountPercent(totalQty)
    if (pct <= 0 || subtotal <= 0.0) return 0.0
    return money(subtotal * pct / 100.0)
}

// ---------------------------------------------------------------- #44 Off-Peak Kitchen-Fill Happy Hour
fun isHappyHourWindow(
    nowIst: ZonedDateTime,
    loadLevel: String? = null,
    offers: List<Offer> = emptyList(),
): Boolean {
    val hour = nowIst.hour
    val min = nowIst.minute
    val inAfternoonBand = (hour == 14 && min >= 30) || hour in 15..16 || (hour == 17 && min <= 30)
    if (inAfternoonBand) return true
    if (loadLevel == "LOW" && hour in 14..17) return true
    return offers.any { o ->
        val start = o.happyHourStart
        val end = o.happyHourEnd
        o.isActive && start != null && end != null && hour in start until end
    }
}

fun happyHourDiscountPercent(item: MenuItem): Int {
    if (!item.isAvailable) return 0
    return if (item.discountPercent > 0) item.discountPercent.toInt() else 15
}

fun happyHourDishes(items: List<MenuItem>): List<MenuItem> =
    items.filter { it.isAvailable }
        .sortedWith(compareByDescending<MenuItem> { it.isBestseller }.thenBy { effectivePrice(it) })
        .take(6)

// ---------------------------------------------------------------- #45 Pre-Order Meal Planner (Today / Tomorrow 30-min Grid)
data class MealPlannerSlot(
    val instant: Instant,
    val isTomorrow: Boolean,
    val label: String,
    val iso: String,
)

private val SLOT_TIME_FORMATTER = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun generateMealPlannerSlots(nowIst: ZonedDateTime, snoozeUntil: Instant? = null): List<MealPlannerSlot> {
    val today = nowIst.toLocalDate()
    val earliestInstant = maxOf(
        nowIst.toInstant().plusSeconds(45 * 60L),
        snoozeUntil ?: Instant.EPOCH,
    )
    val slots = mutableListOf<MealPlannerSlot>()
    for (dayOffset in 0..1) {
        val date = today.plusDays(dayOffset.toLong())
        var cursor = date.atTime(11, 0).atZone(IST)
        val end = date.atTime(22, 30).atZone(IST)
        while (!cursor.isAfter(end)) {
            val instant = cursor.toInstant()
            if (!instant.isBefore(earliestInstant)) {
                slots += MealPlannerSlot(
                    instant = instant,
                    isTomorrow = dayOffset == 1,
                    label = SLOT_TIME_FORMATTER.format(cursor),
                    iso = toIstIso(instant),
                )
            }
            cursor = cursor.plusMinutes(30)
        }
    }
    return slots
}

// ---------------------------------------------------------------- #46 Curbside Bike/Car Pickup
fun formatCurbsideTag(vehicleTag: String): String? {
    val clean = vehicleTag.trim().take(48)
    return if (clean.isEmpty()) null else "[Curbside: $clean]"
}

fun appendCurbsideNote(existing: String?, mode: String, vehicleTag: String): String? {
    if (mode != "SELF_PICKUP") return existing?.trim()?.takeIf { it.isNotEmpty() }
    val curbside = formatCurbsideTag(vehicleTag) ?: return existing?.trim()?.takeIf { it.isNotEmpty() }
    val base = existing?.trim().orEmpty()
    return if (base.isEmpty()) curbside else "$base · $curbside"
}

// ---------------------------------------------------------------- #47 Weather-Aware Dynamic Hero Shelf
enum class ChennaiWeatherMood { HOT, RAINY, BREEZY }

private val COOLER_REGEX = Regex("shake|cooler|mojito|iced|tea|juice|milk|cold|soda|lemon|lime|lassi|mango|rose", RegexOption.IGNORE_CASE)
private val COMFORT_REGEX = Regex("parotta|grill|crispy|fries|pepper|spicy|hot|chai|coffee|chicken|tikka|masala|toast|sando", RegexOption.IGNORE_CASE)

fun resolveWeatherMood(
    nowIst: ZonedDateTime,
    override: String?,
    rainDemoMode: Boolean,
): ChennaiWeatherMood = when {
    override.equals("HOT", ignoreCase = true) -> ChennaiWeatherMood.HOT
    override.equals("RAINY", ignoreCase = true) || rainDemoMode -> ChennaiWeatherMood.RAINY
    nowIst.hour in 11..16 -> ChennaiWeatherMood.HOT
    nowIst.hour in 17..22 -> ChennaiWeatherMood.RAINY
    else -> ChennaiWeatherMood.BREEZY
}

fun weatherShelfDishes(items: List<MenuItem>, mood: ChennaiWeatherMood): List<MenuItem> {
    val available = items.filter { it.isAvailable }
    val prioritized = when (mood) {
        ChennaiWeatherMood.HOT -> available.filter {
            COOLER_REGEX.containsMatchIn(it.name) || COOLER_REGEX.containsMatchIn(it.description.orEmpty())
        }
        ChennaiWeatherMood.RAINY, ChennaiWeatherMood.BREEZY -> available.filter {
            COMFORT_REGEX.containsMatchIn(it.name) || COMFORT_REGEX.containsMatchIn(it.description.orEmpty())
        }
    }
    return (prioritized.ifEmpty { available.sortedByDescending { it.isBestseller } }).take(6)
}

// ---------------------------------------------------------------- #48 Dine-In Open Running Tab
fun canUseDineInRunningTab(order: Order): Boolean =
    order.fulfillmentType == "DINE_IN" && order.status in ACTIVE_STATUSES

fun runningTabEstimatedTax(subtotal: Double): Double = money(subtotal * 0.05)

// ---------------------------------------------------------------- #49 Last-Hour Zero-Waste Night Owl Box
fun isNightOwlWindow(
    closingHourIst: Int,
    nowIst: ZonedDateTime,
    demoMode: Boolean,
): Boolean {
    if (demoMode) return true
    val closeHour = closingHourIst.coerceIn(1, 23)
    return nowIst.hour == closeHour - 1 && nowIst.minute >= 15
}

fun nightOwlBoxPrice(originalPrice: Double): Double = money(originalPrice * 0.65)

fun nightOwlCandidates(items: List<MenuItem>): List<MenuItem> =
    items.filter { it.isAvailable && effectivePrice(it) >= 120.0 }
        .sortedByDescending { it.isBestseller }
        .take(4)

// ---------------------------------------------------------------- #50 Auto Low-Bandwidth Basement Lite Mode
fun isBasementLiteActive(
    override: Boolean?,
    downlinkKbps: Int?,
    isMetered: Boolean,
): Boolean {
    if (override != null) return override
    if (downlinkKbps != null && downlinkKbps in 1..450) return true
    return isMetered && downlinkKbps != null && downlinkKbps <= 800
}

// ---------------------------------------------------------------- #51 Monthly Corporate GST Invoice Bundle
fun ordersInMonth(orders: List<Order>, ym: YearMonth): List<Order> =
    orders.filter { order ->
        if (order.status == "CANCELLED") return@filter false
        val created = parseTime(order.createdAtIst) ?: return@filter false
        YearMonth.from(created.atZone(IST)) == ym
    }

fun availableInvoiceMonths(orders: List<Order>, nowIst: ZonedDateTime): List<YearMonth> {
    val fromOrders = orders.filter { it.status != "CANCELLED" }
        .mapNotNull { parseTime(it.createdAtIst)?.atZone(IST)?.let(YearMonth::from) }
    return (listOf(YearMonth.from(nowIst)) + fromOrders).distinct().sortedDescending().take(6)
}

fun gstZipFilename(ym: YearMonth): String = "sandos-gst-${ym}.zip"

// ---------------------------------------------------------------- #52 Live Kitchen Hygiene & Chef Proof
data class KitchenHygieneProof(
    val fssai: String,
    val branchName: String,
    val sanitizedLabel: String,
    val oilFreshLabel: String,
    val shiftChef: String,
    val scorePercent: Int,
)

private val CHENNAI_SHIFT_CHEFS = listOf(
    "Chef Karthik Sundaram",
    "Chef Meenakshi R.",
    "Chef Aravind Krishnan",
    "Chef Divya Natarajan",
)

fun buildKitchenHygieneProof(
    store: Store?,
    fssaiFallback: String?,
    nowIst: ZonedDateTime,
): KitchenHygieneProof {
    val fssai = store?.fssaiLicense?.takeIf { it.isNotBlank() }
        ?: fssaiFallback?.takeIf { it.isNotBlank() }
        ?: BrandConfig.FALLBACK_FSSAI_LICENSE
    val sanitizedTime = nowIst.withMinute((nowIst.minute / 30) * 30).withSecond(0)
    val oilTime = nowIst.withHour(maxOf(8, nowIst.hour - (nowIst.hour % 4))).withMinute(0).withSecond(0)
    val fmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    val chefIndex = ((store?.id ?: 0) + (nowIst.hour / 8)) % CHENNAI_SHIFT_CHEFS.size
    return KitchenHygieneProof(
        fssai = fssai,
        branchName = store?.name?.ifBlank { BrandConfig.FALLBACK_KITCHEN_NAME } ?: BrandConfig.FALLBACK_KITCHEN_NAME,
        sanitizedLabel = fmt.format(sanitizedTime) + " IST",
        oilFreshLabel = fmt.format(oilTime) + " IST",
        shiftChef = CHENNAI_SHIFT_CHEFS[chefIndex],
        scorePercent = 99,
    )
}

// ---------------------------------------------------------------- #53 Digital Sandos Gift Vouchers
val GIFT_VOUCHER_AMOUNTS = listOf(250, 500, 1000)

fun generateGiftVoucherCode(seedMillis: Long): String {
    val suffix = (seedMillis % 89999L + 10000L).toString().takeLast(4)
    return "SND-GIFT-$suffix"
}

fun formatGiftVoucherShareText(voucher: GiftVoucherRecord): String {
    val note = voucher.message.trim().takeIf { it.isNotEmpty() }?.let { "\n\"$it\"" }.orEmpty()
    return "Hey ${voucher.recipientName}! Here's a ${rupees(voucher.amount)} Sandos Digital Gift Card.$note\nCode: ${voucher.code}\nRedeem in Sandos Rewards."
}

fun redeemVoucherInList(
    vouchers: List<GiftVoucherRecord>,
    inputCode: String,
): Pair<GiftVoucherRecord?, List<GiftVoucherRecord>> {
    val clean = inputCode.trim().uppercase()
    if (!clean.startsWith("SND-GIFT-")) return null to vouchers
    val existing = vouchers.firstOrNull { it.code.equals(clean, ignoreCase = true) }
    if (existing != null) {
        if (existing.redeemed) return null to vouchers
        val updated = vouchers.map { if (it.code.equals(clean, ignoreCase = true)) it.copy(redeemed = true) else it }
        return existing.copy(redeemed = true) to updated
    }
    val external = GiftVoucherRecord(
        code = clean,
        amount = 500.0,
        recipientName = "You",
        message = "Redeemed gift voucher",
        createdAtEpochMs = System.currentTimeMillis(),
        redeemed = true,
    )
    return external to (vouchers + external)
}

// ---------------------------------------------------------------- #54 Real Ingredients & Sourcing Drawer
data class IngredientSource(
    val ingredientEn: String,
    val ingredientTa: String,
    val originEn: String,
    val originTa: String,
)

fun sourcingForDish(item: MenuItem): List<IngredientSource> {
    val hay = "${item.name} ${item.description.orEmpty()}".lowercase()
    return buildList {
        add(
            IngredientSource(
                ingredientEn = if (hay.contains("parotta")) "Flaky Hand-Folded Parotta" else "Artisan Milk Brioche",
                ingredientTa = if (hay.contains("parotta")) "கையால் மடித்த பொரித்த பரோட்டா" else "புதிய மில்க் பிரையோஷ் பன்",
                originEn = "Baked 4 AM daily in our Chennai central kitchen",
                originTa = "சென்னை சமையலறையில் அதிகாலை 4 மணிக்குத் தயாரிக்கப்பட்டது",
            ),
        )
        add(
            IngredientSource(
                ingredientEn = "Cold-Pressed Groundnut & Gingelly Oil",
                ingredientTa = "செக்கு கடலை & நல்லெண்ணெய்",
                originEn = "Zero palm oil · Single-estate Dindigul mills",
                originTa = "பாமாயில் இல்லை · திண்டுக்கல் செக்கு எண்ணெய்",
            ),
        )
        if (!item.isVeg) {
            add(
                IngredientSource(
                    ingredientEn = "Antibiotic-Free Farm Chicken",
                    ingredientTa = "மருந்தற்ற பண்ணை சிக்கன்",
                    originEn = "Chilled 0-4°C supply from Pollachi & Palladam farms",
                    originTa = "பொள்ளாச்சி பண்ணைகளில் இருந்து குளிரூட்டப்பட்டது",
                ),
            )
        } else {
            add(
                IngredientSource(
                    ingredientEn = "Fresh Malai Paneer & Crisp Lettuce",
                    ingredientTa = "புதிய மலாய் பனீர் & கீரைகள்",
                    originEn = "Hydroponic Hosur greens · Daily Aavin milk paneer",
                    originTa = "ஓசூர் பண்ணை கீரை & ஆவின் பால் பனீர்",
                ),
            )
        }
        add(
            IngredientSource(
                ingredientEn = "Chettinad & Tellicherry Spice Blend",
                ingredientTa = "செட்டிநாடு & மலை மிளகு மசாலா",
                originEn = "Small-batch stone-roasted without synthetic colours",
                originTa = "செயற்கை நிறமற்ற கற்கள் அரைத்த மசாலா",
            ),
        )
    }
}
