package com.sandos.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LunchDining
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sandos.app.data.CreationBody
import com.sandos.app.data.MenuItem
import com.sandos.app.data.ModifierGroup
import com.sandos.app.domain.COMBO_FLAT_CAP
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.ComboPart
import com.sandos.app.domain.MAX_TAG_LENGTH
import com.sandos.app.domain.comboDiscount
import com.sandos.app.domain.comboSlots
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.features.conflictingAllergens
import com.sandos.app.domain.features.hardLockedAllergenConflicts
import com.sandos.app.domain.features.matchesDietaryPassport
import com.sandos.app.domain.features.preferredSpiceOptionId
import com.sandos.app.domain.features.truePriceAmount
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
import com.sandos.app.ui.components.HairlineDivider
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.Stepper
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.features.AllergenHardLockDialog
import com.sandos.app.ui.features.ChennaiSpiceMeter
import com.sandos.app.ui.features.DishStoryModal
import com.sandos.app.ui.features.InteractiveSandoBuilder
import com.sandos.app.ui.features.RealIngredientsDrawer
import com.sandos.app.ui.features.VerifiedPhotosStrip
import com.sandos.app.ui.features.activeDietaryPrefs
import com.sandos.app.ui.ratingLabel
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

private val TIERS = listOf("BRONZE", "SILVER", "GOLD")

fun tierAllows(customerTier: String?, item: MenuItem): Boolean =
    TIERS.indexOf(customerTier ?: "BRONZE").coerceAtLeast(0) >= TIERS.indexOf(item.minLoyaltyTier).coerceAtLeast(0)

@Composable
fun displayName(item: MenuItem): String = item.nameTa?.takeIf { LocalLanguage.current == "ta" && it.isNotBlank() } ?: item.name

@Composable
fun displayDescription(item: MenuItem): String =
    (item.descriptionTa?.takeIf { LocalLanguage.current == "ta" && it.isNotBlank() } ?: item.description).orEmpty()

private val TAG_PRESETS = listOf("tag.mom", "tag.lessSpicy", "tag.extraCrispy", "tag.noOnion")

private fun isSpiceGroup(group: ModifierGroup) = group.maxSelect == 1 && group.name.contains("spice", ignoreCase = true)

/** Edge-to-edge hero photo with a scrim, a drag pill and a frosted close button. */
@Composable
private fun SheetHero(height: androidx.compose.ui.unit.Dp, onClose: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().height(height)) {
        content()
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.28f), 0.3f to Color.Transparent, 1f to Color.Transparent)))
        Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(width = 36.dp, height = 4.dp).clip(PillShape).background(Color.White.copy(alpha = 0.8f)))
        val close = t("common.close")
        Box(
            Modifier.align(Alignment.TopEnd).padding(12.dp).size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.38f))
                .clickable(onClick = onClose).semantics { contentDescription = close },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
    }
}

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
    val features by app.deps.featurePrefs.state.collectAsState()
    val (dietPrefs, defaultSpice) = activeDietaryPrefs(app)
    val c = colors
    var showStory by remember(item.id) { mutableStateOf(false) }
    var selected by remember(item.id, defaultSpice) {
        mutableStateOf(
            item.modifierGroups.filter { it.isRequired && it.maxSelect == 1 }
                .mapNotNull { g ->
                    preferredSpiceOptionId(g, defaultSpice) ?: g.options.firstOrNull { it.isAvailable }?.id
                }.toSet(),
        )
    }
    var tag by remember(item.id) { mutableStateOf("") }
    var quantity by remember(item.id) { mutableIntStateOf(1) }
    val problem = invalidGroup(item, selected)
    val allowed = tierAllows(account.me?.loyaltyTier, item)
    val name = displayName(item)
    val savedText = t("menu.savedUsual")
    val tagPresets = TAG_PRESETS.map { t(it) }
    val dietMatch = remember(item.id, dietPrefs) { matchesDietaryPassport(item, dietPrefs) }
    val allergenConflicts = remember(item.id, dietPrefs) { conflictingAllergens(item, dietPrefs) }
    val hardLockConflicts = remember(item.id, features.allergenHardLockEnabled, features.lockedAllergens) {
        hardLockedAllergenConflicts(item, features.allergenHardLockEnabled, features.lockedAllergens)
    }
    var showHardLockConfirm by remember(item.id) { mutableStateOf(false) }
    val displayPrice = truePriceAmount(effectivePrice(item), features.truePriceMode)

    val add = {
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
    }
    val triggerAdd = {
        if (hardLockConflicts.isNotEmpty()) showHardLockConfirm = true else add()
    }

    Sheet(
        onDismiss,
        header = {
            SheetHero(if (item.imageUrl != null) 250.dp else 150.dp, onDismiss) {
                DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.fillMaxSize(), shape = RectangleShape, scrim = true)
                Row(
                    Modifier.align(Alignment.BottomStart).padding(14.dp)
                        .clip(PillShape).background(Color.Black.copy(alpha = 0.56f))
                        .clickable { showStory = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(t("story.badge"), style = MaterialTheme.typography.labelMedium, color = Color.White)
                }
            }
        },
        footer = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (item.isAvailable) {
                    Stepper(quantity, { quantity = (quantity + it).coerceIn(1, stockCap(item).coerceAtLeast(1)) }, quantity < stockCap(item))
                }
                PrimaryButton(
                    if (item.isAvailable) t("menu.addToCart", "price" to rupees(truePriceAmount(money(unitPrice(item, selected) * quantity), features.truePriceMode))) else t("menu.soldOut"),
                    onClick = triggerAdd,
                    modifier = Modifier.weight(1f),
                    enabled = item.isAvailable && problem == null && allowed,
                )
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VegMark(item.isVeg, 16.dp)
            if (item.isBestseller) MicroBadge(t("menu.bestseller"), c.amber, c.amberTint, Icons.Rounded.Star)
            if (item.ratingCount > 0) MicroBadge("${ratingLabel(item.ratingAvg)} · ${t("menu.ratings", "n" to item.ratingCount)}", c.veg, c.vegTint, Icons.Rounded.Star)
            if (dietMatch) MicroBadge(t("diet.matches"), c.veg, c.vegTint, Icons.Rounded.VerifiedUser)
        }
        Text(name, style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(rupees(displayPrice), style = numeric(18, FontWeight.ExtraBold))
            if (item.discountPercent > 0) {
                Text(rupees(truePriceAmount(item.price, features.truePriceMode)), style = numeric(14, FontWeight.Medium), color = c.inkMuted, textDecoration = TextDecoration.LineThrough)
                MicroBadge(t("menu.percentOff", "n" to item.discountPercent.toInt()), c.veg, c.vegTint)
            }
            if (features.truePriceMode) {
                MicroBadge(t("truePrice.badge"), c.accent, c.accentTint)
            }
        }
        val description = displayDescription(item)
        if (description.isNotBlank()) Text(description, style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)

        val facts = listOfNotNull(
            item.spiceLevel?.let { Icons.Rounded.LocalFireDepartment to t("menu.spice", "n" to it.lowercase().replaceFirstChar(Char::uppercase)) },
            item.portionInfo?.let { Icons.Rounded.Restaurant to it },
            item.caloriesKcal?.let { Icons.Rounded.Bolt to "$it kcal" },
            item.proteinG?.takeIf { it > 0 }?.let { Icons.Rounded.Star to t("dish.proteinBadge", "g" to it.toInt()) },
        )
        if (facts.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                facts.forEach { (icon, text) -> MicroBadge(text, c.ink, c.cardSunken, icon) }
            }
        }
        ChennaiSpiceMeter(item)
        if (item.modifierGroups.isNotEmpty() || item.name.contains("sando", ignoreCase = true) || item.name.contains("parotta", ignoreCase = true) || item.name.contains("burger", ignoreCase = true)) {
            InteractiveSandoBuilder(item, optionLabels(item, selected.toList()))
        }
        RealIngredientsDrawer(item)
        VerifiedPhotosStrip(item.verifiedPhotos, app.mediaUrl)
        if (allergenConflicts.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.nonVegTint).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.nonVeg, modifier = Modifier.size(18.dp))
                Text(t("diet.allergenWarn", "list" to allergenConflicts.joinToString()), style = MaterialTheme.typography.bodySmall, color = c.nonVeg)
            }
        }
        if (item.allergens.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.amberTint).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
                Text(t("menu.allergens", "list" to item.allergens.joinToString()), style = MaterialTheme.typography.bodySmall, color = c.amber)
            }
        }

        item.modifierGroups.forEach { group ->
            SandosCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(group.name, style = MaterialTheme.typography.titleMedium)
                        if (group.maxSelect > 1) Text(t("menu.upTo", "n" to group.maxSelect), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                    if (group.isRequired) MicroBadge(t("menu.required"), c.accent, c.accentTint) else MicroBadge(t("menu.optional"), c.inkMuted, c.cardSunken)
                }
                if (isSpiceGroup(group)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.options.forEachIndexed { index, option ->
                            val delta = if (option.priceDelta != 0.0) "  +${rupees(option.priceDelta)}" else ""
                            Chip(
                                option.name + delta, option.id in selected, { selected = toggleOption(group, selected, option.id) }, option.isAvailable,
                                height = 40.dp,
                                leading = {
                                    Row {
                                        repeat((index + 1).coerceAtMost(3)) {
                                            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = c.nonVeg, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                },
                            )
                        }
                    }
                } else {
                    Column {
                        group.options.forEachIndexed { index, option ->
                            val on = option.id in selected
                            val single = group.maxSelect == 1
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = option.isAvailable, role = if (single) Role.RadioButton else Role.Checkbox) {
                                        selected = toggleOption(group, selected, option.id)
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    when {
                                        single && on -> Icons.Rounded.RadioButtonChecked
                                        single -> Icons.Rounded.RadioButtonUnchecked
                                        on -> Icons.Rounded.CheckBox
                                        else -> Icons.Rounded.CheckBoxOutlineBlank
                                    },
                                    contentDescription = null,
                                    tint = if (on) c.accent else c.inkMuted.copy(alpha = if (option.isAvailable) 1f else 0.4f),
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    option.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                                    color = if (option.isAvailable) c.ink else c.inkMuted, modifier = Modifier.weight(1f),
                                )
                                if (option.priceDelta != 0.0) {
                                    Text("+${rupees(option.priceDelta)}", style = numeric(14, FontWeight.SemiBold), color = if (on) c.ink else c.inkMuted)
                                }
                            }
                            if (index < group.options.lastIndex) HairlineDivider(start = 34.dp)
                        }
                    }
                }
            }
        }

        SandosCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("menu.tagTitle"), style = MaterialTheme.typography.titleMedium)
                    Text(t("menu.tagHint"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tagPresets) { preset ->
                    Chip(preset, tag.trim() == preset, { tag = if (tag.trim() == preset) "" else preset.take(MAX_TAG_LENGTH) }, height = 32.dp)
                }
            }
            Field(tag, { tag = it.take(MAX_TAG_LENGTH) }, t("menu.tag"))
        }

        if (problem != null) Text(t("menu.choose", "name" to problem.name), style = MaterialTheme.typography.bodySmall, color = c.nonVeg)
        if (!allowed) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.amber, modifier = Modifier.size(16.dp))
                Text(t("menu.membersOnly", "tier" to item.minLoyaltyTier), style = MaterialTheme.typography.bodySmall, color = c.amber)
            }
        }
        if (signedIn && onAdd == null && problem == null) {
            TextAction(t("menu.saveUsual"), {
                val store = app.prefs.value.storeCode ?: return@TextAction
                app.account.saveCreation(CreationBody(store, tag.ifBlank { item.name }, item.id, selected.toList(), tag.ifBlank { null }), savedText)
            }, icon = Icons.Rounded.BookmarkBorder)
        }
    }
    if (showStory) {
        DishStoryModal(
            app = app,
            item = item,
            truePriceMode = features.truePriceMode,
            onAddAndClose = {
                if (problem == null && allowed && item.isAvailable) {
                    add()
                    showStory = false
                } else {
                    showStory = false
                }
            },
            onDismiss = { showStory = false },
        )
    }
    if (showHardLockConfirm) {
        AllergenHardLockDialog(
            dishName = name,
            conflicts = hardLockConflicts,
            onCancel = { showHardLockConfirm = false },
            onOverrideConfirm = {
                showHardLockConfirm = false
                add()
            },
        )
    }
}

/** One main, one side and one beverage at a combo price. */
@Composable
fun ComboSheet(app: AppModel, onDismiss: () -> Unit) {
    val menu by app.menu.state.collectAsState()
    val catalog = menu.catalog ?: return
    val c = colors
    val slots = comboSlots(catalog.categories)
    var picks by remember { mutableStateOf(mapOf<String, MenuItem>()) }
    val chosen = slots.mapNotNull { picks[it.key] }
    val discount = comboDiscount(chosen)
    val total = money(chosen.sumOf { effectivePrice(it) } - discount)
    val comboName = t("combo.name")

    Sheet(
        onDismiss,
        header = {
            SheetHero(156.dp, onDismiss) {
                Box(Modifier.fillMaxSize().background(c.accentGradient)) {
                    Column(Modifier.align(Alignment.BottomStart).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.LunchDining, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                        Text(t("combo.title"), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Text(
                            if (discount > 0) t("combo.save", "amount" to rupees(discount.toDouble()))
                            else t("combo.hint", "amount" to rupees(COMBO_FLAT_CAP.toDouble())),
                            style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.92f),
                        )
                    }
                    Text(
                        "${chosen.size}/${slots.size}", style = numeric(14, FontWeight.ExtraBold), color = c.accent,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).clip(PillShape).background(Color.White).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        },
        footer = {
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
        },
    ) {
        slots.forEach { slot ->
            val pick = picks[slot.key]
            SectionTitle(t("combo.${slot.key}"), trailing = {
                if (pick != null) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.veg, modifier = Modifier.size(20.dp))
            })
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 8.dp)) {
                items(catalog.items.filter { it.categoryId == slot.categoryId && it.isAvailable }, key = { it.id }) { item ->
                    ComboPick(app, item, pick?.id == item.id) { picks = picks + (slot.key to item) }
                }
            }
        }
    }
}

@Composable
private fun ComboPick(app: AppModel, item: MenuItem, selected: Boolean, onClick: () -> Unit) {
    val c = colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.width(124.dp).clip(shape).background(c.card)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.hairline, shape)
            .clickable(onClick = onClick),
    ) {
        Box {
            DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.fillMaxWidth().height(84.dp), shape = RectangleShape)
            if (selected) {
                Icon(
                    Icons.Rounded.CheckCircle, contentDescription = null, tint = c.accent,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(Color.White),
                )
            }
        }
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.padding(top = 2.dp)) { VegMark(item.isVeg, 12.dp) }
                Text(displayName(item), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.heightIn(min = 32.dp))
            }
            Text(rupees(effectivePrice(item)), style = numeric(13, FontWeight.ExtraBold), color = if (selected) c.accent else c.ink)
        }
    }
}
