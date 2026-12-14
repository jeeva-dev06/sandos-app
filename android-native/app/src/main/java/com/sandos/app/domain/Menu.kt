package com.sandos.app.domain

import com.sandos.app.data.Category
import com.sandos.app.data.MenuItem
import com.sandos.app.data.ModifierGroup
import kotlin.math.roundToInt

fun money(value: Double): Double = Math.round(value * 100) / 100.0

/** Price after the dish's own discount. */
fun effectivePrice(item: MenuItem): Double =
    if (item.discountPercent <= 0) item.price else (item.price * (1 - item.discountPercent / 100)).roundToInt().toDouble()

fun unitPrice(item: MenuItem, optionIds: Collection<Int>): Double = money(
    effectivePrice(item) + item.modifierGroups.flatMap { it.options }.filter { it.id in optionIds }.sumOf { it.priceDelta },
)

fun optionLabels(item: MenuItem, optionIds: Collection<Int>): List<String> =
    item.modifierGroups.flatMap { it.options }.filter { it.id in optionIds }.map { it.name }

private fun minimumFor(group: ModifierGroup): Int = if (group.isRequired) maxOf(1, group.minSelect) else group.minSelect

/** The first add-on group whose selection breaks its limits, or null when everything is valid. */
fun invalidGroup(item: MenuItem, selected: Collection<Int>): ModifierGroup? = item.modifierGroups.firstOrNull { group ->
    val count = group.options.count { it.id in selected }
    count < minimumFor(group) || (group.maxSelect > 0 && count > group.maxSelect)
}

/** Single-choice groups swap the pick; multi-choice groups stop at their maximum. */
fun toggleOption(group: ModifierGroup, selected: Set<Int>, optionId: Int): Set<Int> {
    val inGroup = group.options.map { it.id }.filter { it in selected }
    return when {
        group.maxSelect == 1 -> if (optionId in selected && !group.isRequired) selected - optionId else selected - inGroup.toSet() + optionId
        optionId in selected -> selected - optionId
        group.maxSelect > 0 && inGroup.size >= group.maxSelect -> selected
        else -> selected + optionId
    }
}

enum class MenuFilter(val labelKey: String) { VEG("filter.veg"), BESTSELLER("filter.bestseller"), UNDER_199("filter.under199"), SPICY("filter.spicy") }

fun matches(item: MenuItem, filters: Set<MenuFilter>): Boolean = filters.all {
    when (it) {
        MenuFilter.VEG -> item.isVeg
        MenuFilter.BESTSELLER -> item.isBestseller
        MenuFilter.UNDER_199 -> effectivePrice(item) <= 199
        MenuFilter.SPICY -> item.spiceLevel == "SPICY" || item.spiceLevel == "MEDIUM"
    }
}

/** Every word must appear in the English or Tamil copy; name matches rank first. */
fun search(items: List<MenuItem>, query: String): List<MenuItem> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return items
    val terms = q.split(Regex("\\s+"))
    return items.filter { item ->
        val hay = listOfNotNull(item.name, item.description, item.nameTa, item.descriptionTa).joinToString(" ").lowercase()
        terms.all { it in hay }
    }.sortedByDescending { item ->
        val name = item.name.lowercase()
        (if (name.startsWith(q)) 3 else 0) + (if (q in name) 2 else 0) + (if (item.isBestseller) 1 else 0)
    }
}

// ---------------------------------------------------------------- combo builder
const val COMBO_FLAT_CAP = 65
const val COMBO_PERCENT = 0.25

data class ComboSlot(val key: String, val categoryId: Int)

private val SLOT_PATTERNS = listOf(
    "main" to Regex("burger|sandwich|wrap|main|pizza|roll|meal|biryani|rice|bowl|sando", RegexOption.IGNORE_CASE),
    "side" to Regex("side|fries|snack|starter|appeti|nugget|dessert", RegexOption.IGNORE_CASE),
    "beverage" to Regex("beverage|drink|shake|cooler|juice|coffee|tea|mocktail|soda|lassi", RegexOption.IGNORE_CASE),
)

fun comboSlots(categories: List<Category>): List<ComboSlot> {
    val sorted = categories.sortedBy { it.displayOrder }
    val used = mutableSetOf<Int>()
    val slots = mutableMapOf<String, ComboSlot>()
    for ((key, pattern) in SLOT_PATTERNS) {
        val category = sorted.firstOrNull { it.id !in used && pattern.containsMatchIn(it.name) } ?: continue
        used += category.id
        slots[key] = ComboSlot(key, category.id)
    }
    for ((key, _) in SLOT_PATTERNS) {
        if (key in slots) continue
        val category = sorted.firstOrNull { it.id !in used } ?: break
        used += category.id
        slots[key] = ComboSlot(key, category.id)
    }
    return SLOT_PATTERNS.mapNotNull { slots[it.first] }
}

/** Saving previewed once all three slots are filled. */
fun comboDiscount(picks: List<MenuItem>): Int =
    if (picks.size < 3) 0 else minOf(COMBO_FLAT_CAP, (picks.sumOf { effectivePrice(it) } * COMBO_PERCENT).roundToInt())
