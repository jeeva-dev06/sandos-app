package com.sandos.app.ui.features

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LunchDining
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SoupKitchen
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.Store
import com.sandos.app.data.features.GiftVoucherRecord
import com.sandos.app.data.features.HygieneProofResponse
import com.sandos.app.data.features.LunchSubscriptionBody
import com.sandos.app.data.features.VoucherPurchaseBody
import com.sandos.app.data.features.VoucherRedeemBody
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.IST
import com.sandos.app.domain.Schedule
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.features.ChennaiWeatherMood
import com.sandos.app.domain.features.GIFT_VOUCHER_AMOUNTS
import com.sandos.app.domain.features.KitchenHygieneProof
import com.sandos.app.domain.features.OFFICE_LUNCH_SLOTS
import com.sandos.app.domain.features.availableInvoiceMonths
import com.sandos.app.domain.features.buildKitchenHygieneProof
import com.sandos.app.domain.features.bulkCateringDiscountPercent
import com.sandos.app.domain.features.bulkCateringEstimatedSaving
import com.sandos.app.domain.features.canModifyLunchDrop
import com.sandos.app.domain.features.formatGiftVoucherShareText
import com.sandos.app.domain.features.generateGiftVoucherCode
import com.sandos.app.domain.features.generateMealPlannerSlots
import com.sandos.app.domain.features.happyHourDiscountPercent
import com.sandos.app.domain.features.happyHourDishes
import com.sandos.app.domain.features.isLunchDropSkipped
import com.sandos.app.domain.features.nextLunchDropDate
import com.sandos.app.domain.features.nightOwlBoxPrice
import com.sandos.app.domain.features.nightOwlCandidates
import com.sandos.app.domain.features.ordersInMonth
import com.sandos.app.domain.features.redeemVoucherInList
import com.sandos.app.domain.features.runningTabEstimatedTax
import com.sandos.app.domain.features.sourcingForDish
import com.sandos.app.domain.features.truePriceAmount
import com.sandos.app.domain.features.weatherShelfDishes
import com.sandos.app.domain.rupees
import com.sandos.app.i18n.tr
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.DishImage
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.HairlineDivider
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Segmented
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.components.ToggleRow
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.components.softShadow
import com.sandos.app.ui.screens.displayName
import com.sandos.app.ui.shareText
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------- #42 Office Lunch Subscriptions
@Composable
fun OfficeLunchSummaryCard(app: AppModel, onOpenSheet: () -> Unit) {
    val features by app.deps.featurePrefs.state.collectAsState()
    val cfg = features.lunchSchedule
    val c = colors
    SandosCard(
        color = if (cfg.enabled) c.vegTint else null,
        border = if (cfg.enabled) c.veg.copy(alpha = 0.35f) else null,
        onClick = onOpenSheet,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.LunchDining, tint = c.veg, background = if (cfg.enabled) c.card else c.vegTint)
            Column(Modifier.weight(1f)) {
                Text(t("lunch.title"), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (cfg.enabled && cfg.dishName.isNotBlank()) {
                        t("lunch.activeSub", "slot" to cfg.slotLabel, "dish" to cfg.dishName, "place" to cfg.addressLabel)
                    } else {
                        t("lunch.sub")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
            }
            TextAction(t("checkout.change"), onOpenSheet)
        }
    }
}

@Composable
fun OfficeLunchSheet(app: AppModel, onDismiss: () -> Unit) {
    val features by app.deps.featurePrefs.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    val scope = rememberCoroutineScope()
    val language = LocalLanguage.current
    val c = colors
    val current = features.lunchSchedule
    val availableDishes = remember(menu.catalog) { menu.catalog?.items.orEmpty().filter { it.isAvailable }.take(8) }
    var enabled by remember { mutableStateOf(current.enabled) }
    var slot by remember { mutableStateOf(current.slotLabel.ifBlank { OFFICE_LUNCH_SLOTS[1] }) }
    var dishId by remember { mutableStateOf(current.dishId ?: availableDishes.firstOrNull()?.id) }
    var dishName by remember { mutableStateOf(current.dishName.ifBlank { availableDishes.firstOrNull()?.name.orEmpty() }) }
    var place by remember { mutableStateOf(current.addressLabel.ifBlank { "Work" }) }
    var skippedDate by remember { mutableStateOf(current.skippedIsoDate) }

    val nowIst = remember { ZonedDateTime.now(IST) }
    val nextDrop = remember(nowIst) { nextLunchDropDate(nowIst) }
    val canModify = remember(nextDrop, nowIst) { canModifyLunchDrop(nextDrop, nowIst) }
    val nextDropLabel = remember(nextDrop) { nextDrop.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)) }

    Sheet(onDismiss, footer = {
        PrimaryButton(t("profile.save"), onClick = {
            val next = current.copy(
                enabled = enabled,
                slotLabel = slot,
                dishId = dishId,
                dishName = dishName,
                addressLabel = place,
                skippedIsoDate = skippedDate,
            )
            app.deps.featurePrefs.update { it.copy(lunchSchedule = next) }
            scope.launch {
                runCatching {
                    app.deps.api.syncLunchSubscription(
                        LunchSubscriptionBody(
                            enabled = enabled,
                            slotLabel = slot,
                            dishId = dishId,
                            dishName = dishName,
                            addressLabel = place,
                            skippedIsoDate = skippedDate,
                        ),
                    )
                }
            }
            app.deps.notice.value = tr(language, "lunch.saved")
            onDismiss()
        })
    }) {
        Text(t("lunch.title"), style = MaterialTheme.typography.titleLarge)
        Text(t("lunch.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
        ToggleRow(t("lunch.enable"), enabled, { enabled = it }, icon = Icons.Rounded.CalendarMonth)
        Text(t("lunch.slot"), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OFFICE_LUNCH_SLOTS.forEach { s -> Chip(s, slot == s, { slot = s }) }
        }
        Text(t("lunch.place"), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Work", "Home").forEach { lbl ->
                Chip(t("label.$lbl"), place == lbl, { place = lbl })
            }
        }
        if (availableDishes.isNotEmpty()) {
            Text(t("lunch.dish"), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                availableDishes.forEach { item ->
                    Chip(displayName(item), dishId == item.id, {
                        dishId = item.id
                        dishName = item.name
                    }, leading = { VegMark(item.isVeg, 12.dp) })
                }
            }
        }
        SandosCard(color = c.amberTint, border = c.amber.copy(alpha = 0.3f), padding = 12.dp) {
            Text(t("lunch.nextDrop", "date" to nextDropLabel), style = MaterialTheme.typography.titleSmall)
            if (isLunchDropSkipped(current.copy(skippedIsoDate = skippedDate), nextDrop)) {
                MicroBadge(t("lunch.skippedBadge", "date" to nextDropLabel), c.amber, c.card)
            } else if (canModify) {
                SecondaryButton(
                    t("lunch.skipBtn"),
                    { skippedDate = nextDrop.toString() },
                    Modifier.fillMaxWidth(),
                )
            } else {
                Text(t("lunch.cutoffClosed"), style = MaterialTheme.typography.bodySmall, color = c.amber)
            }
        }
    }
}

// ---------------------------------------------------------------- #43 Bulk Catering Mode
@Composable
fun BulkCateringCard(
    totalQty: Int,
    subtotal: Double,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val c = colors
    val discountPct = bulkCateringDiscountPercent(totalQty)
    val estSaving = bulkCateringEstimatedSaving(subtotal, totalQty)
    val active = enabled || discountPct > 0
    SandosCard(
        color = if (active) c.accentTint else null,
        border = if (active) c.accent.copy(alpha = 0.35f) else null,
    ) {
        ToggleRow(
            title = t("bulk.title"),
            checked = active,
            onChange = onToggle,
            subtitle = t("bulk.sub"),
            icon = Icons.Rounded.Groups,
        )
        if (discountPct > 0) {
            MicroBadge(
                t("bulk.unlocked", "percent" to discountPct, "amount" to rupees(estSaving)),
                c.veg,
                c.vegTint,
                Icons.Rounded.Verified,
            )
            Text(t("bulk.packHint"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
        } else if (enabled) {
            Text(t("bulk.packHint"), style = MaterialTheme.typography.bodySmall, color = c.accent)
        }
    }
}

// ---------------------------------------------------------------- #44 Off-Peak Happy Hour Shelf
@Composable
fun HappyHourShelf(
    app: AppModel,
    items: List<MenuItem>,
    truePriceMode: Boolean,
    onOpenDish: (MenuItem) -> Unit,
) {
    val c = colors
    val featured = remember(items) { happyHourDishes(items) }
    if (featured.isEmpty()) return
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconBadge(Icons.Rounded.LocalOffer, tint = c.onAccent, background = c.amber, size = 30.dp, iconSize = 16.dp)
            Column(Modifier.weight(1f)) {
                Text(t("happy.title", "percent" to 15), style = MaterialTheme.typography.titleMedium)
                Text(t("happy.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(featured, key = { "hh-${it.id}" }) { item ->
                val pct = happyHourDiscountPercent(item)
                val base = effectivePrice(item)
                val hhPrice = truePriceAmount(base * (1.0 - pct / 100.0), truePriceMode)
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.width(168.dp).softShadow(2.dp, shape).clip(shape).background(c.card)
                        .border(1.dp, c.hairline, shape).clickable { onOpenDish(item) }.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box {
                        DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.fillMaxWidth().height(84.dp), shape = RoundedCornerShape(10.dp))
                        Box(Modifier.align(Alignment.TopStart).padding(6.dp).clip(PillShape).background(c.amber).padding(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("-$pct%", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VegMark(item.isVeg, 12.dp)
                        Text(displayName(item), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(rupees(hhPrice), style = numeric(13, FontWeight.ExtraBold), color = c.accent)
                        Text(rupees(truePriceAmount(base, truePriceMode)), style = numeric(11), color = c.inkMuted, textDecoration = TextDecoration.LineThrough)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- #45 Pre-Order Meal Planner Sheet
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealPlannerSheet(
    snoozeUntil: Instant?,
    selectedInstant: Instant?,
    onSelect: (Schedule.At) -> Unit,
    onDismiss: () -> Unit,
) {
    val nowIst = remember { ZonedDateTime.now(IST) }
    val slots = remember(nowIst, snoozeUntil) { generateMealPlannerSlots(nowIst, snoozeUntil) }
    var tab by remember { mutableStateOf(if (slots.any { !it.isTomorrow }) "TODAY" else "TOMORROW") }
    val filtered = remember(slots, tab) { slots.filter { if (tab == "TOMORROW") it.isTomorrow else !it.isTomorrow } }
    val c = colors

    Sheet(onDismiss) {
        Text(t("planner.title"), style = MaterialTheme.typography.titleLarge)
        Segmented(
            options = listOf("TODAY" to t("planner.today"), "TOMORROW" to t("planner.tomorrow")),
            selected = tab,
            onSelect = { tab = it },
            height = 40.dp,
        )
        if (filtered.isEmpty()) {
            Text(t("planner.empty"), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.forEach { slot ->
                    val on = selectedInstant == slot.instant
                    Chip(slot.label, on, {
                        onSelect(Schedule.At(slot.instant))
                        onDismiss()
                    }, icon = Icons.Rounded.Schedule)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- #46 Curbside Bike/Car Pickup Card
@Composable
fun CurbsidePickupCard(
    vehicleTag: String,
    onVehicleChange: (String) -> Unit,
) {
    val c = colors
    SandosCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.DirectionsCar, tint = c.accent, background = c.accentTint, size = 34.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("curbside.title"), style = MaterialTheme.typography.titleSmall)
                if (vehicleTag.isNotBlank()) {
                    MicroBadge(t("curbside.badge", "vehicle" to vehicleTag), c.veg, c.vegTint)
                }
            }
        }
        Field(vehicleTag, { onVehicleChange(it.take(48)) }, t("curbside.hint"))
    }
}

// ---------------------------------------------------------------- #47 Weather-Aware Dynamic Hero Shelf
private data class WeatherShelfVisual(
    val title: String,
    val sub: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: Color,
    val tintBg: Color,
)

@Composable
fun WeatherHeroShelf(
    app: AppModel,
    items: List<MenuItem>,
    mood: ChennaiWeatherMood,
    override: String?,
    truePriceMode: Boolean,
    onSetOverride: (String?) -> Unit,
    onOpenDish: (MenuItem) -> Unit,
) {
    val c = colors
    val picks = remember(items, mood) { weatherShelfDishes(items, mood) }
    if (picks.isEmpty()) return
    val visual = when (mood) {
        ChennaiWeatherMood.HOT -> WeatherShelfVisual(t("weather.hotTitle"), t("weather.hotSub"), Icons.Rounded.WbSunny, c.amber, c.amberTint)
        ChennaiWeatherMood.RAINY -> WeatherShelfVisual(t("weather.rainyTitle"), t("weather.rainySub"), Icons.Rounded.Umbrella, c.accent, c.accentTint)
        ChennaiWeatherMood.BREEZY -> WeatherShelfVisual(t("weather.breezyTitle"), t("weather.breezySub"), Icons.Rounded.AutoAwesome, c.veg, c.vegTint)
    }
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(visual.icon, tint = visual.tint, background = visual.tintBg, size = 34.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(visual.title, style = MaterialTheme.typography.titleMedium)
                Text(visual.sub, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        Row(Modifier.padding(horizontal = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(t("weather.modeAuto"), override == null, { onSetOverride(null) }, height = 28.dp)
            Chip(t("weather.modeHot"), override == "HOT", { onSetOverride("HOT") }, height = 28.dp)
            Chip(t("weather.modeRainy"), override == "RAINY", { onSetOverride("RAINY") }, height = 28.dp)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(picks, key = { "wx-${it.id}" }) { item ->
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.width(156.dp).softShadow(2.dp, shape).clip(shape).background(c.card)
                        .border(1.dp, c.hairline, shape).clickable { onOpenDish(item) }.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.fillMaxWidth().height(78.dp), shape = RoundedCornerShape(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VegMark(item.isVeg, 12.dp)
                        Text(displayName(item), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(rupees(truePriceAmount(effectivePrice(item), truePriceMode)), style = numeric(13, FontWeight.ExtraBold), color = c.accent)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- #48 Dine-In Open Running Tab
@Composable
fun DineInRunningTabCard(
    app: AppModel,
    order: Order,
    hasCartItems: Boolean,
) {
    val c = colors
    val table = order.tableNumber?.takeIf { it.isNotBlank() } ?: "Table"
    val estTax = runningTabEstimatedTax(order.subtotal)
    val settledMsg = t("tab.settleSent")
    SandosCard(color = c.accentTint, border = c.accent.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Restaurant, tint = c.onAccent, background = c.accent, size = 36.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("tab.title"), style = MaterialTheme.typography.titleSmall)
                Text(
                    t("tab.sub", "table" to table, "amount" to rupees(order.grandTotal), "tax" to rupees(estTax)),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasCartItems) {
                PrimaryButton(
                    t("tab.sendCurrentCart"),
                    { app.cart.addToOrder(order.id) { app.orders.track(order.id) } },
                    Modifier.weight(1f),
                    icon = Icons.Rounded.AddShoppingCart,
                )
            } else {
                SecondaryButton(
                    t("tab.addMore"),
                    {
                        app.deps.featurePrefs.update { it.copy(dineInTabOrderId = order.id) }
                        app.go(Routes.HOME)
                    },
                    Modifier.weight(1f),
                    icon = Icons.Rounded.Add,
                )
            }
            SecondaryButton(
                t("tab.settle"),
                { app.orders.settleDineInTab(order.id, settledMsg) },
                Modifier.weight(1f),
                icon = Icons.Rounded.PointOfSale,
            )
        }
    }
}

// ---------------------------------------------------------------- #49 Last-Hour Zero-Waste Night Owl Box
@Composable
fun NightOwlBoxBanner(
    app: AppModel,
    items: List<MenuItem>,
    onAddBox: (MenuItem, Double) -> Unit,
) {
    val c = colors
    val lead = remember(items) { nightOwlCandidates(items).firstOrNull() } ?: return
    val orig = effectivePrice(lead)
    val boxPrice = nightOwlBoxPrice(orig)
    SandosCard(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        color = Color(0xFF1F1A2E),
        border = c.star.copy(alpha = 0.45f),
        padding = 14.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.NightsStay, tint = Color(0xFFFFD58A), background = Color.White.copy(alpha = 0.12f), size = 40.dp, iconSize = 22.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(t("nightOwl.title"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = Color.White)
                Text(t("nightOwl.sub"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                Text("${displayName(lead)} · ${rupees(orig)} → ${rupees(boxPrice)}", style = MaterialTheme.typography.labelMedium, color = Color(0xFFFFD58A))
            }
        }
        PrimaryButton(
            t("nightOwl.cta", "price" to rupees(boxPrice)),
            onClick = { onAddBox(lead, boxPrice) },
            icon = Icons.Rounded.Eco,
        )
    }
}

// ---------------------------------------------------------------- #50 Auto Low-Bandwidth Basement Lite Banner
@Composable
fun BasementLiteBanner(onTurnOff: () -> Unit) {
    val c = colors
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
            .clip(RoundedCornerShape(10.dp)).background(c.amberTint).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.SignalCellularAlt, contentDescription = null, tint = c.amber, modifier = Modifier.size(16.dp))
        Text(t("lite.banner"), style = MaterialTheme.typography.labelMedium, color = c.amber, modifier = Modifier.weight(1f))
        TextAction(t("lite.turnOff"), onTurnOff)
    }
}

// ---------------------------------------------------------------- #51 Monthly Corporate GST Invoice Bundle Card
@Composable
fun GstMonthlyBundleCard(
    orders: List<Order>,
    busy: Boolean,
    onExport: (YearMonth, List<Order>) -> Unit,
) {
    val c = colors
    val nowIst = remember { ZonedDateTime.now(IST) }
    val months = remember(orders, nowIst) { availableInvoiceMonths(orders, nowIst) }
    var selected by remember(months) { mutableStateOf(months.first()) }
    val matching = remember(orders, selected) { ordersInMonth(orders, selected) }
    val fmt = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH) }

    SandosCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Business, tint = c.accent, background = c.accentTint, size = 34.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("gstBundle.title"), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (matching.isNotEmpty()) t("gstBundle.sub", "n" to matching.size)
                    else t("gstBundle.empty", "month" to selected.format(fmt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            months.forEach { ym ->
                Chip(ym.format(fmt), selected == ym, { selected = ym }, height = 32.dp)
            }
        }
        SecondaryButton(
            text = if (busy) t("gstBundle.exporting") else t("gstBundle.export"),
            onClick = { onExport(selected, matching) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy && matching.isNotEmpty(),
            icon = Icons.Rounded.FolderZip,
        )
    }
}

// ---------------------------------------------------------------- #52 Live Kitchen Hygiene & Chef Proof Card + Sheet
@Composable
fun KitchenHygieneProofCard(
    app: AppModel,
    store: Store?,
    fssaiFallback: String?,
) {
    val c = colors
    val nowIst = remember { ZonedDateTime.now(IST) }
    var remote by remember(store?.code) { mutableStateOf<HygieneProofResponse?>(null) }
    LaunchedEffect(store?.code) {
        remote = runCatching { app.deps.api.kitchenHygiene(store?.code) }.getOrNull()
    }
    val local = remember(store, fssaiFallback, nowIst) { buildKitchenHygieneProof(store, fssaiFallback, nowIst) }
    val proof = remember(local, remote) {
        val r = remote ?: return@remember local
        KitchenHygieneProof(
            fssai = r.fssaiLicense.ifBlank { local.fssai },
            branchName = local.branchName,
            sanitizedLabel = r.sanitizedAtIst.ifBlank { local.sanitizedLabel },
            oilFreshLabel = r.oilChangedAtIst.ifBlank { local.oilFreshLabel },
            shiftChef = r.shiftChef.ifBlank { local.shiftChef },
            scorePercent = if (r.hygieneScore > 0) r.hygieneScore else local.scorePercent,
        )
    }
    SandosCard(color = c.vegTint, border = c.veg.copy(alpha = 0.3f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.SoupKitchen, tint = c.veg, background = c.card, size = 36.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("hygiene.title"), style = MaterialTheme.typography.titleSmall, color = c.veg)
                Text(proof.branchName, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            MicroBadge("${proof.scorePercent}%", c.onAccent, c.veg)
        }
        Text(t("hygiene.fssai", "n" to proof.fssai), style = MaterialTheme.typography.bodySmall)
        Text(t("hygiene.sanitized", "time" to proof.sanitizedLabel), style = MaterialTheme.typography.bodySmall)
        Text(t("hygiene.oil", "time" to proof.oilFreshLabel), style = MaterialTheme.typography.bodySmall)
        Text(t("hygiene.chef", "name" to proof.shiftChef), style = MaterialTheme.typography.labelMedium, color = c.veg)
    }
}

@Composable
fun KitchenHygieneSheet(
    app: AppModel,
    store: Store?,
    fssaiFallback: String?,
    onDismiss: () -> Unit,
) {
    Sheet(onDismiss) {
        KitchenHygieneProofCard(app, store, fssaiFallback)
    }
}

// ---------------------------------------------------------------- #53 Digital Sandos Gift Vouchers
@Composable
fun GiftVouchersSection(app: AppModel) {
    val features by app.deps.featurePrefs.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val language = LocalLanguage.current
    val c = colors
    var selectedAmt by remember { mutableIntStateOf(500) }
    var recipient by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var redeemInput by remember { mutableStateOf("") }

    SandosCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.CardGiftcard, tint = c.accent, background = c.accentTint, size = 36.dp, iconSize = 20.dp)
            Column(Modifier.weight(1f)) {
                Text(t("voucher.title"), style = MaterialTheme.typography.titleMedium)
                Text(t("voucher.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GIFT_VOUCHER_AMOUNTS.forEach { amt ->
                Chip(rupees(amt.toDouble()), selectedAmt == amt, { selectedAmt = amt })
            }
        }
        Field(recipient, { recipient = it.take(60) }, t("voucher.recipient"))
        Field(note, { note = it.take(120) }, t("voucher.message"))
        PrimaryButton(
            t("voucher.mintShare"),
            onClick = {
                val cleanRecipient = recipient.trim().ifEmpty { "Friend" }
                val cleanNote = note.trim()
                val now = System.currentTimeMillis()
                scope.launch {
                    val serverResp = runCatching {
                        app.deps.api.purchaseGiftVoucher(VoucherPurchaseBody(selectedAmt.toDouble(), cleanRecipient, cleanNote))
                    }.getOrNull()
                    val code = serverResp?.code?.takeIf { it.isNotBlank() } ?: generateGiftVoucherCode(now)
                    val voucher = GiftVoucherRecord(
                        code = code,
                        amount = selectedAmt.toDouble(),
                        recipientName = cleanRecipient,
                        message = cleanNote,
                        createdAtEpochMs = now,
                    )
                    app.deps.featurePrefs.update { it.copy(giftVouchers = listOf(voucher) + it.giftVouchers) }
                    recipient = ""
                    note = ""
                    context.shareText(formatGiftVoucherShareText(voucher))
                }
            },
            icon = Icons.Rounded.Share,
        )
        HairlineDivider()
        Text(t("voucher.redeemTitle"), style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(redeemInput, { redeemInput = it.uppercase().take(24) }, t("voucher.codeHint"), Modifier.weight(1f))
            SecondaryButton(t("voucher.redeemBtn"), {
                val input = redeemInput.trim().uppercase()
                scope.launch {
                    val remote = runCatching { app.deps.api.redeemGiftVoucher(VoucherRedeemBody(input)) }.getOrNull()
                    if (remote != null && remote.redeemed) {
                        app.deps.notice.value = tr(language, "voucher.redeemedToast", "amount" to rupees(remote.amount), "code" to input)
                        app.account.load()
                        redeemInput = ""
                    } else {
                        val (claimed, nextList) = redeemVoucherInList(features.giftVouchers, input)
                        if (claimed != null) {
                            app.deps.featurePrefs.update { it.copy(giftVouchers = nextList) }
                            app.deps.notice.value = tr(language, "voucher.redeemedToast", "amount" to rupees(claimed.amount), "code" to claimed.code)
                            redeemInput = ""
                        } else {
                            app.deps.notice.value = tr(language, "voucher.invalid")
                        }
                    }
                }
            }, enabled = redeemInput.isNotBlank())
        }
        features.giftVouchers.take(3).forEach { v ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.cardSunken).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${v.recipientName} · ${rupees(v.amount)}", style = MaterialTheme.typography.labelLarge)
                    Text(v.code, style = numeric(12), color = c.accent)
                }
                if (!v.redeemed) {
                    TextAction(t("voucher.shareBtn"), { context.shareText(formatGiftVoucherShareText(v)) }, icon = Icons.Rounded.Share)
                } else {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.veg, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- #54 Real Ingredients & Sourcing Drawer
@Composable
fun RealIngredientsDrawer(item: MenuItem) {
    val c = colors
    val language = LocalLanguage.current
    var expanded by remember(item.id) { mutableStateOf(false) }
    val arrow by animateFloatAsState(if (expanded) 180f else 0f, label = "sourcingArrow")
    val entries = remember(item.id) { sourcingForDish(item) }

    SandosCard(padding = 14.dp, onClick = { expanded = !expanded }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Eco, tint = c.veg, background = c.vegTint, size = 34.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("sourcing.title"), style = MaterialTheme.typography.titleSmall)
                Text(t("sourcing.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = c.inkMuted, modifier = Modifier.rotate(arrow))
        }
        AnimatedVisibility(visible = expanded, enter = expandVertically(), exit = shrinkVertically()) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.forEach { src ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.cardSunken).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(if (language == "ta") src.ingredientTa else src.ingredientEn, style = MaterialTheme.typography.labelLarge, color = c.ink)
                        Text(if (language == "ta") src.originTa else src.originEn, style = MaterialTheme.typography.bodySmall, color = c.veg)
                    }
                }
            }
        }
    }
}
