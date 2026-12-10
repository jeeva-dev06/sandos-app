package com.sandos.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sandos.app.data.CreationBody
import com.sandos.app.data.MenuItem
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.COMBO_FLAT_CAP
import com.sandos.app.domain.ComboPart
import com.sandos.app.domain.MAX_TAG_LENGTH
import com.sandos.app.domain.comboDiscount
import com.sandos.app.domain.comboSlots
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.invalidGroup
import com.sandos.app.domain.money
import com.sandos.app.domain.optionLabels
import com.sandos.app.domain.rupees
import com.sandos.app.domain.stockCap
import com.sandos.app.domain.toggleOption
import com.sandos.app.domain.unitPrice
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.DishImage
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.Stepper
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t

private val TIERS = listOf("BRONZE", "SILVER", "GOLD")

fun tierAllows(customerTier: String?, item: MenuItem): Boolean =
    TIERS.indexOf(customerTier ?: "BRONZE").coerceAtLeast(0) >= TIERS.indexOf(item.minLoyaltyTier).coerceAtLeast(0)

@Composable
fun displayName(item: MenuItem): String = item.nameTa?.takeIf { LocalLanguage.current == "ta" && it.isNotBlank() } ?: item.name

@Composable
fun displayDescription(item: MenuItem): String =
    (item.descriptionTa?.takeIf { LocalLanguage.current == "ta" && it.isNotBlank() } ?: item.description).orEmpty()

/** Variants, add-on groups (including spice level), kitchen tag and Save Creation. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DishSheet(
    app: AppModel,
    item: MenuItem,
    onDismiss: () -> Unit,
    onAdd: ((optionIds: List<Int>, tag: String?, quantity: Int) -> Unit)? = null,
) {
    val account by app.account.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    var selected by remember(item.id) {
        mutableStateOf(
            item.modifierGroups.filter { it.isRequired && it.maxSelect == 1 }
                .mapNotNull { g -> g.options.firstOrNull { it.isAvailable }?.id }.toSet(),
        )
    }
    var tag by remember(item.id) { mutableStateOf("") }
    var quantity by remember(item.id) { mutableIntStateOf(1) }
    val problem = invalidGroup(item, selected)
    val allowed = tierAllows(account.me?.loyaltyTier, item)
    val name = displayName(item)
    val savedText = t("menu.savedUsual")

    Sheet(onDismiss) {
        if (item.imageUrl != null) DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.fillMaxWidth().height(180.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            VegMark(item.isVeg)
            Spacer(Modifier.width(8.dp))
            Text(name, style = MaterialTheme.typography.titleLarge)
        }
        Text(displayDescription(item), color = colors.inkMuted)
        val facts = listOfNotNull(
            item.spiceLevel?.let { t("menu.spice", "n" to it.lowercase().replaceFirstChar(Char::uppercase)) },
            item.portionInfo,
            item.caloriesKcal?.let { "$it kcal" },
        ).joinToString(" · ")
        if (facts.isNotEmpty()) Text(facts, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
        if (item.allergens.isNotEmpty()) {
            Text(t("menu.allergens", "list" to item.allergens.joinToString()), style = MaterialTheme.typography.bodySmall, color = colors.amber)
        }
        item.modifierGroups.forEach { group ->
            val hint = when {
                group.isRequired -> t("menu.required")
                group.maxSelect > 1 -> t("menu.upTo", "n" to group.maxSelect)
                else -> ""
            }
            SectionTitle(if (hint.isEmpty()) group.name else "${group.name} · $hint")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                group.options.forEach { option ->
                    val delta = if (option.priceDelta != 0.0) "  +${rupees(option.priceDelta)}" else ""
                    Chip(option.name + delta, option.id in selected, { selected = toggleOption(group, selected, option.id) }, option.isAvailable)
                }
            }
        }
        Field(tag, { tag = it.take(MAX_TAG_LENGTH) }, t("menu.tag"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stepper(quantity, { quantity = (quantity + it).coerceIn(1, stockCap(item).coerceAtLeast(1)) }, quantity < stockCap(item))
            if (signedIn && onAdd == null) {
                SecondaryButton(t("menu.saveUsual"), {
                    val store = app.prefs.value.storeCode ?: return@SecondaryButton
                    app.account.saveCreation(CreationBody(store, tag.ifBlank { item.name }, item.id, selected.toList(), tag.ifBlank { null }), savedText)
                }, enabled = problem == null)
            }
        }
        if (problem != null) Text(t("menu.choose", "name" to problem.name), color = colors.nonVeg)
        if (!allowed) Text(t("menu.membersOnly", "tier" to item.minLoyaltyTier), color = colors.amber)
        PrimaryButton(
            if (item.isAvailable) t("menu.addToCart", "price" to rupees(money(unitPrice(item, selected) * quantity))) else t("menu.soldOut"),
            onClick = {
                val ids = selected.toList()
                if (onAdd != null) {
                    onAdd(ids, tag.ifBlank { null }, quantity)
                } else {
                    app.addToCart(
                        CartLine(
                            menuItemId = item.id, name = item.name, isVeg = item.isVeg, unitPrice = unitPrice(item, ids),
                            quantity = quantity, optionIds = ids, optionLabels = optionLabels(item, ids), itemTag = tag,
                        ),
                    )
                }
                onDismiss()
            },
            enabled = item.isAvailable && problem == null && allowed,
        )
    }
}

/** One main, one side and one beverage at a combo price. */
@Composable
fun ComboSheet(app: AppModel, onDismiss: () -> Unit) {
    val menu by app.menu.state.collectAsState()
    val catalog = menu.catalog ?: return
    val slots = comboSlots(catalog.categories)
    var picks by remember { mutableStateOf(mapOf<String, MenuItem>()) }
    val chosen = slots.mapNotNull { picks[it.key] }
    val discount = comboDiscount(chosen)
    val total = money(chosen.sumOf { effectivePrice(it) } - discount)
    val comboName = t("combo.name")

    Sheet(onDismiss) {
        Text(t("combo.title"), style = MaterialTheme.typography.titleLarge)
        Text(
            if (discount > 0) t("combo.save", "amount" to rupees(discount.toDouble()))
            else t("combo.hint", "amount" to rupees(COMBO_FLAT_CAP.toDouble())),
            color = if (discount > 0) colors.veg else colors.inkMuted,
        )
        slots.forEach { slot ->
            SectionTitle(t("combo.${slot.key}"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                catalog.items.filter { it.categoryId == slot.categoryId && it.isAvailable }.forEach { item ->
                    Chip("${displayName(item)} · ${rupees(effectivePrice(item))}", picks[slot.key]?.id == item.id, { picks = picks + (slot.key to item) })
                }
            }
        }
        PrimaryButton(
            t("menu.addToCart", "price" to rupees(total)),
            onClick = {
                app.addToCart(
                    CartLine(
                        name = comboName + ": " + chosen.joinToString(" + ") { it.name },
                        isVeg = chosen.all { it.isVeg },
                        unitPrice = total,
                        comboItems = chosen.map { ComboPart(it.id, it.name) },
                    ),
                )
                onDismiss()
            },
            enabled = chosen.size == 3,
        )
    }
}
