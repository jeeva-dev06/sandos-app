package com.sandos.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Store
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.Schedule
import com.sandos.app.domain.afterSnoozeSlot
import com.sandos.app.domain.cartCount
import com.sandos.app.domain.clockLabel
import com.sandos.app.domain.countdown
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.matches
import com.sandos.app.domain.parseTime
import com.sandos.app.domain.previewTotal
import com.sandos.app.domain.quantityOf
import com.sandos.app.domain.rupees
import com.sandos.app.domain.search
import com.sandos.app.domain.snoozeOf
import com.sandos.app.domain.stockCap
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.DishImage
import com.sandos.app.ui.components.EmptyState
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.Segmented
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.Stepper
import com.sandos.app.ui.components.TAP
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t
import kotlinx.coroutines.delay
import java.time.Instant

/** Ticks once a second, for countdowns. */
@Composable
fun rememberNow(): Instant {
    val now by produceState(Instant.now()) {
        while (true) {
            delay(1_000)
            value = Instant.now()
        }
    }
    return now
}

@Composable
fun LanguagePill(app: AppModel) {
    val settings by app.prefs.settings.collectAsState()
    Row(Modifier.clip(RoundedCornerShape(999.dp)).background(colors.cardSunken)) {
        listOf("en" to "EN", "ta" to "த").forEach { (code, label) ->
            val on = settings.language == code
            Box(
                Modifier.size(TAP).clip(RoundedCornerShape(999.dp)).background(if (on) colors.accent else colors.cardSunken)
                    .clickable { app.prefs.update { it.copy(language = code) } },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) colors.onAccent else colors.inkMuted) }
        }
    }
}

@Composable
fun HomeScreen(app: AppModel) {
    val menu by app.menu.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val cart by app.cart.state.collectAsState()
    val account by app.account.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    var showBranches by remember { mutableStateOf(false) }
    var dish by remember { mutableStateOf<MenuItem?>(null) }
    var showCombo by remember { mutableStateOf(false) }
    val now = rememberNow()

    LaunchedEffect(Unit) { if (menu.catalog == null) app.menu.refresh() }

    val catalog = menu.catalog
    val store = catalog?.store
    val snooze = snoozeOf(store, now)
    val visible = remember(catalog, menu.query, menu.categoryId, menu.filters) {
        search(catalog?.items.orEmpty(), menu.query)
            .filter { (menu.categoryId == null || it.categoryId == menu.categoryId) && matches(it, menu.filters) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).heightIn(min = TAP).clickable { showBranches = true }) {
                        Text(
                            t("home.greeting.${catalog?.daypartContext?.currentDaypart ?: "LUNCH"}"),
                            style = MaterialTheme.typography.bodySmall, color = colors.inkMuted,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(store?.name ?: t("branch.title"), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = colors.accent)
                        }
                        if (store != null) KitchenPulse(store, settings.mode)
                    }
                    LanguagePill(app)
                }
            }
            item {
                Segmented(
                    listOf("DELIVERY", "SELF_PICKUP", "DINE_IN").map { it to t("mode.$it") },
                    settings.mode,
                    { mode ->
                        app.prefs.update { it.copy(mode = mode) }
                        app.cart.setOptions { it.copy(payment = null) }
                        app.cart.requote()
                    },
                )
            }
            if (snooze != null) {
                item {
                    SandosCard(color = colors.amberTint) {
                        Text(t("home.paused.title"), style = MaterialTheme.typography.titleMedium, color = colors.amber)
                        Text(snooze.reason ?: t("home.paused.body"))
                        Text(t("home.snooze.countdown", "time" to countdown(snooze.secondsLeft(now))), style = MaterialTheme.typography.titleSmall)
                        val slot = afterSnoozeSlot(snooze)
                        SecondaryButton(t("home.snooze.cta", "time" to clockLabel(snooze.until)), {
                            app.cart.setOptions { it.copy(schedule = Schedule.At(slot)) }
                            if (cart.lines.isNotEmpty()) app.go(Routes.CHECKOUT)
                        })
                    }
                }
            } else if (store != null && !store.isAcceptingOnlineOrders) {
                item {
                    SandosCard(color = colors.amberTint) {
                        Text(t("home.paused.title"), style = MaterialTheme.typography.titleMedium, color = colors.amber)
                    }
                }
            }
            catalog?.daypartContext?.takeIf { !it.isStoreOpen }?.let { daypart ->
                item {
                    SandosCard(color = colors.amberTint) {
                        val opens = parseTime(daypart.nextOpenTimeIst)
                        if (opens != null) Text(t("home.closed.title", "time" to clockLabel(opens)), style = MaterialTheme.typography.titleMedium)
                        Text(t("home.closed.body"), color = colors.inkMuted)
                    }
                }
            }
            item { Field(menu.query, app.menu::setQuery, t("home.searchPlaceholder")) }
            if (catalog != null && catalog.offers.isNotEmpty()) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        catalog.offers.forEach { offer ->
                            Box(Modifier.width(260.dp)) {
                                SandosCard(color = colors.accentTint, onClick = { app.cart.setOptions { it.copy(offerCode = offer.code) } }) {
                                    Text(offer.title, style = MaterialTheme.typography.titleSmall, color = colors.accent, maxLines = 1)
                                    Text(offer.description.orEmpty(), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                    Text(offer.code, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
            items(catalog?.activeFlashDrops.orEmpty(), key = { "flash-${it.id}" }) { drop ->
                val item = catalog?.items?.firstOrNull { it.id == drop.menuItemId }
                val left = parseTime(drop.expiresAtIst)?.let { it.epochSecond - now.epochSecond } ?: 0
                if (item != null && left > 0) {
                    SandosCard(color = colors.accentTint, onClick = {
                        app.cart.setOptions { it.copy(flashDropId = drop.id) }
                        dish = item
                    }) {
                        Text("⚡ " + t("flash.title") + " · " + countdown(left), style = MaterialTheme.typography.labelLarge, color = colors.accent)
                        Text(drop.title, style = MaterialTheme.typography.titleSmall)
                        Text(t("flash.left", "percent" to drop.discountPercent, "n" to drop.remainingQty), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (signedIn && account.creations.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(t("home.myUsual"), style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            account.creations.forEach { creation ->
                                Chip(creation.label, false, {
                                    val item = catalog?.items?.firstOrNull { it.id == creation.menuItemId } ?: return@Chip
                                    app.addToCart(
                                        CartLine(
                                            menuItemId = item.id, name = item.name, isVeg = item.isVeg,
                                            unitPrice = com.sandos.app.domain.unitPrice(item, creation.optionIds), optionIds = creation.optionIds,
                                            optionLabels = com.sandos.app.domain.optionLabels(item, creation.optionIds), itemTag = creation.itemTag,
                                        ),
                                    )
                                }, creation.isAvailable)
                            }
                        }
                    }
                }
            }
            if (catalog != null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(t("home.combo"), { showCombo = true }, Modifier.weight(1f))
                        SecondaryButton(t("home.groupOrder"), { app.go(Routes.GROUP) }, Modifier.weight(1f))
                    }
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(t("home.all"), menu.categoryId == null, { app.menu.setCategory(null) })
                        catalog.categories.sortedBy { it.displayOrder }.forEach { c ->
                            Chip(c.name, menu.categoryId == c.id, { app.menu.setCategory(c.id) })
                        }
                    }
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MenuFilter.entries.forEach { f -> Chip(t(f.labelKey), f in menu.filters, { app.menu.toggleFilter(f) }) }
                    }
                }
            }
            when {
                catalog == null && menu.loading -> item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = colors.accent) }
                }
                catalog == null -> item { EmptyState(menu.error ?: t("home.offline"), t("common.retry")) { app.menu.refresh() } }
                visible.isEmpty() -> item { EmptyState(t("home.empty")) }
                else -> items(visible, key = { it.id }) { item ->
                    DishCard(app, item, quantityOf(cart.lines, item.id), item.id in account.favorites, { dish = item })
                }
            }
            val fssai = store?.fssaiLicense ?: menu.config?.legal?.fssaiLicense
            if (fssai != null) {
                item { Text(t("home.fssai", "n" to fssai), style = MaterialTheme.typography.bodySmall, color = colors.inkMuted) }
            }
        }
        if (cart.lines.isNotEmpty()) {
            PrimaryButton(
                t("cart.items", "n" to cartCount(cart.lines)) + " · " + rupees(previewTotal(cart.lines)) + "  —  " + t("cart.view"),
                { app.go(Routes.CHECKOUT) },
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }

    if (showBranches) BranchSheet(app) { showBranches = false }
    dish?.let { item -> DishSheet(app, item, onDismiss = { dish = null }) }
    if (showCombo) ComboSheet(app) { showCombo = false }
}

@Composable
private fun KitchenPulse(store: Store, mode: String) {
    val tint = when (store.liveKitchenLoad) {
        "BUSY" -> colors.nonVeg
        "MODERATE" -> colors.amber
        else -> colors.veg
    }
    val eta = if (mode == "DELIVERY") store.liveDeliveryEtaMins else store.livePickupEtaMins
    val suffix = eta?.let { " · " + t("pulse.eta", "n" to it) }.orEmpty()
    Text("● " + t("pulse.${store.liveKitchenLoad}") + suffix, style = MaterialTheme.typography.labelMedium, color = tint)
}

@Composable
fun DishCard(app: AppModel, item: MenuItem, inCart: Int, favorite: Boolean, onOpen: () -> Unit) {
    val signedIn by app.deps.signedIn.collectAsState()
    SandosCard(onClick = onOpen) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VegMark(item.isVeg)
                    if (item.isBestseller) {
                        Spacer(Modifier.width(8.dp))
                        Text("★ " + t("menu.bestseller"), style = MaterialTheme.typography.labelSmall, color = colors.accent)
                    }
                }
                Text(displayName(item), style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(rupees(effectivePrice(item)), style = MaterialTheme.typography.titleSmall)
                    if (item.discountPercent > 0) {
                        Text(rupees(item.price), style = MaterialTheme.typography.bodySmall, color = colors.inkMuted, textDecoration = TextDecoration.LineThrough)
                    }
                    if (item.ratingCount > 0) Text("★ ${item.ratingAvg}", style = MaterialTheme.typography.bodySmall, color = colors.veg)
                }
                Text(displayDescription(item), style = MaterialTheme.typography.bodySmall, color = colors.inkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                item.stockCount?.takeIf { it in 1..5 }?.let {
                    Text(t("menu.onlyLeft", "n" to it), style = MaterialTheme.typography.labelMedium, color = colors.amber)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.size(108.dp))
                SecondaryButton(
                    when {
                        !item.isAvailable -> t("menu.soldOut")
                        inCart > 0 -> t("menu.add") + " · $inCart"
                        else -> t("menu.add")
                    },
                    onOpen,
                    enabled = item.isAvailable && inCart < stockCap(item),
                )
                if (signedIn) {
                    IconButton(onClick = { app.account.toggleFavorite(item.id) }, modifier = Modifier.size(TAP)) {
                        Icon(
                            if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = t("nav.favorites"), tint = colors.accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CartStepper(app: AppModel, line: CartLine) {
    Stepper(line.quantity, { delta -> app.cart.change(line.key, delta, app::capOf) })
}

@SuppressLint("MissingPermission")
private fun currentLocation(context: Context, onResult: (Location?) -> Unit) {
    val manager = context.getSystemService(LocationManager::class.java) ?: return onResult(null)
    val providers = manager.getProviders(true)
    val last = providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
    val live = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in providers }
    if (last == null && live != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        manager.getCurrentLocation(live, null, ContextCompat.getMainExecutor(context)) { onResult(it) }
    } else {
        onResult(last)
    }
}

@Composable
private fun BranchSheet(app: AppModel, onDismiss: () -> Unit) {
    val menu by app.menu.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val context = LocalContext.current
    val unavailable = t("branch.noLocation")
    val find = {
        currentLocation(context) { location ->
            if (location != null) app.menu.locate(location.latitude, location.longitude) else app.deps.notice.value = unavailable
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) find() else app.deps.notice.value = unavailable
    }
    Sheet(onDismiss) {
        Text(t("branch.title"), style = MaterialTheme.typography.titleLarge)
        SecondaryButton(t("branch.nearest"), {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (granted) find() else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        })
        menu.stores.forEach { store ->
            SandosCard(
                color = if (store.code == settings.storeCode) colors.accentTint else null,
                onClick = {
                    app.menu.selectStore(store.code)
                    app.cart.requote()
                    onDismiss()
                },
            ) {
                Text(store.name, style = MaterialTheme.typography.titleSmall)
                store.address?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted) }
                KitchenPulse(store, settings.mode)
                store.distanceKm?.let { Text(t("branch.km", "n" to "%.1f".format(it)), style = MaterialTheme.typography.bodySmall) }
                if (store.isWithinDeliveryRadius == false) Text(t("branch.outside"), style = MaterialTheme.typography.bodySmall, color = colors.amber)
            }
        }
    }
}
