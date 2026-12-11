package com.sandos.app.domain

import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order

data class Reorder(val lines: List<CartLine>, val skipped: Int)

/** Rebuilds a past order against today's menu, using current prices and skipping what is gone (and any freebie). */
fun reorder(order: Order, menu: List<MenuItem>): Reorder {
    val byId = menu.associateBy { it.id }
    var skipped = 0
    // A Today's Offer freebie is earned again (or not) by the new cart; it is never re-added at full price.
    val lines = order.items.filterNot { it.isFreebie }.mapNotNull { past ->
        val line = if (past.isCombo) {
            val parts = past.comboItems.map { it to byId[it.id] }
            if (parts.size < 2 || parts.any { it.second?.isAvailable != true }) {
                null
            } else {
                val dishes = parts.map { it.second!! }
                CartLine(
                    name = past.name,
                    isVeg = dishes.all { it.isVeg },
                    unitPrice = money(parts.sumOf { effectivePrice(it.second!!) * it.first.quantity } - comboDiscount(dishes)),
                    quantity = past.quantity,
                    itemTag = past.itemTag,
                    comboItems = parts.map { ComboPart(it.first.id, it.second!!.name, it.first.quantity) },
                )
            }
        } else {
            val item = past.menuItemId?.let { byId[it] }?.takeIf { it.isAvailable }
            if (item == null) {
                null
            } else {
                val wanted = (past.modifiers.addOns + listOfNotNull(past.modifiers.selectedFlavor)).toSet()
                val picked = item.modifierGroups.flatMap { it.options }.filter { it.name in wanted && it.isAvailable }.map { it.id }
                if (invalidGroup(item, picked) != null) {
                    null
                } else {
                    CartLine(
                        menuItemId = item.id,
                        name = item.name,
                        isVeg = item.isVeg,
                        unitPrice = unitPrice(item, picked),
                        quantity = past.quantity,
                        optionIds = picked,
                        optionLabels = optionLabels(item, picked),
                        itemTag = past.itemTag,
                    )
                }
            }
        }
        if (line == null) skipped++
        line
    }
    return Reorder(lines, skipped)
}
