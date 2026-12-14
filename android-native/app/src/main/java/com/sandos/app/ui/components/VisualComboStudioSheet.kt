package com.sandos.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sandos.app.data.MenuItem
import com.sandos.app.domain.COMBO_FLAT_CAP
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.ComboPart
import com.sandos.app.domain.comboDiscount
import com.sandos.app.domain.comboSlots
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.money
import com.sandos.app.domain.rupees
import com.sandos.app.i18n.tr
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.screens.displayName
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

private val TraySize = 68.dp

/** The slot's tray label: Main / Side / Drink, falling back to the older `combo.{key}` copy. */
@Composable
private fun slotLabel(key: String): String {
    val language = LocalLanguage.current
    val studioKey = "studio.slot." + if (key == "beverage") "drink" else key
    return tr(language, studioKey).takeIf { it != studioKey } ?: t("combo.$key")
}

/**
 * Tactile combo builder: a three-slot tray that fills as dishes are picked, a live savings badge and a picker row per
 * slot. Uses the same slots, discount and cart line as the classic combo sheet, so the price is identical.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VisualComboStudioSheet(app: AppModel, onDismiss: () -> Unit) {
    val menu by app.menu.state.collectAsState()
    val catalog = menu.catalog ?: return
    val c = colors
    val haptic = LocalHapticFeedback.current
    val slots = comboSlots(catalog.categories)
    var picks by remember { mutableStateOf(mapOf<String, MenuItem>()) }
    val chosen = slots.mapNotNull { picks[it.key] }
    val discount = comboDiscount(chosen)
    val total = money(chosen.sumOf { effectivePrice(it) } - discount)
    val comboName = t("combo.name")
    val active = slots.firstOrNull { it.key !in picks }?.key
    val requesters = remember(slots.map { it.key }) { slots.associate { it.key to BringIntoViewRequester() } }
    LaunchedEffect(active) { active?.let { requesters[it]?.bringIntoView() } }

    Sheet(
        onDismiss,
        header = {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("studio.title"), style = MaterialTheme.typography.headlineSmall, color = c.ink)
                Text(t("studio.subtitle"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        },
        footer = {
            PrimaryButton(
                t("studio.add", "price" to rupees(total)),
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
                enabled = chosen.size == slots.size && slots.size == 3,
            )
        },
    ) {
        Tray(slots.map { it.key }, picks, active, app) { key ->
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            picks = picks - key
        }
        SavingsBadge(discount)
        slots.forEachIndexed { index, slot ->
            val pick = picks[slot.key]
            val focused = slot.key == active
            Column(Modifier.bringIntoViewRequester(requesters.getValue(slot.key)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(slotLabel(slot.key), trailing = {
                    when {
                        pick != null -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.veg, modifier = Modifier.size(20.dp))
                        focused -> Text(t("studio.step", "n" to index + 1), style = MaterialTheme.typography.labelMedium, color = c.accent)
                    }
                })
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 8.dp)) {
                    items(catalog.items.filter { it.categoryId == slot.categoryId && it.isAvailable }, key = { it.id }) { item ->
                        StudioPick(app, item, pick?.id == item.id) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            picks = picks + (slot.key to item)
                        }
                    }
                }
            }
        }
    }
}

/** Dashed circles joined by dashed connectors; a picked dish pops into its circle. Tapping a filled circle clears it. */
@Composable
private fun Tray(keys: List<String>, picks: Map<String, MenuItem>, active: String?, app: AppModel, onClear: (String) -> Unit) {
    val c = colors
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Top) {
        keys.forEachIndexed { i, key ->
            if (i > 0) {
                val lineColor = if (picks[keys[i - 1]] != null) c.accent else c.hairline
                Box(
                    Modifier.weight(1f).padding(top = TraySize / 2).height(2.dp).drawBehind {
                        drawLine(lineColor, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3f, pathEffect = dash)
                    },
                )
            }
            val pick = picks[key]
            Column(Modifier.width(TraySize), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val outline = if (key == active) c.accent else c.hairline
                Box(
                    Modifier.size(TraySize).clip(CircleShape)
                        .then(if (pick != null) Modifier.clickable { onClear(key) } else Modifier)
                        .drawBehind {
                            if (pick == null) drawCircle(outline, style = Stroke(3f, pathEffect = dash), radius = size.minDimension / 2 - 2f)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Crossfade(pick, label = "slot") { dish ->
                        if (dish == null) {
                            Text(slotLabel(key), style = MaterialTheme.typography.labelMedium, color = c.inkMuted, textAlign = TextAlign.Center)
                        } else {
                            val scale by animateFloatAsState(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow), label = "pop")
                            Box(Modifier.size(TraySize).scale(scale)) {
                                DishImage(app.mediaUrl(dish.imageUrl), dish.name, Modifier.size(TraySize), shape = CircleShape)
                                Icon(
                                    Icons.Rounded.CheckCircle, contentDescription = null, tint = c.veg,
                                    modifier = Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(Color.White),
                                )
                            }
                        }
                    }
                }
                Text(
                    pick?.name ?: slotLabel(key), style = MaterialTheme.typography.labelSmall,
                    color = if (pick != null) c.ink else c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** "Combo saves ₹75" with a rolling number once the combo is complete, otherwise the hint. */
@Composable
private fun SavingsBadge(discount: Int) {
    val c = colors
    val shown by animateIntAsState(discount, label = "saves")
    val full = discount > 0
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (full) c.vegTint else c.cardSunken).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.Savings, contentDescription = null, tint = if (full) c.veg else c.inkMuted, modifier = Modifier.size(22.dp))
        Text(
            if (full) t("studio.saves", "amount" to rupees(shown.toDouble())) else t("studio.hint", "amount" to rupees(COMBO_FLAT_CAP.toDouble())),
            style = numeric(14, FontWeight.ExtraBold), color = if (full) c.veg else c.inkMuted,
        )
    }
}

@Composable
private fun StudioPick(app: AppModel, item: MenuItem, selected: Boolean, onClick: () -> Unit) {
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
