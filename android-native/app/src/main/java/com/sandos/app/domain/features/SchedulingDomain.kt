package com.sandos.app.domain.features

import com.sandos.app.data.Order
import com.sandos.app.domain.IST
import com.sandos.app.domain.parseTime
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * v4.6.1 kitchen scheduling (sandos-backend services/kitchen_schedule.py, mirrored in the iOS app's
 * src/domain/scheduling.ts):
 *  - orderType: STANDARD (cooked now), SCHEDULED (a slot the customer booked), BULK (a confirmed catering order);
 *  - kitchenQueue: UPCOMING while the kitchen holds the order for later, ACTIVE once released to prep;
 *  - prepStartAt: when the kitchen starts it (slot minus 45 min for SCHEDULED, 120 min for BULK);
 *  - an order booked for a later business day carries a pre-order token "#P-0001" instead of "#S-…".
 */

const val PREORDER_PREFIX = "#P-"

/** The order's type, STANDARD for older servers or any value this build does not know. */
fun orderTypeOf(order: Order): String = when (order.orderType.trim().uppercase()) {
    "SCHEDULED" -> "SCHEDULED"
    "BULK" -> "BULK"
    else -> "STANDARD"
}

/** Waiting in the kitchen's upcoming lane: the kitchen has not started it, so it is not "preparing". */
fun isUpcoming(order: Order): Boolean =
    order.kitchenQueue.equals("UPCOMING", ignoreCase = true) && order.status == "NEW"

fun isPreorderToken(token: String): Boolean = token.trim().removePrefix("#").uppercase().startsWith("P-")

/** "#P-0001", "#S-005": always exactly one leading '#'. */
fun displayToken(token: String): String = "#" + token.trim().removePrefix("#")

/** The Bulk / Scheduled badge key, or null for an order cooked now. */
fun orderTypeBadgeKey(order: Order): String? = when (orderTypeOf(order)) {
    "SCHEDULED" -> "order.type.SCHEDULED"
    "BULK" -> "order.type.BULK"
    else -> null
}

/** The status line key: "Scheduled" while upcoming, otherwise the kitchen status. */
fun statusKey(order: Order): String = if (isUpcoming(order)) "tracker.status.UPCOMING" else "tracker.status.${order.status}"

private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val DAY_TIME = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH)

/** "12:30 PM" today, "Tue 16 Dec, 12:30 PM" on any other IST day. */
fun slotLabel(at: Instant, now: Instant = Instant.now()): String {
    val day = at.atZone(IST).toLocalDate()
    return (if (day == now.atZone(IST).toLocalDate()) TIME else DAY_TIME).format(at.atZone(IST))
}

/** The scheduled slot label, or null without a slot. */
fun scheduledSlotLabel(order: Order, now: Instant = Instant.now()): String? = parseTime(order.scheduledFor)?.let { slotLabel(it, now) }

/** When the kitchen starts an upcoming order, or null when it is not upcoming / the server did not say. */
fun prepStartLabel(order: Order, now: Instant = Instant.now()): String? =
    if (!isUpcoming(order)) null else parseTime(order.prepStartAt)?.let { slotLabel(it, now) }

/** ETA and live progress are for orders the kitchen is cooking: never for one it holds for later. */
fun showsLiveEta(order: Order): Boolean = !isUpcoming(order)
