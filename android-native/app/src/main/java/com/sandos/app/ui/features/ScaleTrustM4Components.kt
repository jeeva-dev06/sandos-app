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
import com.sandos.app.data.features.LunchSubscriptionBody
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.IST
import com.sandos.app.domain.Schedule
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.features.ChennaiWeatherMood
import com.sandos.app.domain.features.GIFT_VOUCHER_AMOUNTS
import com.sandos.app.domain.features.OFFICE_LUNCH_SLOTS
import com.sandos.app.domain.features.availableInvoiceMonths
import com.sandos.app.domain.features.formatGiftVoucherShareText
import com.sandos.app.domain.features.generateMealPlannerSlots
import com.sandos.app.domain.features.ordersInMonth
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
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "10 PM" / "12 AM" from a 0..24 hour. */
fun hourLabel(hour: Int): String {
    val h = ((hour % 24) + 24) % 24
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "$h12 " + if (h >= 12) "PM" else "AM"
}

private fun dayLabel(iso: String?): String =
    runCatching { LocalDate.parse(iso!!.take(10)).format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)) }.getOrDefault(iso.orEmpty())

// ---------------------------------------------------------------- #42 Office Lunch Subscriptions
@Composable
fun OfficeLunchSummaryCard(app: AppModel, onOpenSheet: () -> Unit) {
    val v45 by app.v45.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    LaunchedEffect(signedIn) { if (signedIn) app.v45.loadLunch() }
    val plan = v45.lunch
    val active = plan != null && plan.status == "ACTIVE"
    val c = colors
    SandosCard(
        color = if (active) c.vegTint else null,
        border = if (active) c.veg.copy(alpha = 0.35f) else null,
        onClick = onOpenSheet,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.LunchDining, tint = c.veg, background = if (active) c.card else c.vegTint)
            Column(Modifier.weight(1f)) {
                Text(t("lunch.title"), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (plan != null && plan.dishName.isNotBlank()) {
                        t("lunch.activeSub", "slot" to plan.slotLabel, "dish" to plan.dishName, "place" to plan.addressLabel)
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
    val v45 by app.v45.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    val language = LocalLanguage.current
    val c = colors
    val plan = v45.lunch
    LaunchedEffect(Unit) { app.v45.loadLunch() }
    val availableDishes = remember(menu.catalog) { menu.catalog?.items.orEmpty().filter { it.isAvailable }.take(8) }
    var enabled by remember(plan?.status) { mutableStateOf(plan?.status?.let { it == "ACTIVE" } ?: true) }
    var slot by remember(plan?.slotLabel) { mutableStateOf(plan?.slotLabel?.ifBlank { null } ?: OFFICE_LUNCH_SLOTS[1]) }
    var dishId by remember(plan?.dishId) { mutableStateOf(plan?.dishId ?: availableDishes.firstOrNull()?.id) }
    var dishName by remember(plan?.dishName) { mutableStateOf(plan?.dishName?.ifBlank { null } ?: availableDishes.firstOrNull()?.name.orEmpty()) }
    var place by remember(plan?.addressLabel) { mutableStateOf(plan?.addressLabel?.ifBlank { null } ?: "Work") }
    var showSwap by remember { mutableStateOf(false) }
    val storeCode = app.prefs.value.storeCode
    fun busy(key: String) = key in v45.busy
    fun err(key: String) = v45.errors[key]

    Sheet(onDismiss, footer = {
        PrimaryButton(t("profile.save"), enabled = !busy("lunchSave") && dishId != null, onClick = {
            app.v45.clearError("lunchSave")
            app.v45.saveLunch(
                LunchSubscriptionBody(
                    enabled = enabled,
                    slotLabel = slot,
                    dishId = dishId,
                    dishName = dishName,
                    addressLabel = place,
                    storeCode = storeCode,
                ),
            ) { r -> if (r.ok) app.deps.notice.value = tr(language, "lunch.saved") }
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
        err("lunchSave")?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
        Text(t("lunch.noCharge"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)

        if (plan != null) {
            val next = plan.nextLunchOn
            SandosCard(color = c.amberTint, border = c.amber.copy(alpha = 0.3f), padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MicroBadge(t("lunch.status.${plan.status}"), if (plan.status == "ACTIVE") c.veg else c.amber, c.card)
                    if (next != null) Text(t("lunch.next", "date" to dayLabel(next)), style = MaterialTheme.typography.titleSmall)
                }
                plan.skipDate?.let { Text(t("lunch.skipped", "date" to dayLabel(it)), style = MaterialTheme.typography.bodySmall, color = c.amber) }
                if (plan.swapDate != null && !plan.swapDishName.isNullOrBlank()) {
                    Text(t("lunch.swapped", "date" to dayLabel(plan.swapDate), "dish" to plan.swapDishName), style = MaterialTheme.typography.bodySmall, color = c.accent)
                }
                if (next != null) {
                    val day = runCatching { LocalDate.parse(next.take(10)) }.getOrNull()
                    if (day != null) {
                        if (plan.skipDate?.take(10) != next.take(10)) {
                            SecondaryButton(
                                t("lunch.skipNext", "date" to dayLabel(next)),
                                { app.v45.clearError("lunchSkip"); app.v45.skipLunch(day) },
                                Modifier.fillMaxWidth(), enabled = !busy("lunchSkip"),
                            )
                        }
                        SecondaryButton(t("lunch.swapDish", "date" to dayLabel(next)), { showSwap = !showSwap }, Modifier.fillMaxWidth())
                        if (showSwap) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                availableDishes.forEach { item ->
                                    Chip(displayName(item), plan.swapMenuItemId == item.id, {
                                        app.v45.clearError("lunchSwap")
                                        app.v45.swapLunch(day, item.id) { r -> if (r.ok) showSwap = false }
                                    }, enabled = !busy("lunchSwap"), leading = { VegMark(item.isVeg, 12.dp) })
                                }
                            }
                        }
                    }
                }
                Text(t("lunch.cutoff", "hour" to plan.cutoffHourIst), style = MaterialTheme.typography.bodySmall, color = c.amber)
                listOf("lunchSkip", "lunchSwap", "lunchStop").forEach { k ->
                    err(k)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
                }
            }
            TextAction(t("lunch.stop"), {
                app.v45.clearError("lunchStop")
                app.v45.stopLunch { r -> if (r.ok) { app.deps.notice.value = tr(language, "lunch.stopped"); onDismiss() } }
            })
        }
    }
}

/** Live rain banner from the branch; the server never adds a rain surcharge. */
@Composable
fun RainServerBanner(app: AppModel) {
    val c = colors
    val v45 by app.v45.state.collectAsState()
    val rain = v45.storeLive?.rain?.takeIf { it.active } ?: return
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
            .clip(RoundedCornerShape(14.dp)).background(c.accentTint).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBadge(Icons.Rounded.Umbrella, tint = c.accent, background = c.card, size = 34.dp, iconSize = 18.dp)
        Column(Modifier.weight(1f)) {
            if (rain.bannerMessage.isNotBlank()) Text(rain.bannerMessage, style = MaterialTheme.typography.titleSmall)
            Text(t("rain.noSurge"), style = MaterialTheme.typography.bodySmall, color = c.veg)
        }
    }
}

// ---------------------------------------------------------------- #44 Happy hour (server window only)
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
    val v45 by app.v45.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    LaunchedEffect(order.id) { app.v45.loadTab() }
    val tab = v45.tab?.takeIf { it.status == "OPEN" }
    val table = order.tableNumber?.takeIf { it.isNotBlank() } ?: app.prefs.value.tableNumber.orEmpty()
    val storeCode = menu.catalog?.store?.code ?: app.prefs.value.storeCode.orEmpty()
    val settledMsg = t("tab.settled")
    SandosCard(color = c.accentTint, border = c.accent.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Restaurant, tint = c.onAccent, background = c.accent, size = 36.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("tab.title"), style = MaterialTheme.typography.titleSmall)
                if (tab == null) Text(t("tab.openSub", "table" to table.ifBlank { "-" }), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        if (tab == null) {
            PrimaryButton(
                t("tab.open"),
                { app.v45.clearError("tabOpen"); app.v45.openTab(storeCode, table) },
                Modifier.fillMaxWidth(),
                enabled = storeCode.isNotBlank() && table.isNotBlank() && "tabOpen" !in v45.busy,
                icon = Icons.Rounded.Add,
            )
            v45.errors["tabOpen"]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
            v45.errors["tab"]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
            return@SandosCard
        }
        tab.rounds.forEach { r ->
            Text(
                t("tab.round", "n" to r.roundNo, "token" to r.tokenNumber, "amount" to rupees(r.grandTotal)),
                style = numeric(13, FontWeight.SemiBold), color = c.ink,
            )
        }
        Text(
            t("tab.gst", "taxable" to rupees(tab.taxableAmount), "cgst" to rupees(tab.cgst), "sgst" to rupees(tab.sgst)),
            style = MaterialTheme.typography.bodySmall, color = c.inkMuted,
        )
        Text(t("tab.total", "amount" to rupees(tab.grandTotal), "due" to rupees(tab.amountDue)), style = numeric(14, FontWeight.ExtraBold), color = c.accent)
        if (tab.rounds.none { it.orderId == order.id }) {
            SecondaryButton(
                t("tab.addRound"),
                { app.v45.clearError("tabRound"); app.v45.addTabRound(order.id) },
                Modifier.fillMaxWidth(), enabled = "tabRound" !in v45.busy,
            )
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
                { app.v45.clearError("tabSettle"); app.v45.settleTab(order.id) { r -> if (r.ok) app.deps.notice.value = settledMsg } },
                Modifier.weight(1f),
                enabled = "tabSettle" !in v45.busy,
                icon = Icons.Rounded.PointOfSale,
            )
        }
        listOf("tabRound", "tabSettle").forEach { k -> v45.errors[k]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) } }
    }
}

/** Home banner while the customer has an open table tab. */
@Composable
fun ActiveTabBanner(app: AppModel) {
    val c = colors
    val v45 by app.v45.state.collectAsState()
    val tab = v45.tab?.takeIf { it.status == "OPEN" } ?: return
    val last = tab.rounds.lastOrNull()
    SandosCard(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        color = c.accentTint, border = c.accent.copy(alpha = 0.35f), padding = 12.dp,
        onClick = last?.let { r -> { app.go(Routes.tracker(r.orderId)) } },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Restaurant, tint = c.onAccent, background = c.accent, size = 34.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("tab.title"), style = MaterialTheme.typography.titleSmall)
                Text(t("tab.total", "amount" to rupees(tab.grandTotal), "due" to rupees(tab.amountDue)), style = numeric(12, FontWeight.SemiBold), color = c.inkMuted)
            }
        }
    }
}

// ---------------------------------------------------------------- #49 Night Owl Box (display-only, server data)
@Composable
fun NightOwlBoxBanner(app: AppModel) {
    val v45 by app.v45.state.collectAsState()
    val language = LocalLanguage.current
    val c = colors
    val box = v45.storeLive?.nightOwlBoxes.orEmpty().firstOrNull { it.liveNow } ?: return
    SandosCard(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        color = c.elevated,
        padding = 14.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.NightsStay, tint = c.star, background = c.amberTint, size = 40.dp, iconSize = 22.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (language == "ta") box.titleTa.ifBlank { box.title } else box.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = c.ink,
                )
                Text(
                    t("nightOwl.available", "start" to hourLabel(box.startHour), "end" to hourLabel(box.endHour), "price" to rupees(box.finalPrice), "percent" to box.discountPercent),
                    style = MaterialTheme.typography.labelMedium, color = c.star,
                )
                Text(t("nightOwl.displayOnly"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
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
    val v45 by app.v45.state.collectAsState()
    LaunchedEffect(store?.code) { app.v45.loadHygiene(store?.code) }
    val proof = v45.hygiene ?: return
    SandosCard(color = c.vegTint, border = c.veg.copy(alpha = 0.3f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.SoupKitchen, tint = c.veg, background = c.card, size = 36.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("hygiene.title"), style = MaterialTheme.typography.titleSmall, color = c.veg)
                store?.name?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.inkMuted) }
            }
            if (proof.hygieneScore > 0) MicroBadge("${proof.hygieneScore}%", c.onAccent, c.veg)
        }
        proof.fssaiLicense.ifBlank { fssaiFallback.orEmpty() }.takeIf { it.isNotBlank() }
            ?.let { Text(t("hygiene.fssai", "n" to it), style = MaterialTheme.typography.bodySmall) }
        proof.sanitizedAtIst.takeIf { it.isNotBlank() }?.let { Text(t("hygiene.sanitized", "time" to it), style = MaterialTheme.typography.bodySmall) }
        proof.oilChangedAtIst.takeIf { it.isNotBlank() }?.let { Text(t("hygiene.oil", "time" to it), style = MaterialTheme.typography.bodySmall) }
        proof.shiftChef.takeIf { it.isNotBlank() }?.let { Text(t("hygiene.chef", "name" to it), style = MaterialTheme.typography.labelMedium, color = c.veg) }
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
    val v45 by app.v45.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    val context = LocalContext.current
    val language = LocalLanguage.current
    val c = colors
    var selectedAmt by remember { mutableIntStateOf(500) }
    var recipient by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var redeemInput by remember { mutableStateOf("") }
    var lastShare by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(signedIn) { if (signedIn) app.v45.loadRewards() }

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
            enabled = "voucherBuy" !in v45.busy,
            onClick = {
                app.v45.clearError("voucherBuy")
                app.v45.purchaseVoucher(selectedAmt, recipient.trim(), note.trim()) { resp, res ->
                    if (res.ok && resp != null) {
                        val text = if (language == "ta") resp.shareTextTa.ifBlank { resp.shareText } else resp.shareText
                        app.deps.notice.value = tr(language, "voucher.bought", "code" to resp.code, "amount" to rupees(resp.amount))
                        lastShare = text.ifBlank { null }
                        recipient = ""
                        note = ""
                        if (text.isNotBlank()) context.shareText(text)
                    }
                }
            },
            icon = Icons.Rounded.Share,
        )
        v45.errors["voucherBuy"]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
        lastShare?.let { text -> TextAction(t("voucher.shareBtn"), { context.shareText(text) }, icon = Icons.Rounded.Share) }
        HairlineDivider()
        Text(t("voucher.redeemTitle"), style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(redeemInput, { redeemInput = it.uppercase().take(24) }, t("voucher.codeHint"), Modifier.weight(1f))
            SecondaryButton(t("voucher.redeemBtn"), {
                val input = redeemInput.trim().uppercase()
                app.v45.clearError("voucherRedeem")
                app.v45.redeemVoucher(input) { res ->
                    if (res.ok) {
                        app.deps.notice.value = res.message
                        redeemInput = ""
                        app.v45.loadRewards()
                    }
                }
            }, enabled = redeemInput.isNotBlank() && "voucherRedeem" !in v45.busy)
        }
        v45.errors["voucherRedeem"]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
        v45.vouchers.take(5).forEach { v ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.cardSunken).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${v.recipientName.ifBlank { v.code }} · ${rupees(v.amount)}", style = MaterialTheme.typography.labelLarge)
                    Text(v.code, style = numeric(12), color = c.accent)
                }
                MicroBadge(
                    t("voucher.status.${v.status}"),
                    if (v.status == "ACTIVE") c.veg else c.inkMuted,
                    if (v.status == "ACTIVE") c.vegTint else c.card,
                )
                if (v.status == "ACTIVE") {
                    TextAction(t("voucher.shareBtn"), {
                        context.shareText(formatGiftVoucherShareText(GiftVoucherRecord(v.code, v.amount, v.recipientName, v.message, 0L)))
                    }, icon = Icons.Rounded.Share)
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
