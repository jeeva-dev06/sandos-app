package com.sandos.app.domain

import com.sandos.app.data.DirectSavings
import com.sandos.app.data.KitchenPulse
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Pairing
import com.sandos.app.data.YourUsual
import com.sandos.app.i18n.tr

/*
 * Pure helpers behind the v2.2 richness components (Your Usual, kitchen pulse, pairings,
 * direct savings, delay apology). Kept free of Compose so they are JVM-testable.
 */

/** The English or Tamil copy; Tamil only when the language is "ta" and the text is non-blank. */
fun localised(language: String, en: String, ta: String?): String =
    if (language == "ta" && !ta.isNullOrBlank()) ta else en

// ---------------------------------------------------------------- your usual
/** [lines] ready to add to the cart, and how many dishes of the usual could not be ordered. */
data class UsualAddResult(val lines: List<CartLine>, val skipped: Int)

private fun lineOf(item: MenuItem, quantity: Int) = CartLine(
    menuItemId = item.id, name = item.name, isVeg = item.isVeg, unitPrice = effectivePrice(item),
    quantity = quantity.coerceIn(1, MAX_ITEM_QTY),
)

/** Maps each dish of [usual] (by `dishId`) to an orderable catalog item at today's price; unavailable dishes are skipped and counted. */
fun usualCartLines(usual: YourUsual, catalogItems: List<MenuItem>): UsualAddResult {
    val lines = mutableListOf<CartLine>()
    var skipped = 0
    for (dish in usual.items) {
        val item = orderableDish(catalogItems, dish.dishId)
        if (item == null) skipped++ else lines += lineOf(item, dish.quantity)
    }
    return UsualAddResult(lines, skipped)
}

/** "2× Chicken Parotta Sando, Loaded Fries" in the current language. */
fun usualSummary(usual: YourUsual, language: String): String =
    usual.items.joinToString(", ") { dish ->
        val name = localised(language, dish.name, dish.nameTa)
        if (dish.quantity > 1) "${dish.quantity}× $name" else name
    }

// ---------------------------------------------------------------- kitchen pulse
/** The pill text: the server's label when set (Tamil one for "ta" when present), else built from the counts. */
fun kitchenPulseLabel(pulse: KitchenPulse, language: String): String {
    val server = localised(language, pulse.statusLabel.trim(), pulse.statusLabelTa.trim())
    if (server.isNotBlank()) return server
    val mins = pulse.estimatedPrepMins
    return when {
        pulse.activeOrdersCount <= 0 -> tr(language, "kitchen.pulseIdle", "m" to mins)
        pulse.activeOrdersCount == 1 -> tr(language, "kitchen.pulseOne", "m" to mins)
        else -> tr(language, "kitchen.pulse", "n" to pulse.activeOrdersCount, "m" to mins)
    }
}

/** LOW | MODERATE | BUSY, defaulting to LOW for anything else. */
fun kitchenLoad(pulse: KitchenPulse): String = pulse.loadLevel.uppercase().takeIf { it == "MODERATE" || it == "BUSY" } ?: "LOW"

// ---------------------------------------------------------------- pairings
/** The cart line for a suggested [pairing], or null when its dish is not orderable right now. */
fun pairingCartLine(pairing: Pairing, catalogItems: List<MenuItem>): CartLine? =
    orderableDish(catalogItems, pairing.dishId)?.let { lineOf(it, 1) }

// ---------------------------------------------------------------- direct savings
/** One line of the savings breakdown. */
data class SavingsRow(val labelKey: String, val amount: Double)

/** The non-zero parts of [savings], in display order. */
fun savingsRows(savings: DirectSavings): List<SavingsRow> = listOf(
    SavingsRow("savings.platformFee", savings.platformFeeSaved),
    SavingsRow("savings.menuMarkup", savings.menuMarkupSaved),
    SavingsRow("savings.deliveryMarkup", savings.deliveryMarkupSaved),
).filter { it.amount > 0 }

/** A v4.2 backend sends only the total, which has nothing to expand into. */
fun savingsExpandable(savings: DirectSavings): Boolean = savingsRows(savings).isNotEmpty()

/** "₹1,420 saved ordering direct", or null when there is nothing to show. */
fun lifetimeSavingsLabel(amount: Double, language: String): String? =
    if (amount <= 0) null else tr(language, "savings.lifetime", "amount" to rupees(amount))

// ---------------------------------------------------------------- delay apology
/** The server's message for English, else the localised copy. */
fun delayHeadline(apology: DelayApology, language: String): String =
    if (language == "en" && apology.message.isNotBlank()) apology.message.trim()
    else if (apology.amount > 0) tr(language, "delay.credit", "amount" to rupees(apology.amount))
    else tr(language, "delay.noCredit")
