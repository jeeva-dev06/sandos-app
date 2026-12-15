package com.sandos.app.domain

import com.sandos.app.data.Quote
import com.sandos.app.data.Store
import com.sandos.app.data.TaxSlab
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

val IST: ZoneId = ZoneOffset.ofHoursMinutes(5, 30)

fun parseTime(iso: String?): Instant? = iso?.let {
    try {
        OffsetDateTime.parse(it).toInstant()
    } catch (_: DateTimeParseException) {
        null
    }
}

fun toIstIso(at: Instant): String = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(at.atZone(IST).withNano(0))

fun clockLabel(at: Instant): String = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).format(at.atZone(IST))

fun dateTimeLabel(iso: String?): String =
    parseTime(iso)?.let { DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH).format(it.atZone(IST)) }.orEmpty()

/** `m:ss`, or `h:mm:ss` past an hour. */
fun countdown(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Rupees with Indian digit grouping; paise shown only when non-zero. */
fun rupees(amount: Double): String {
    val paise = Math.round(Math.abs(amount) * 100)
    val whole = (paise / 100).toString()
    val grouped = if (whole.length <= 3) {
        whole
    } else {
        whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
    }
    val fraction = if (paise % 100 == 0L) "" else ".%02d".format(paise % 100)
    return (if (amount < 0 && paise != 0L) "-" else "") + "₹" + grouped + fraction
}

// ---------------------------------------------------------------- kitchen snooze & schedule
data class Snooze(val until: Instant, val reason: String?) {
    fun secondsLeft(now: Instant): Long = (until.epochSecond - now.epochSecond).coerceAtLeast(0)
    fun isActive(now: Instant): Boolean = now.isBefore(until)
}

/** The branch's timed pause, if one is running. */
fun snoozeOf(store: Store?, now: Instant): Snooze? {
    val until = parseTime(store?.onlineOrdersPausedUntil) ?: return null
    return Snooze(until, store?.onlinePauseReason).takeIf { it.isActive(now) }
}

/** The first five-minute mark at least five minutes after the kitchen reopens. */
fun afterSnoozeSlot(snooze: Snooze): Instant {
    val earliest = snooze.until.epochSecond + 300
    return Instant.ofEpochSecond((earliest + 299) / 300 * 300)
}

sealed interface Schedule {
    data object Asap : Schedule
    data class Later(val minutes: Int) : Schedule
    data class At(val time: Instant) : Schedule
}

val SCHEDULE_OFFSETS = listOf(30, 45, 60)

fun scheduledFor(schedule: Schedule, now: Instant): String? = when (schedule) {
    Schedule.Asap -> null
    is Schedule.Later -> toIstIso(now.plusSeconds(schedule.minutes * 60L))
    is Schedule.At -> toIstIso(schedule.time)
}

/** The backend takes a pre-order only for a future time within the next 7 days (else a 422). */
const val MAX_SCHEDULE_DAYS = 7L

/**
 * False when a picked slot can no longer be sent: it has passed while checkout sat open, or lies past the
 * backend's 7-day window. ASAP and "in N minutes" are always fine (they are measured from the tap).
 */
fun scheduleInWindow(schedule: Schedule, now: Instant): Boolean = when (schedule) {
    is Schedule.At -> schedule.time.isAfter(now) && !schedule.time.isAfter(now.plusSeconds(MAX_SCHEDULE_DAYS * 86_400))
    else -> true
}

/** A paused kitchen only accepts orders scheduled for after it resumes. */
fun scheduleAllowed(schedule: Schedule, snooze: Snooze?, now: Instant): Boolean = when {
    snooze == null -> true
    schedule is Schedule.Asap -> false
    schedule is Schedule.Later -> !now.plusSeconds(schedule.minutes * 60L).isBefore(snooze.until)
    else -> !(schedule as Schedule.At).time.isBefore(snooze.until)
}

// ---------------------------------------------------------------- bill
data class BillRow(val labelKey: String, val amount: Double, val isSaving: Boolean = false)

fun billRows(quote: Quote): List<BillRow> = buildList {
    add(BillRow("checkout.itemTotal", quote.subtotal))
    fun saving(key: String, amount: Double) {
        if (amount > 0) add(BillRow(key, -amount, isSaving = true))
    }
    saving("bill.combo", quote.comboDiscount)
    saving("bill.offer", quote.offerDiscount)
    saving("bill.loyalty", quote.loyaltyDiscount)
    saving("bill.flash", quote.flashDropDiscount)
    saving("bill.mealPack", quote.mealPackDiscount)
    if (quote.deliveryFee > 0) add(BillRow("checkout.deliveryFee", quote.deliveryFee))
    if (quote.packagingFee > 0) add(BillRow("bill.packaging", quote.packagingFee))
    add(BillRow("bill.gst", money(quote.cgst + quote.sgst)))
}

fun payable(quote: Quote): Double = quote.amountPayable ?: quote.grandTotal

/** One row per GST rate (0%, 5%, 18% …), lowest first, merging service codes that share a rate. */
fun taxByRate(slabs: List<TaxSlab>): List<TaxSlab> = slabs.groupBy { it.gstRatePercent }.map { (rate, group) ->
    TaxSlab(
        sacCode = group.map { it.sacCode }.filter { it.isNotBlank() }.distinct().joinToString(", "),
        gstRatePercent = rate,
        taxableAmount = money(group.sumOf { it.taxableAmount }),
        cgst = money(group.sumOf { it.cgst }),
        sgst = money(group.sumOf { it.sgst }),
    )
}.sortedBy { it.gstRatePercent }

fun rateLabel(rate: Double): String = (if (rate % 1.0 == 0.0) rate.toInt().toString() else rate.toString()) + "%"

/** 0..1 progress towards free delivery. */
fun freeDeliveryProgress(subtotal: Double, threshold: Double): Float =
    if (threshold <= 0) 1f else (subtotal / threshold).toFloat().coerceIn(0f, 1f)

// ---------------------------------------------------------------- validation
object Validate {
    private val PHONE = Regex("^[6-9]\\d{9}$")
    private val PINCODE = Regex("^[1-9]\\d{5}$")
    private val GSTIN = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")
    private val TABLE = Regex("^[A-Za-z0-9-]{1,10}$")

    fun phone(v: String) = PHONE.matches(v)
    fun pincode(v: String) = PINCODE.matches(v)
    fun gstin(v: String) = GSTIN.matches(v.trim().uppercase())
    fun table(v: String) = TABLE.matches(v)
}

val DIP_OPTIONS = listOf("Garlic mayo", "Peri-peri", "Smoky BBQ", "Mint chutney", "Cheese dip")

/** The string key for a dip's label; the English value is what goes on the order and the kitchen ticket. */
val DIP_KEYS = mapOf(
    "Garlic mayo" to "dip.garlicMayo", "Peri-peri" to "dip.periPeri", "Smoky BBQ" to "dip.smokyBbq",
    "Mint chutney" to "dip.mintChutney", "Cheese dip" to "dip.cheese",
)
val DELIVERY_PRESETS = listOf("LEAVE_AT_SECURITY", "LEAVE_AT_DOOR", "NO_BELL", "CALL_ON_ARRIVAL", "HAND_TO_ME", "PET_AT_HOME")

fun paymentMethods(fulfillment: String): List<String> =
    if (fulfillment == "DELIVERY") listOf("COD", "ONLINE_UPI") else listOf("PAY_AT_PICKUP", "ONLINE_UPI")

// ---------------------------------------------------------------- tracker
val ACTIVE_STATUSES = setOf("NEW", "PREPARING", "READY", "OUT_FOR_DELIVERY")

fun timelineSteps(fulfillment: String): List<String> =
    if (fulfillment == "DELIVERY") listOf("NEW", "PREPARING", "READY", "OUT_FOR_DELIVERY", "COMPLETED")
    else listOf("NEW", "PREPARING", "READY", "COMPLETED")

/** Index of the current step, or -1 for a cancelled order. */
fun timelineIndex(status: String, fulfillment: String): Int = timelineSteps(fulfillment).indexOf(status)
