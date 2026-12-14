package com.sandos.app.domain

import com.sandos.app.data.ComboItemIn
import com.sandos.app.data.LineModifiersInput
import com.sandos.app.data.MenuItem
import com.sandos.app.data.OrderLineInput
import kotlinx.serialization.Serializable

const val MAX_ITEM_QTY = 20
const val MAX_TAG_LENGTH = 40
const val MAX_KITCHEN_NOTE = 300

@Serializable data class ComboPart(val menuItemId: Int, val name: String, val quantity: Int = 1)

@Serializable
data class CartLine(
    val menuItemId: Int? = null,
    val name: String,
    val isVeg: Boolean = true,
    val unitPrice: Double,
    val quantity: Int = 1,
    val optionIds: List<Int> = emptyList(),
    val optionLabels: List<String> = emptyList(),
    val itemTag: String? = null,
    val comboItems: List<ComboPart> = emptyList(),
    /** Voice orders: MILD | MEDIUM | SPICY, sent as `modifiers.spiceLevel`. */
    val spiceLevel: String? = null,
    /** Voice orders: a KOT note, sent as `modifiers.kitchenNote`. */
    val kitchenNote: String? = null,
) {
    val isCombo: Boolean get() = comboItems.isNotEmpty()

    /** Lines with the same dish, options and tag merge into one. */
    val key: String
        get() {
            val tag = normaliseTag(itemTag).orEmpty()
            return if (isCombo) {
                "combo|" + comboItems.map { "${it.menuItemId}x${it.quantity}" }.sorted().joinToString("+") + "|$tag"
            } else {
                "item|$menuItemId|${optionIds.sorted().joinToString(",")}|$tag" + modifierKey()
            }
        }

    private fun modifierKey(): String {
        val spice = spiceLevel.orEmpty()
        val note = kitchenNote.orEmpty().trim()
        return if (spice.isEmpty() && note.isEmpty()) "" else "|$spice|$note"
    }

    /** Units of each menu item consumed by one of this line. */
    fun units(): Map<Int, Int> = if (isCombo) {
        comboItems.groupBy { it.menuItemId }.mapValues { entry -> entry.value.sumOf { it.quantity } }
    } else {
        menuItemId?.let { mapOf(it to 1) } ?: emptyMap()
    }
}

fun normaliseTag(tag: String?): String? =
    tag.orEmpty().trim().replace(Regex("\\s+"), " ").take(MAX_TAG_LENGTH).ifEmpty { null }

fun stockCap(item: MenuItem?): Int = item?.stockCount?.coerceIn(0, MAX_ITEM_QTY) ?: MAX_ITEM_QTY

fun quantityOf(lines: List<CartLine>, menuItemId: Int): Int =
    lines.sumOf { (it.units()[menuItemId] ?: 0) * it.quantity }

/** How many more of [line] fit within each dish's stock cap. */
fun remainingFor(lines: List<CartLine>, line: CartLine, capOf: (Int) -> Int): Int {
    val units = line.units()
    if (units.isEmpty()) return 0
    return units.minOf { (id, per) -> (capOf(id) - quantityOf(lines, id)) / per }.coerceAtLeast(0)
}

fun addLine(lines: List<CartLine>, line: CartLine, capOf: (Int) -> Int = { MAX_ITEM_QTY }): List<CartLine> {
    val clean = line.copy(itemTag = normaliseTag(line.itemTag))
    val add = minOf(clean.quantity, remainingFor(lines, clean, capOf))
    if (add <= 0) return lines
    val index = lines.indexOfFirst { it.key == clean.key }
    return if (index < 0) {
        lines + clean.copy(quantity = add)
    } else {
        lines.mapIndexed { i, l -> if (i == index) l.copy(quantity = l.quantity + add) else l }
    }
}

fun changeQuantity(lines: List<CartLine>, key: String, delta: Int, capOf: (Int) -> Int = { MAX_ITEM_QTY }): List<CartLine> {
    val line = lines.firstOrNull { it.key == key } ?: return lines
    val allowed = if (delta > 0) minOf(delta, remainingFor(lines, line, capOf)) else delta
    val next = line.quantity + allowed
    return if (next <= 0) lines.filterNot { it.key == key } else lines.map { if (it.key == key) it.copy(quantity = next) else it }
}

fun cartCount(lines: List<CartLine>): Int = lines.sumOf { it.quantity }

/** On-screen preview only; the server quote is authoritative. */
fun previewTotal(lines: List<CartLine>): Double = money(lines.sumOf { it.unitPrice * it.quantity })

fun toOrderLines(lines: List<CartLine>): List<OrderLineInput> = lines.map { line ->
    val tag = normaliseTag(line.itemTag).orEmpty()
    if (line.isCombo) {
        OrderLineInput(
            quantity = line.quantity,
            tag = tag,
            isCombo = true,
            comboItems = line.comboItems.map { ComboItemIn(it.menuItemId, it.quantity) },
        )
    } else {
        val spice = line.spiceLevel?.trim().orEmpty()
        val note = line.kitchenNote?.trim().orEmpty().take(MAX_KITCHEN_NOTE)
        OrderLineInput(
            menuItemId = line.menuItemId, quantity = line.quantity, optionIds = line.optionIds.distinct(), tag = tag,
            modifiers = if (spice.isEmpty() && note.isEmpty()) null else LineModifiersInput(spice.ifEmpty { null }, note.ifEmpty { null }),
        )
    }
}
