package com.sandos.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.PriceCheck
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sandos.app.data.Catalog
import com.sandos.app.data.Store
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.features.CravingMood
import com.sandos.app.domain.features.HomeFilters
import com.sandos.app.domain.features.RAIL_FILTERS
import com.sandos.app.domain.features.filterHomeMenu
import com.sandos.app.domain.features.happyHourCode
import com.sandos.app.domain.features.headerStatus
import com.sandos.app.domain.features.isPromoApplied
import com.sandos.app.i18n.tr
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.components.FitText
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PulseDot
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.ToggleRow
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.shortBranchName
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t
import kotlin.math.abs
import kotlin.math.roundToInt

/** Icon and tint for each vibe, shared by the rail chip and the Vibes sheet. */
@Composable
internal fun vibeLook(mood: CravingMood): Pair<ImageVector, Color> {
    val c = colors
    return when (mood) {
        CravingMood.SPICY_FIERY -> Icons.Rounded.LocalFireDepartment to c.nonVeg
        CravingMood.HIGH_PROTEIN -> Icons.Rounded.FitnessCenter to c.ink
        CravingMood.RAINY_COMFORT -> Icons.Rounded.Umbrella to c.amber
        CravingMood.UNDER_250_FILLING -> Icons.Rounded.Savings to c.veg
    }
}

/**
 * Row B of Home: dietary and quick filters plus one "Vibes ▾" chip, with a "Clear (n)" chip in front
 * whenever anything is switched on. Replaces the old filter row, mood row and True Price chip.
 */
@Composable
internal fun SmartFilterRail(
    filters: HomeFilters,
    hasDietaryPrefs: Boolean,
    onToggle: (MenuFilter) -> Unit,
    onToggleExpress: () -> Unit,
    onToggleDietary: () -> Unit,
    onVibes: () -> Unit,
    onClear: () -> Unit,
) {
    val c = colors
    LazyRow(
        Modifier.padding(top = 6.dp, bottom = 10.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (filters.hasActiveFilters) {
            item(key = "clear") {
                val a11y = t("filters.clearA11y")
                Row(
                    Modifier.height(32.dp).clip(PillShape).background(c.ink).clickable(role = Role.Button, onClick = onClear)
                        .semantics { contentDescription = a11y }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = c.canvas, modifier = Modifier.size(14.dp))
                    Text(t("filters.clear", "n" to filters.activeCount), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.canvas)
                }
            }
        }
        RAIL_FILTERS.forEach { f ->
            item(key = f.name) {
                val on = f in filters.filters
                when (f) {
                    MenuFilter.VEG -> Chip(t(f.labelKey), on, { onToggle(f) }, height = 32.dp, leading = { VegMark(true, 12.dp) })
                    MenuFilter.BESTSELLER -> Chip(t(f.labelKey), on, { onToggle(f) }, icon = Icons.Rounded.Star, iconTint = c.star, height = 32.dp)
                    MenuFilter.UNDER_199 -> Chip(t(f.labelKey), on, { onToggle(f) }, icon = Icons.Rounded.Savings, iconTint = c.veg, height = 32.dp)
                    MenuFilter.SPICY -> Chip(t(f.labelKey), on, { onToggle(f) }, icon = Icons.Rounded.LocalFireDepartment, iconTint = c.nonVeg, height = 32.dp)
                }
            }
            if (f == MenuFilter.VEG) {
                item(key = "express") {
                    Chip(t("express.chip"), filters.expressOnly, onToggleExpress, icon = Icons.Rounded.Bolt, iconTint = c.amber, height = 32.dp)
                }
            }
        }
        if (hasDietaryPrefs) {
            item(key = "diet") {
                Chip(t("diet.filterChip"), filters.dietaryOnly, onToggleDietary, icon = Icons.Rounded.VerifiedUser, iconTint = c.veg, height = 32.dp)
            }
        }
        item(key = "vibes") { VibesChip(filters.mood, onVibes) }
    }
}

/** "Vibes ▾", or the chosen vibe's name with a dot badge once one is on. */
@Composable
private fun VibesChip(mood: CravingMood?, onClick: () -> Unit) {
    val c = colors
    val on = mood != null
    val bg by animateColorAsState(if (on) c.accentTint else c.card, label = "vibesBg")
    val edge by animateColorAsState(if (on) c.accent else c.hairline, label = "vibesEdge")
    Row(
        Modifier.height(32.dp).clip(PillShape).background(bg).border(1.dp, edge, PillShape)
            .clickable(role = Role.Button, onClick = onClick).padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (mood != null) {
            val (icon, tint) = vibeLook(mood)
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        }
        Text(
            if (mood != null) t(mood.labelKey) else t("filters.vibes"),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold),
            color = if (on) c.accent else c.ink, maxLines = 1,
        )
        if (on) Box(Modifier.size(6.dp).clip(CircleShape).background(c.accent))
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = if (on) c.accent else c.inkMuted, modifier = Modifier.size(16.dp))
    }
}

/**
 * The Vibes bottom sheet: one tap picks a vibe (tap again or "Any vibe" to turn it off). Each row shows how
 * many dishes it would leave with the other filters kept, so a vibe never leads to a dead end by surprise.
 */
@Composable
internal fun VibesSheet(
    catalog: Catalog?,
    filters: HomeFilters,
    truePriceMode: Boolean,
    onPick: (CravingMood?) -> Unit,
    onToggleTruePrice: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = colors
    val haptic = LocalHapticFeedback.current
    Sheet(onDismiss) {
        Text(t("filters.vibesTitle"), style = MaterialTheme.typography.titleLarge)
        Text(t("filters.vibesSub"), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
        val anyCount = remember(catalog, filters) { filterHomeMenu(catalog, filters.copy(mood = null)).size }
        VibeRow(Icons.Rounded.CheckCircle, c.inkMuted, t("filters.vibeOff"), anyCount, filters.mood == null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onPick(null)
            onDismiss()
        }
        CravingMood.entries.forEach { mood ->
            val (icon, tint) = vibeLook(mood)
            val count = remember(catalog, filters, mood) { filterHomeMenu(catalog, filters.copy(mood = mood)).size }
            VibeRow(icon, tint, t(mood.labelKey), count, filters.mood == mood) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPick(if (filters.mood == mood) null else mood)
                onDismiss()
            }
        }
        Text(t("filters.display"), style = MaterialTheme.typography.labelLarge, color = c.inkMuted, modifier = Modifier.padding(top = 6.dp))
        ToggleRow(t("truePrice.pill"), truePriceMode, { onToggleTruePrice() }, subtitle = t("filters.truePriceSub"), icon = Icons.Rounded.PriceCheck)
    }
}

@Composable
private fun VibeRow(icon: ImageVector, tint: Color, label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val c = colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
            .background(if (selected) c.accentTint else c.card)
            .border(1.dp, if (selected) c.accent else c.hairline, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBadge(icon, tint = tint, background = c.cardSunken, size = 34.dp, iconSize = 18.dp)
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 2)
        Text(
            if (count == 1) t("filters.showingOne") else t("filters.showing", "n" to count),
            style = MaterialTheme.typography.labelMedium, color = if (count == 0) c.amber else c.inkMuted,
        )
        if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
    }
}

/** The header's single status line: "~25 min · Kitchen quick · ₹0 platform fee". */
@Composable
internal fun HeaderStatusLine(store: Store, catalog: Catalog?, mode: String, onClick: () -> Unit) {
    val c = colors
    val status = headerStatus(store, catalog, mode) ?: return
    val tint = when (status.load) {
        "BUSY" -> c.nonVeg
        "MODERATE" -> c.amber
        else -> c.veg
    }
    val a11y = t("status.open")
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = a11y },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PulseDot(tint, 6.dp)
        Spacer(Modifier.width(2.dp))
        // When the full line does not fit, the fee note goes first (the info sheet repeats it), then the pace.
        val eta = status.etaMins?.let { t("status.eta", "n" to it) }
        val pace = t("status.pace.${status.load}")
        FitText(
            listOf(listOfNotNull(eta, pace, t("status.fee")), listOfNotNull(eta, pace), listOfNotNull(eta ?: pace))
                .map { it.joinToString(" · ") },
            MaterialTheme.typography.labelMedium, c.inkMuted, minScale = 0.9f,
        )
    }
}

/** Opened from the header status line: the live kitchen state and why ordering direct is better. */
@Composable
internal fun DirectInfoSheet(store: Store?, catalog: Catalog?, mode: String, onDismiss: () -> Unit) {
    val c = colors
    Sheet(onDismiss) {
        if (store != null) {
            Text(t("direct.kitchenNow", "branch" to shortBranchName(store.name)), style = MaterialTheme.typography.titleLarge)
            SandosCard(padding = 14.dp) { HeaderStatusLine(store, catalog, mode) {} }
        }
        Text(t("direct.title"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 4.dp))
        listOf(
            Icons.Rounded.Savings to "direct.noFee",
            Icons.Rounded.Verified to "direct.livePrices",
            Icons.Rounded.SupportAgent to "direct.support",
        ).forEach { (icon, key) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(icon, tint = c.veg, background = c.vegTint, size = 34.dp, iconSize = 18.dp)
                Text(t(key), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * Happy Hour as a slim pill above the cart bar instead of a heavy shelf. "Apply HAPPY15" stores the code on
 * the cart (re-quoting it when the cart has items) and confirms on screen; swipe sideways or tap ✕ to hide it.
 */
@Composable
internal fun HappyHourPill(app: AppModel, visible: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val c = colors
    val v45 by app.v45.state.collectAsState()
    val cart by app.cart.state.collectAsState()
    val language = LocalLanguage.current
    val haptic = LocalHapticFeedback.current
    val hh = v45.storeLive?.happyHour
    val code = happyHourCode(hh)
    AnimatedVisibility(
        visible = visible && hh != null && hh.liveNow,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier,
    ) {
        hh ?: return@AnimatedVisibility
        val applied = code != null && isPromoApplied(cart.options.offerCode, cart.quote, code)
        var drag by remember { mutableFloatStateOf(0f) }
        val fade by animateFloatAsState(1f - (abs(drag) / 600f).coerceIn(0f, 0.7f), label = "pillFade")
        val shape = PillShape
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(46.dp)
                .offset { IntOffset(drag.roundToInt(), 0) }.alpha(fade)
                .draggable(
                    rememberDraggableState { delta -> drag += delta },
                    Orientation.Horizontal,
                    onDragStopped = { if (abs(drag) > 220f) onDismiss() else drag = 0f },
                )
                .clip(shape).background(c.elevated).border(1.dp, if (applied) c.veg.copy(alpha = 0.5f) else c.hairline, shape)
                .padding(start = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconBadge(Icons.Rounded.LocalOffer, tint = c.accent, background = c.accentTint, size = 34.dp, iconSize = 16.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    t("happy.live", "percent" to hh.discountPercent),
                    style = MaterialTheme.typography.labelLarge, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (applied) {
                    Text(t("promo.inCart"), style = MaterialTheme.typography.labelSmall, color = c.veg, maxLines = 1)
                }
            }
            if (code != null) {
                if (applied) {
                    Row(
                        Modifier.height(32.dp).clip(PillShape).background(c.vegTint).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.veg, modifier = Modifier.size(14.dp))
                        Text(code, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.veg)
                    }
                } else {
                    Box(
                        Modifier.height(32.dp).clip(PillShape).background(c.accent)
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val stored = app.cart.applyPromo(code)
                                if (stored != null) {
                                    app.deps.notice.value = tr(language, "promo.applied", "code" to stored, "percent" to hh.discountPercent)
                                }
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(t("promo.apply", "code" to code), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.onAccent, maxLines = 1)
                    }
                }
            }
            val hide = t("promo.dismiss")
            Box(
                Modifier.size(32.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onDismiss).semantics { contentDescription = hide },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}
