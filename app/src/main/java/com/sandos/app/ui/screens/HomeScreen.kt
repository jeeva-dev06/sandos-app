package com.sandos.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import com.sandos.app.domain.kitchenPulseOf
import com.sandos.app.domain.usualCartLines
import com.sandos.app.ui.components.KitchenPulsePill
import com.sandos.app.ui.components.VisualComboStudioSheet
import com.sandos.app.ui.components.VoiceOrderSheet
import com.sandos.app.ui.components.YourUsualCard
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.LunchDining
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.sandos.app.data.Catalog
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Offer
import com.sandos.app.data.Store
import com.sandos.app.domain.COMBO_FLAT_CAP
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.Schedule
import com.sandos.app.domain.afterSnoozeSlot
import com.sandos.app.domain.cartCount
import com.sandos.app.domain.clockLabel
import com.sandos.app.domain.countdown
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.features.TanglishSearch
import com.sandos.app.domain.features.conflictingAllergens
import com.sandos.app.domain.features.expressDishes
import com.sandos.app.domain.features.hardLockedAllergenConflicts
import com.sandos.app.domain.features.isBirthdayWeek
import com.sandos.app.domain.features.isExpressDish
import com.sandos.app.domain.features.isExpressPulseFriendly
import com.sandos.app.domain.features.matchesDietaryPassport
import com.sandos.app.domain.features.matchesMood
import com.sandos.app.domain.features.shouldShowSurgePromise
import com.sandos.app.domain.features.surgePromiseEtaMins
import com.sandos.app.domain.features.truePriceAmount
import com.sandos.app.domain.matches
import com.sandos.app.domain.parseTime
import com.sandos.app.domain.FreebieStage
import com.sandos.app.domain.previewTotal
import com.sandos.app.state.freebie
import com.sandos.app.domain.quantityOf
import com.sandos.app.domain.rupees
import com.sandos.app.domain.snoozeOf
import com.sandos.app.domain.stockCap
import com.sandos.app.domain.unitPrice
import com.sandos.app.i18n.tr
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.DishImage
import com.sandos.app.ui.components.EmptyState
import com.sandos.app.ui.components.HairlineDivider
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.PulseDot
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.Segmented
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.Stepper
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.components.shimmer
import com.sandos.app.ui.components.softShadow
import com.sandos.app.ui.features.AllergenHardLockDialog
import com.sandos.app.ui.features.BasementLiteBanner
import com.sandos.app.ui.features.BirthdayTreatBanner
import com.sandos.app.ui.features.CartNutritionBar
import com.sandos.app.ui.features.DishStoryModal
import com.sandos.app.ui.features.ExpressReadyStrip
import com.sandos.app.ui.features.HappyHourShelf
import com.sandos.app.ui.features.KitchenHygieneSheet
import com.sandos.app.ui.features.MoodPickerStrip
import com.sandos.app.ui.features.NightOwlBoxBanner
import com.sandos.app.ui.features.QrConverterSheet
import com.sandos.app.ui.features.RushHonestyBanner
import com.sandos.app.ui.features.SlideToReorderSheet
import com.sandos.app.ui.features.WeatherHeroShelf
import com.sandos.app.ui.features.activeDietaryPrefs
import com.sandos.app.ui.features.claimBirthdayTreat
import com.sandos.app.domain.IST
import com.sandos.app.domain.features.isHappyHourWindow
import com.sandos.app.domain.features.isNightOwlWindow
import com.sandos.app.domain.features.resolveWeatherMood
import com.sandos.app.ui.theme.LocalBasementLite
import java.time.ZonedDateTime
import com.sandos.app.ui.ratingLabel
import com.sandos.app.ui.searchHints
import com.sandos.app.ui.shortBranchName
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.itemCount
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PriceCheck
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate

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

/** Compact EN | த switch: a 32dp track with a crisp raised active pill. */
@Composable
fun LanguagePill(app: AppModel) {
    val settings by app.prefs.settings.collectAsState()
    val c = colors
    Row(
        Modifier.height(32.dp).clip(PillShape).background(c.cardSunken).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("en" to "EN", "ta" to "த").forEach { (code, label) ->
            val on = settings.language == code
            val bg by animateColorAsState(if (on) (if (c.isDark) c.elevated else c.card) else Color.Transparent, label = "lang")
            Box(
                Modifier.fillMaxHeight().widthIn(min = 34.dp).then(if (on) Modifier.softShadow(1.dp, PillShape) else Modifier)
                    .clip(PillShape).background(bg)
                    .clickable { app.prefs.update { it.copy(language = code) } }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = if (on) c.ink else c.inkMuted)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(app: AppModel) {
    val menu by app.menu.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val cart by app.cart.state.collectAsState()
    val account by app.account.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    var showBranches by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var dish by remember { mutableStateOf<MenuItem?>(null) }
    var storyDish by remember { mutableStateOf<MenuItem?>(null) }
    var showSlideReorder by remember { mutableStateOf(false) }
    var showCombo by remember { mutableStateOf(false) }
    var showTodaysOffer by remember { mutableStateOf(false) }
    var showVoice by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var showHygiene by remember { mutableStateOf(false) }
    val basementLite = LocalBasementLite.current
    val personal by app.personal.state.collectAsState()
    val features by app.deps.featurePrefs.state.collectAsState()
    val (dietaryPrefs, _) = activeDietaryPrefs(app)
    val now = rememberNow()
    val nowIst = remember(now) { ZonedDateTime.ofInstant(now, IST) }
    val clipboard = LocalClipboardManager.current

    val quickAction by app.quickAction.collectAsState()
    LaunchedEffect(Unit) { if (menu.catalog == null) app.menu.refresh() else app.menu.refreshOffer() }
    LaunchedEffect(quickAction, personal.usual) {
        when (quickAction) {
            "usual" -> {
                if (personal.usual != null) showSlideReorder = true
                app.quickAction.value = null
            }
            "voice" -> {
                showVoice = true
                app.quickAction.value = null
            }
        }
    }

    val catalog = menu.catalog
    val store = catalog?.store
    val snooze = snoozeOf(store, now)
    val categoryNameMap = remember(catalog) { catalog?.categories.orEmpty().associateBy({ it.id }, { it.name }) }
    val expressItems = remember(catalog) { expressDishes(catalog) }
    val visible = remember(catalog, menu.query, menu.categoryId, menu.filters, menu.expressOnly, menu.selectedMood, menu.dietaryPassportOnly, dietaryPrefs) {
        catalog?.items.orEmpty()
            .filter { item ->
                (menu.query.isBlank() || TanglishSearch.matches(item, categoryNameMap[item.categoryId].orEmpty(), menu.query)) &&
                    (menu.categoryId == null || item.categoryId == menu.categoryId) &&
                    matches(item, menu.filters) &&
                    (!menu.expressOnly || isExpressDish(item, categoryNameMap[item.categoryId].orEmpty())) &&
                    (menu.selectedMood == null || matchesMood(item, menu.selectedMood!!)) &&
                    (!menu.dietaryPassportOnly || dietaryPrefs.isEmpty() || matchesDietaryPassport(item, dietaryPrefs))
            }
    }
    val categories = remember(catalog) { catalog?.categories.orEmpty().sortedBy { it.displayOrder } }
    val todaysOffer = catalog?.todaysOffer
    val freebie = cart.freebie(todaysOffer)
    val hasAlerts = catalog != null && (catalog.offers.isNotEmpty() || catalog.activeFlashDrops.isNotEmpty())
    val language = settings.language
    LaunchedEffect(signedIn, store?.id) { if (signedIn) app.personal.load(store?.id) }
    val applyOffer: (Offer) -> Unit = { offer ->
        app.cart.setOptions { it.copy(offerCode = offer.code) }
        clipboard.setText(AnnotatedString(offer.code))
        app.deps.notice.value = tr(language, "offer.copied", "code" to offer.code)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isSplitPane = maxWidth >= 600.dp
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(if (isSplitPane) 0.62f else 1f).fillMaxHeight().statusBarsPadding()) {
                HomeTopBar(app, store, settings.mode, hasAlerts, onBranches = { showBranches = true }, onQr = { showQr = true }, onBell = { showNotifications = true })
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = if (!isSplitPane && cart.lines.isNotEmpty()) 104.dp else 24.dp),
                ) {
                item(key = "mode") {
                    Segmented(
                        listOf("DELIVERY", "SELF_PICKUP", "DINE_IN").map { it to t("mode.$it") },
                        settings.mode,
                        { mode ->
                            app.prefs.update { it.copy(mode = mode) }
                            app.cart.setOptions { it.copy(payment = null) }
                            app.cart.requote()
                        },
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp),
                        icons = listOf(Icons.Rounded.DeliveryDining, Icons.Rounded.Storefront, Icons.Rounded.Restaurant),
                        height = 40.dp,
                    )
                }
                if (store != null) {
                    item(key = "status") {
                        StatusStrip(app, catalog, now, cartHasItems = cart.lines.isNotEmpty())
                    }
                    kitchenPulseOf(store, catalog)?.let { pulse ->
                        item(key = "pulse") { KitchenPulsePill(pulse, Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) }
                    }
                    if (shouldShowSurgePromise(store, catalog, features.rainDemoMode)) {
                        item(key = "surge-honesty") {
                            RushHonestyBanner(
                                etaMins = surgePromiseEtaMins(store, catalog, settings.mode, features.rainDemoMode),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                if (menu.offline) {
                    item(key = "offline") {
                        Text(
                            t("cache.offline"), style = MaterialTheme.typography.labelMedium, color = colors.amber,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
                if (basementLite) {
                    item(key = "basement-lite") {
                        BasementLiteBanner { app.deps.featurePrefs.update { it.copy(basementLiteOverride = false) } }
                    }
                }
                val tabOrderId = features.dineInTabOrderId
                if (tabOrderId != null && cart.lines.isNotEmpty() && settings.mode == "DINE_IN") {
                    item(key = "active-tab-banner") {
                        SandosCard(
                            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            color = colors.accentTint,
                            border = colors.accent.copy(alpha = 0.35f),
                            padding = 12.dp,
                            onClick = { app.cart.addToOrder(tabOrderId) { app.go(Routes.tracker(tabOrderId)) } },
                        ) {
                            Text(t("tab.sendCurrentCart"), style = MaterialTheme.typography.titleSmall, color = colors.accent)
                        }
                    }
                }
                val bdayActive = isBirthdayWeek(features.birthMonth, features.birthDay) && features.birthdayTreatClaimedYear != LocalDate.now().year
                if (bdayActive) {
                    item(key = "birthday-treat") {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            BirthdayTreatBanner(app) { claimBirthdayTreat(app, language) }
                        }
                    }
                }
                personal.usual?.let { usual ->
                    item(key = "usual") {
                        YourUsualCard(
                            usual, app.mediaUrl,
                            onAddAgain = {
                                val result = usualCartLines(usual, app.items())
                                result.lines.forEach { app.addToCart(it) }
                                if (result.skipped > 0) app.deps.notice.value = tr(language, "usual.partial")
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            onOpenSlide = { showSlideReorder = true },
                        )
                    }
                }
                stickyHeader(key = "search") {
                    SearchBar(app, menu.query, catalog?.items.orEmpty(), onVoice = { showVoice = true })
                }
                if (features.seniorSimpleMode) {
                    item(key = "senior-voice") {
                        SandosCard(
                            Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            color = colors.accentTint,
                            border = colors.accent.copy(alpha = 0.35f),
                            onClick = { showVoice = true },
                            padding = 14.dp,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                IconBadge(Icons.Rounded.Mic, tint = colors.onAccent, background = colors.accent, size = 48.dp, iconSize = 26.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(t("home.voice"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold))
                                    Text(t("senior.title"), style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                                }
                            }
                        }
                    }
                }
                if (features.gymNutritionMode && cart.lines.isNotEmpty() && !isSplitPane) {
                    item(key = "gym-tally") {
                        CartNutritionBar(cart.lines, app.items(), Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    }
                }
                if (catalog != null && categories.isNotEmpty()) {
                    item(key = "rail") { CategoryRail(app, catalog, menu.categoryId) }
                } else if (catalog == null && menu.loading) {
                    item(key = "railSkeleton") { RailSkeleton() }
                }
                if (catalog != null) {
                    item(key = "filters") {
                        FilterStrip(
                            filters = menu.filters,
                            expressOnly = menu.expressOnly,
                            dietaryOnly = menu.dietaryPassportOnly,
                            hasDietaryPrefs = dietaryPrefs.isNotEmpty(),
                            truePriceMode = features.truePriceMode,
                            onToggle = { app.menu.toggleFilter(it) },
                            onToggleExpress = { app.menu.toggleExpress() },
                            onToggleDietary = { app.menu.toggleDietaryPassport() },
                            onToggleTruePrice = { app.deps.featurePrefs.update { it.copy(truePriceMode = !it.truePriceMode) } },
                        )
                    }
                    item(key = "moods") {
                        MoodPickerStrip(menu.selectedMood) { app.menu.toggleMood(it) }
                    }
                    if (isExpressPulseFriendly(store, catalog) && expressItems.isNotEmpty() && menu.query.isBlank() && menu.selectedMood == null) {
                        item(key = "express-strip") {
                            ExpressReadyStrip(app, expressItems, store, catalog, features.truePriceMode) { dish = it }
                        }
                    }
                    if (menu.query.isBlank() && menu.selectedMood == null) {
                        val weatherMood = resolveWeatherMood(nowIst, features.weatherOverride, features.rainDemoMode)
                        item(key = "weather-shelf") {
                            WeatherHeroShelf(
                                app = app,
                                items = catalog.items,
                                mood = weatherMood,
                                override = features.weatherOverride,
                                truePriceMode = features.truePriceMode,
                                onSetOverride = { ov -> app.deps.featurePrefs.update { it.copy(weatherOverride = ov) } },
                                onOpenDish = { dish = it },
                            )
                        }
                        if (isHappyHourWindow(nowIst, store?.liveKitchenLoad, catalog.offers)) {
                            item(key = "happy-hour") {
                                HappyHourShelf(app, catalog.items, features.truePriceMode) { dish = it }
                            }
                        }
                        val closingHour = catalog.daypartContext?.closingHourIst ?: 23
                        if (isNightOwlWindow(closingHour, nowIst, features.nightOwlDemoMode)) {
                            item(key = "night-owl") {
                                NightOwlBoxBanner(app, catalog.items) { lead, boxPrice ->
                                    app.addToCart(
                                        CartLine(
                                            menuItemId = lead.id,
                                            name = lead.name,
                                            isVeg = lead.isVeg,
                                            unitPrice = boxPrice,
                                            itemTag = "Night Owl 35% Off",
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                // Only present while the merchant runs an offer: switched off, it leaves no gap behind.
                if (todaysOffer != null) {
                    item(key = "todays-offer-${todaysOffer.id}") {
                        TodaysOfferSpotlight(app, todaysOffer, freebie, onOpen = { showTodaysOffer = true }, modifier = Modifier.animateItem())
                    }
                }
                items(catalog?.activeFlashDrops.orEmpty(), key = { "flash-${it.id}" }) { drop ->
                    val item = catalog?.items?.firstOrNull { it.id == drop.menuItemId }
                    val left = parseTime(drop.expiresAtIst)?.let { it.epochSecond - now.epochSecond } ?: 0
                    if (item != null && left > 0) {
                        FlashDropCard(app, item, drop.title, drop.discountPercent, drop.remainingQty, left) {
                            app.cart.setOptions { it.copy(flashDropId = drop.id) }
                            dish = item
                        }
                    }
                }
                if (signedIn && account.creations.isNotEmpty()) {
                    item(key = "usual") {
                        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(t("home.myUsual"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(account.creations, key = { it.id }) { creation ->
                                    Chip(creation.label, false, {
                                        val item = catalog?.items?.firstOrNull { it.id == creation.menuItemId } ?: return@Chip
                                        app.addToCart(
                                            CartLine(
                                                menuItemId = item.id, name = item.name, isVeg = item.isVeg,
                                                unitPrice = unitPrice(item, creation.optionIds), optionIds = creation.optionIds,
                                                optionLabels = com.sandos.app.domain.optionLabels(item, creation.optionIds), itemTag = creation.itemTag,
                                            ),
                                        )
                                    }, creation.isAvailable, icon = Icons.Rounded.History)
                                }
                            }
                        }
                    }
                }
                when {
                    catalog == null && menu.loading -> items(4, key = { "skeleton-$it" }) { DishSkeleton() }
                    catalog == null -> item(key = "offline") {
                        EmptyState(menu.error ?: t("home.offline"), t("common.retry"), Icons.Rounded.CloudOff) { app.menu.refresh() }
                    }
                    else -> {
                        if (visible.isEmpty()) {
                            item(key = "empty") { EmptyState(t("home.empty"), icon = Icons.Rounded.SearchOff) }
                        }
                        val lead = visible.take(2)
                        itemsIndexed(lead, key = { _, it -> it.id }) { index, item ->
                            DishCard(app, item, quantityOf(cart.lines, item.id), item.id in account.favorites, { dish = item }, onPlayStory = { storyDish = item }, divider = index < lead.lastIndex)
                        }
                        if (catalog.offers.isNotEmpty()) {
                            item(key = "offers") {
                                OffersStrip(catalog.offers, cart.options.offerCode ?: cart.quote?.appliedOfferCode, applyOffer)
                            }
                        }
                        item(key = "bento") {
                            BentoStrip(onCombo = { showCombo = true }, onGroup = { app.go(Routes.GROUP) })
                        }
                        val rest = visible.drop(2)
                        itemsIndexed(rest, key = { _, it -> it.id }) { index, item ->
                            DishCard(app, item, quantityOf(cart.lines, item.id), item.id in account.favorites, { dish = item }, onPlayStory = { storyDish = item }, divider = index < rest.lastIndex)
                        }
                    }
                }
                val fssai = store?.fssaiLicense ?: menu.config?.legal?.fssaiLicense
                if (fssai != null || store != null) {
                    item(key = "fssai") {
                        Row(
                            Modifier.fillMaxWidth().clickable { showHygiene = true }.padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, tint = colors.veg, modifier = Modifier.size(16.dp))
                            Text(
                                fssai?.let { t("home.fssai", "n" to it) } ?: t("hygiene.title"),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkMuted,
                                modifier = Modifier.weight(1f),
                            )
                            MicroBadge(t("hygiene.badge", "score" to 99), colors.veg, colors.vegTint)
                        }
                    }
                }
            }
        }
            if (isSplitPane) {
                Box(Modifier.width(1.dp).fillMaxHeight().background(colors.hairline))
                Column(
                    Modifier.weight(0.38f).fillMaxHeight().statusBarsPadding().background(colors.card)
                        .padding(16.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(t("split.liveCart"), style = MaterialTheme.typography.titleLarge)
                    if (features.gymNutritionMode && cart.lines.isNotEmpty()) {
                        CartNutritionBar(cart.lines, app.items())
                    }
                    if (cart.lines.isEmpty()) {
                        EmptyState(t("cart.empty"), icon = Icons.Rounded.ShoppingBag)
                    } else {
                        cart.lines.forEach { line ->
                            SandosCard(padding = 12.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VegMark(line.isVeg)
                                    Column(Modifier.weight(1f)) {
                                        Text(line.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                        Text(rupees(line.unitPrice * line.quantity), style = numeric(13, FontWeight.Bold), color = colors.inkMuted)
                                    }
                                    CartStepper(app, line)
                                }
                            }
                        }
                        PrimaryButton(
                            "${t("cart.view")} · ${rupees(previewTotal(cart.lines))}",
                            onClick = { app.go(Routes.CHECKOUT) },
                        )
                    }
                }
            }
        }
        if (!isSplitPane) FloatingCartBar(app, Modifier.align(Alignment.BottomCenter))
    }

    if (showBranches) BranchSheet(app) { showBranches = false }
    if (showNotifications) NotificationsSheet(app, now, applyOffer) { showNotifications = false }
    if (showQr) QrConverterSheet(app) { showQr = false }
    if (showHygiene) KitchenHygieneSheet(app, store, menu.config?.legal?.fssaiLicense) { showHygiene = false }
    dish?.let { item -> DishSheet(app, item, onDismiss = { dish = null }) }
    if (showCombo) VisualComboStudioSheet(app) { showCombo = false }
    if (showVoice) VoiceOrderSheet(app) { showVoice = false }
    if (showTodaysOffer) {
        if (todaysOffer == null) showTodaysOffer = false else TodaysOfferSheet(app, todaysOffer, freebie) { showTodaysOffer = false }
    }
    if (showSlideReorder) {
        val u = personal.usual
        if (u == null) showSlideReorder = false else SlideToReorderSheet(app, u) { showSlideReorder = false }
    }
    storyDish?.let { item ->
        DishStoryModal(
            app = app,
            item = item,
            truePriceMode = features.truePriceMode,
            onAddAndClose = {
                if (item.modifierGroups.isNotEmpty()) {
                    storyDish = null
                    dish = item
                } else {
                    app.addToCart(CartLine(menuItemId = item.id, name = item.name, isVeg = item.isVeg, unitPrice = unitPrice(item, emptyList())))
                    storyDish = null
                }
            },
            onDismiss = { storyDish = null },
        )
    }
}

@Composable
private fun HomeTopBar(app: AppModel, store: Store?, mode: String, hasAlerts: Boolean, onBranches: () -> Unit, onQr: () -> Unit, onBell: () -> Unit) {
    val c = colors
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(start = 8.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onBranches).padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = c.accent, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(6.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        store?.name?.let(::shortBranchName) ?: t("branch.title"),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.ExtraBold),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = c.ink, modifier = Modifier.size(20.dp))
                }
                if (store != null) {
                    val tint = loadTint(store.liveKitchenLoad)
                    val eta = if (mode == "DELIVERY") store.liveDeliveryEtaMins else store.livePickupEtaMins
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulseDot(tint, 6.dp)
                        Spacer(Modifier.width(2.dp))
                        Text(
                            listOfNotNull(eta?.let { t("pulse.eta", "n" to it) }, t("pulse.${store.liveKitchenLoad}")).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 14.sp),
                            color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        LanguagePill(app)
        Spacer(Modifier.width(6.dp))
        val qrLabel = t("qr.title")
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(c.card).border(1.dp, c.hairline, CircleShape).clickable(onClick = onQr)
                .semantics { contentDescription = qrLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(c.card).border(1.dp, c.hairline, CircleShape).clickable(onClick = onBell)
                .semantics { contentDescription = "Notifications" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.NotificationsNone, contentDescription = null, tint = c.ink, modifier = Modifier.size(20.dp))
            if (hasAlerts) Box(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 8.dp).size(8.dp).border(1.5.dp, c.card, CircleShape).background(c.accent, CircleShape))
        }
    }
}

@Composable
private fun loadTint(load: String) = when (load) {
    "BUSY" -> colors.nonVeg
    "MODERATE" -> colors.amber
    else -> colors.veg
}

/** One 34dp line: amber when the kitchen is paused or closed, sage when it's open. */
@Composable
private fun StatusStrip(app: AppModel, catalog: Catalog?, now: Instant, cartHasItems: Boolean) {
    val c = colors
    val store = catalog?.store ?: return
    val snooze = snoozeOf(store, now)
    val daypart = catalog.daypartContext?.takeIf { !it.isStoreOpen }
    val opens = parseTime(daypart?.nextOpenTimeIst)
    val schedule: ((Schedule) -> Unit) = { slot ->
        app.cart.setOptions { it.copy(schedule = slot) }
        if (cartHasItems) app.go(Routes.CHECKOUT)
    }
    val (text, action) = when {
        snooze != null -> t("home.pausedStrip", "time" to countdown(snooze.secondsLeft(now))) to { schedule(Schedule.At(afterSnoozeSlot(snooze))) }
        !store.isAcceptingOnlineOrders -> t("home.pausedShort") to null
        daypart != null -> (if (opens != null) t("home.closedStrip", "time" to clockLabel(opens)) else t("home.closed.body")) to opens?.let { { schedule(Schedule.At(it)) } }
        else -> null to null
    }
    val warn = text != null
    Row(
        Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp).fillMaxWidth().height(34.dp).clip(RoundedCornerShape(10.dp))
            .background(if (warn) c.amberTint else c.vegTint).padding(start = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (warn) Icons.Rounded.Schedule else Icons.Rounded.Verified, contentDescription = null, tint = if (warn) c.amber else c.veg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text ?: t("home.trust"),
            style = MaterialTheme.typography.labelMedium, color = if (warn) c.amber else c.veg,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (action != null) {
            Row(
                Modifier.height(26.dp).clip(PillShape).background(c.card).clickable(onClick = action).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t("home.schedule"), style = MaterialTheme.typography.labelSmall, color = c.amber)
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = c.amber, modifier = Modifier.size(12.dp))
            }
        }
    }
}

@Composable
private fun SearchBar(app: AppModel, query: String, items: List<MenuItem>, onVoice: () -> Unit) {
    val c = colors
    val focus = LocalFocusManager.current
    val hints = remember(items) { searchHints(items) }
    var hint by remember { mutableIntStateOf(0) }
    LaunchedEffect(hints) {
        while (true) {
            delay(2_800)
            hint = (hint + 1) % hints.size
        }
    }
    Box(Modifier.fillMaxWidth().background(c.canvas).padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(
            Modifier.fillMaxWidth().height(46.dp).softShadow(2.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
                .background(c.card).border(1.dp, c.hairline, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                BasicTextField(
                    value = query,
                    onValueChange = app.menu::setQuery,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search" },
                )
                if (query.isEmpty()) {
                    AnimatedContent(
                        targetState = hint,
                        transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                        label = "hint",
                    ) { i ->
                        Text(
                            t("home.searchHint", "dish" to hints[i % hints.size]),
                            style = MaterialTheme.typography.bodyLarge, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val clearLabel = t("home.clear")
            val voiceLabel = t("home.voice")
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable {
                    if (query.isNotEmpty()) {
                        app.menu.setQuery("")
                    } else {
                        onVoice()
                    }
                }.semantics { contentDescription = if (query.isNotEmpty()) clearLabel else voiceLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (query.isNotEmpty()) Icons.Rounded.Close else Icons.Rounded.Mic, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Swiggy / Zepto style story rail of dish thumbnails, with an ember underline on the active one. */
@Composable
private fun CategoryRail(app: AppModel, catalog: Catalog, selectedId: Int?) {
    val categories = remember(catalog) { catalog.categories.sortedBy { it.displayOrder } }
    LazyRow(
        Modifier.padding(top = 6.dp),
        contentPadding = PaddingValues(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "all") { CategoryTile(t("home.all"), null, selectedId == null, isAll = true) { app.menu.setCategory(null) } }
        items(categories, key = { it.id }) { category ->
            val image = remember(catalog, category.id) {
                catalog.items.firstOrNull { it.categoryId == category.id && it.imageUrl != null }?.imageUrl
            }
            CategoryTile(category.name, app.mediaUrl(image), selectedId == category.id) { app.menu.setCategory(category.id) }
        }
    }
}

@Composable
private fun CategoryTile(label: String, imageUrl: String?, selected: Boolean, isAll: Boolean = false, onClick: () -> Unit) {
    val c = colors
    val shape = RoundedCornerShape(22.dp)
    val ring by animateColorAsState(if (selected) c.accent else Color.Transparent, label = "ring")
    val underline by animateDpAsState(if (selected) 22.dp else 0.dp, spring(dampingRatio = 0.7f), label = "underline")
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).border(2.dp, ring, shape).padding(3.dp), contentAlignment = Alignment.Center) {
            if (isAll) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(19.dp)).background(c.accentGradient), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.RestaurantMenu, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(26.dp))
                }
            } else {
                DishImage(imageUrl, label, Modifier.fillMaxSize(), shape = RoundedCornerShape(19.dp))
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            color = if (selected) c.ink else c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Box(Modifier.width(underline).height(3.dp).clip(PillShape).background(c.accent))
    }
}

@Composable
private fun RailSkeleton() {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(5) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(60.dp).shimmer(RoundedCornerShape(20.dp)))
                Box(Modifier.width(44.dp).height(10.dp).shimmer(PillShape))
            }
        }
    }
}

@Composable
private fun FilterStrip(
    filters: Set<MenuFilter>,
    expressOnly: Boolean,
    dietaryOnly: Boolean,
    hasDietaryPrefs: Boolean,
    truePriceMode: Boolean,
    onToggle: (MenuFilter) -> Unit,
    onToggleExpress: () -> Unit,
    onToggleDietary: () -> Unit,
    onToggleTruePrice: () -> Unit,
) {
    val c = colors
    LazyRow(
        Modifier.padding(top = 4.dp, bottom = 4.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "express") {
            Chip(t("express.chip"), expressOnly, onToggleExpress, icon = Icons.Rounded.Bolt, iconTint = c.accent, height = 32.dp)
        }
        if (hasDietaryPrefs) {
            item(key = "diet") {
                Chip(t("diet.filterChip"), dietaryOnly, onToggleDietary, icon = Icons.Rounded.VerifiedUser, iconTint = c.veg, height = 32.dp)
            }
        }
        items(MenuFilter.entries.toList(), key = { it.name }) { f ->
            val on = f in filters
            when (f) {
                MenuFilter.VEG -> Chip(t(f.labelKey), on, { onToggle(f) }, height = 32.dp, leading = { VegMark(true, 12.dp) })
                MenuFilter.BESTSELLER -> Chip(t(f.labelKey), on, { onToggle(f) }, icon = Icons.Rounded.Star, iconTint = c.star, height = 32.dp)
                MenuFilter.UNDER_199 -> Chip(t(f.labelKey), on, { onToggle(f) }, icon = Icons.Rounded.Savings, iconTint = c.veg, height = 32.dp)
                MenuFilter.SPICY -> Chip(t(f.labelKey), on, { onToggle(f) }, icon = Icons.Rounded.LocalFireDepartment, iconTint = c.nonVeg, height = 32.dp)
            }
        }
        item(key = "true-price") {
            Chip(t("truePrice.pill"), truePriceMode, onToggleTruePrice, icon = Icons.Rounded.PriceCheck, iconTint = c.veg, height = 32.dp)
        }
    }
}

/** Ticket-style offer cards: gradient stub, badge, headline, one-tap copy & apply. */
@Composable
private fun OffersStrip(offers: List<Offer>, appliedCode: String?, onApply: (Offer) -> Unit) {
    Column(Modifier.padding(top = 14.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("home.offers"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(offers, key = { it.id }) { offer -> OfferTicket(offer, offer.code == appliedCode) { onApply(offer) } }
        }
    }
}

@Composable
private fun OfferTicket(offer: Offer, applied: Boolean, onApply: () -> Unit) {
    val c = colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        // Height follows the two text lines (taller Tamil glyphs, larger font scales) instead of a fixed 68dp
        // that clipped the "Min ₹399 · Code" line against the bottom border.
        Modifier.width(284.dp).heightIn(min = 72.dp).height(IntrinsicSize.Min)
            .softShadow(2.dp, shape).clip(shape).background(c.card).border(1.dp, c.hairline, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(Brush.verticalGradient(listOf(c.accent, c.star))))
        Spacer(Modifier.width(10.dp))
        IconBadge(Icons.Rounded.LocalOffer, size = 38.dp, iconSize = 20.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(offer.title.ifBlank { offer.code }, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                offer.minOrderAmount.takeIf { it > 0 }?.let { t("offer.min", "amount" to rupees(it)) },
                t("offer.code", "code" to offer.code),
            ).joinToString(" · ")
            Text(sub, style = MaterialTheme.typography.bodySmall, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(6.dp))
        Row(
            Modifier.padding(end = 10.dp).height(30.dp).clip(PillShape)
                .background(if (applied) c.vegTint else c.accentTint)
                .clickable(enabled = !applied, onClick = onApply).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (applied) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.veg, modifier = Modifier.size(14.dp))
            Text(t(if (applied) "offer.applied" else "offer.apply"), style = MaterialTheme.typography.labelSmall, color = if (applied) c.veg else c.accent)
        }
    }
}

/** Two-up quick launchers placed right after the lead dishes. */
@Composable
private fun BentoStrip(onCombo: () -> Unit, onGroup: () -> Unit) {
    val c = colors
    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BentoTile(
            Icons.Rounded.LunchDining, t("home.combo"), t("home.comboSub", "amount" to rupees(COMBO_FLAT_CAP.toDouble())),
            Brush.linearGradient(listOf(c.accentTint, c.amberTint)), c.accent, Modifier.weight(1f), onCombo,
        )
        BentoTile(
            Icons.Rounded.Groups, t("home.groupOrder"), t("home.groupSub"),
            Brush.linearGradient(listOf(c.vegTint, c.card)), c.veg, Modifier.weight(1f), onGroup,
        )
    }
}

@Composable
private fun BentoTile(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, fill: Brush, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    val c = colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.height(72.dp).softShadow(2.dp, shape).clip(shape).background(c.card).background(fill).border(1.dp, c.hairline, shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint = tint, background = c.card, size = 40.dp, iconSize = 22.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FlashDropCard(app: AppModel, item: MenuItem, title: String, percent: Int, left: Int, seconds: Long, onClick: () -> Unit) {
    val c = colors
    SandosCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = c.accentTint, border = c.accent.copy(alpha = 0.25f), onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.size(52.dp), shape = RoundedCornerShape(12.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                    Text(t("flash.title"), style = MaterialTheme.typography.labelSmall, color = c.accent)
                }
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t("flash.left", "percent" to percent, "n" to left), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(c.accent).padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text(countdown(seconds), style = numeric(13), color = c.onAccent)
            }
        }
    }
}

@Composable
private fun DishSkeleton() {
    Row(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.weight(1f).padding(end = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(width = 70.dp, height = 14.dp).shimmer(PillShape))
            Box(Modifier.fillMaxWidth(0.75f).height(18.dp).shimmer())
            Box(Modifier.size(width = 56.dp, height = 16.dp).shimmer())
            Box(Modifier.fillMaxWidth().height(12.dp).shimmer())
            Box(Modifier.fillMaxWidth(0.6f).height(12.dp).shimmer())
        }
        Box(Modifier.size(124.dp).shimmer(RoundedCornerShape(16.dp)))
    }
}

/** Flagship dish row: copy on the left, a 124dp photo with a floating ADD / stepper on the right. */
@Composable
fun DishCard(
    app: AppModel,
    item: MenuItem,
    inCart: Int,
    favorite: Boolean,
    onOpen: () -> Unit,
    onPlayStory: (() -> Unit)? = null,
    divider: Boolean = true,
) {
    val signedIn by app.deps.signedIn.collectAsState()
    val account by app.account.state.collectAsState()
    val features by app.deps.featurePrefs.state.collectAsState()
    val (dietaryPrefs, _) = activeDietaryPrefs(app)
    val c = colors
    val haptic = LocalHapticFeedback.current
    val customisable = item.modifierGroups.isNotEmpty()
    val allowed = tierAllows(account.me?.loyaltyTier, item)
    val cap = stockCap(item)
    val spicy = matches(item, setOf(MenuFilter.SPICY))
    val dietMatch = matchesDietaryPassport(item, dietaryPrefs)
    val allergenConflicts = remember(item.allergens, dietaryPrefs) { conflictingAllergens(item, dietaryPrefs) }
    val hardLockConflicts = remember(item.allergens, item.name, item.description, features.allergenHardLockEnabled, features.lockedAllergens) {
        hardLockedAllergenConflicts(item, features.allergenHardLockEnabled, features.lockedAllergens)
    }
    var showHardLockConfirm by remember(item.id) { mutableStateOf(false) }
    val shownPrice = truePriceAmount(effectivePrice(item), features.truePriceMode)
    val showStoryBadge = onPlayStory != null && (item.isBestseller || item.videoUrl != null || item.imageUrl != null)

    val performDirectAdd: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        app.addToCart(CartLine(menuItemId = item.id, name = item.name, isVeg = item.isVeg, unitPrice = unitPrice(item, emptyList())))
    }
    val add: () -> Unit = {
        if (customisable || !allowed) {
            onOpen()
        } else if (hardLockConflicts.isNotEmpty()) {
            showHardLockConfirm = true
        } else {
            performDirectAdd()
        }
    }
    val remove: () -> Unit = {
        val line = app.cart.state.value.lines.lastOrNull { it.menuItemId == item.id && !it.isCombo }
        if (line != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            app.cart.change(line.key, -1, app::capOf)
        } else {
            app.go(Routes.CHECKOUT)
        }
    }

    Column(Modifier.fillMaxWidth().alpha(if (hardLockConflicts.isNotEmpty()) 0.72f else 1f).clickable(onClick = onOpen)) {
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.weight(1f).padding(end = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VegMark(item.isVeg)
                    if (item.isBestseller) MicroBadge(t("menu.bestseller"), c.amber, c.amberTint, Icons.Rounded.Star)
                    if (spicy) MicroBadge(t("filter.spicy"), c.nonVeg, c.nonVegTint, Icons.Rounded.LocalFireDepartment)
                    if (dietMatch) MicroBadge(t("diet.matches"), c.veg, c.vegTint, Icons.Rounded.VerifiedUser)
                    if (hardLockConflicts.isNotEmpty()) MicroBadge(t("allergen.lockedBadge"), c.nonVeg, c.nonVegTint, Icons.Rounded.Lock)
                }
                Text(displayName(item), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(rupees(shownPrice), style = numeric(15, FontWeight.ExtraBold), color = c.ink)
                    if (item.discountPercent > 0) {
                        Text(rupees(item.price), style = numeric(12, FontWeight.Medium), color = c.inkMuted, textDecoration = TextDecoration.LineThrough)
                        MicroBadge("${item.discountPercent.toInt()}% OFF", c.veg, c.vegTint)
                    }
                }
                if (features.truePriceMode) {
                    Text(t("truePrice.badge"), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = c.veg)
                }
                if (item.ratingCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = c.star, modifier = Modifier.size(14.dp))
                        Text(ratingLabel(item.ratingAvg), style = MaterialTheme.typography.labelMedium, color = c.ink)
                        Text("(${item.ratingCount})", style = MaterialTheme.typography.labelMedium, color = c.inkMuted)
                    }
                }
                val description = displayDescription(item)
                if (description.isNotBlank()) {
                    Text(
                        description,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = c.inkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (allergenConflicts.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.amber, modifier = Modifier.size(14.dp))
                        Text(t("diet.allergenWarn", "list" to allergenConflicts.joinToString()), style = MaterialTheme.typography.labelSmall, color = c.amber)
                    }
                }
                item.stockCount?.takeIf { it in 1..5 }?.let {
                    Text(t("menu.onlyLeft", "n" to it), style = MaterialTheme.typography.labelMedium, color = c.amber)
                }
            }
            Column(Modifier.width(124.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(124.dp)) {
                    DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.fillMaxSize(), scrim = true, dimmed = !item.isAvailable)
                    if (showStoryBadge) {
                        Row(
                            Modifier.align(Alignment.TopStart).padding(6.dp).clip(PillShape).background(Color.Black.copy(alpha = 0.56f))
                                .clickable { onPlayStory?.invoke() }.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = t("story.badge"), tint = Color.White, modifier = Modifier.size(12.dp))
                            Text(t("story.badge"), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = Color.White)
                        }
                    }
                    FavouriteButton(favorite, Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (signedIn) app.account.toggleFavorite(item.id) else app.go(Routes.AUTH)
                    }
                    AddButton(
                        count = inCart,
                        available = item.isAvailable,
                        canAdd = inCart < cap,
                        onAdd = add,
                        onRemove = remove,
                        modifier = Modifier.align(Alignment.BottomCenter).offset(y = 14.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                if (customisable && item.isAvailable) {
                    Text(t("menu.customisable"), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium), color = c.inkMuted)
                }
            }
        }
        if (divider) HairlineDivider(Modifier.padding(horizontal = 16.dp))
    }
    if (showHardLockConfirm) {
        AllergenHardLockDialog(
            dishName = displayName(item),
            conflicts = hardLockConflicts,
            onCancel = { showHardLockConfirm = false },
            onOverrideConfirm = {
                showHardLockConfirm = false
                performDirectAdd()
            },
        )
    }
}

@Composable
private fun FavouriteButton(favorite: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scale = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(favorite) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        scale.animateTo(1.3f, spring(dampingRatio = 0.4f, stiffness = 900f))
        scale.animateTo(1f, spring(dampingRatio = 0.5f))
    }
    val label = t("nav.favorites")
    Box(
        modifier.size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.32f)).clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = null,
            tint = if (favorite) Color(0xFFFF4D5E) else Color.White,
            modifier = Modifier.size(17.dp).scale(scale.value),
        )
    }
}

/** 96×36 ADD button that morphs into a solid ember stepper once the dish is in the cart. */
@Composable
private fun AddButton(count: Int, available: Boolean, canAdd: Boolean, onAdd: () -> Unit, onRemove: () -> Unit, modifier: Modifier) {
    val c = colors
    val shape = RoundedCornerShape(10.dp)
    Box(modifier.shadow(6.dp, shape, clip = false)) {
        AnimatedContent(
            targetState = count > 0,
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.9f)) using SizeTransform(clip = false) },
            label = "add",
        ) { has ->
            if (!has) {
                Box(
                    Modifier.size(96.dp, 36.dp).clip(shape).background(c.addButton)
                        .border(1.dp, if (available) c.accent else c.hairline, shape)
                        .clickable(enabled = available, onClick = onAdd),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t(if (available) "menu.add" else "menu.soldOut"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, fontSize = if (available) 15.sp else 11.sp),
                        color = if (available) c.accent else c.inkMuted,
                    )
                    if (available) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = c.accent, modifier = Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 4.dp).size(12.dp))
                    }
                }
            } else {
                Row(
                    Modifier.size(96.dp, 36.dp).clip(shape).background(Brush.horizontalGradient(listOf(c.accent, c.accentDeep))),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = onRemove).semantics { contentDescription = "Decrease" }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Remove, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(18.dp))
                    }
                    AnimatedContent(
                        targetState = count,
                        transitionSpec = {
                            if (targetState > initialState) (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                            else (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut())
                        },
                        label = "count",
                    ) { n -> Text("$n", style = numeric(15, FontWeight.ExtraBold), color = c.onAccent) }
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clickable(enabled = canAdd, onClick = onAdd).semantics { contentDescription = "Increase" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = if (canAdd) c.onAccent else c.onAccent.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** Docked ember bar above the bottom navigation while the cart has items. */
@Composable
fun FloatingCartBar(app: AppModel, modifier: Modifier = Modifier) {
    val cart by app.cart.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val c = colors
    AnimatedVisibility(
        visible = cart.lines.isNotEmpty(),
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier,
    ) {
        val count = cartCount(cart.lines)
        val total = previewTotal(cart.lines)
        val store = menu.catalog?.store
        val freebie = cart.freebie(menu.catalog?.todaysOffer)
        // Today's freebie nudge wins over the free-delivery hint: it is the bigger reward and needs the same action.
        val freebieText = freebieCaption(freebie)
        val caption = freebieText ?: if (settings.mode == "DELIVERY" && store != null && store.freeDeliveryAbove > 0) {
            val gap = cart.quote?.freeDeliveryGap ?: (store.freeDeliveryAbove - total).coerceAtLeast(0.0)
            if (gap > 0) t("cart.freeGap", "amount" to rupees(gap)) else t("cart.freeUnlocked")
        } else {
            null
        }
        val captionIcon = when {
            freebieText == null -> Icons.Rounded.DeliveryDining
            freebie?.stage == FreebieStage.UNLOCKED -> null // the copy leads with its own 🎉
            else -> Icons.Rounded.Redeem
        }
        val items = menu.catalog?.items.orEmpty()
        val thumbs = cart.lines.mapNotNull { line -> (line.menuItemId ?: line.comboItems.firstOrNull()?.menuItemId)?.let { id -> items.firstOrNull { it.id == id } } }
            .distinctBy { it.id }.take(2)
        val shape = RoundedCornerShape(16.dp)
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth().height(62.dp)
                .shadow(8.dp, shape, ambientColor = c.accent, spotColor = c.accent).clip(shape)
                .background(Brush.horizontalGradient(listOf(c.accent, c.accentDeep)))
                .clickable {
                    // "Tap to claim": the tap that opens the cart also takes the earned freebie.
                    if (freebie?.stage == FreebieStage.UNLOCKED) app.cart.setFreebieClaimed(freebie.offerId, true)
                    app.go(Routes.CHECKOUT)
                }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (thumbs.isEmpty()) {
                IconBadge(Icons.Rounded.ShoppingBag, tint = c.onAccent, background = Color.White.copy(alpha = 0.18f), size = 38.dp)
            } else {
                Box(Modifier.width(38.dp + 20.dp * (thumbs.size - 1)).height(38.dp)) {
                    thumbs.forEachIndexed { i, item ->
                        DishImage(
                            app.mediaUrl(item.imageUrl), item.name,
                            Modifier.offset(x = 20.dp * i).size(38.dp).border(2.dp, Color.White, CircleShape),
                            shape = CircleShape,
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(itemCount(count) + " · " + rupees(total), style = numeric(15, FontWeight.ExtraBold), color = c.onAccent, maxLines = 1)
                if (caption != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (captionIcon != null) Icon(captionIcon, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(13.dp))
                        Text(caption, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Text(t("cart.view"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = c.onAccent)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun CartStepper(app: AppModel, line: CartLine) {
    Stepper(line.quantity, { delta -> app.cart.change(line.key, delta, app::capOf) }, compact = true)
}

/** Kitchen pulse line used in the branch picker. */
@Composable
private fun KitchenPulse(store: Store, mode: String) {
    val tint = loadTint(store.liveKitchenLoad)
    val eta = if (mode == "DELIVERY") store.liveDeliveryEtaMins else store.livePickupEtaMins
    val suffix = eta?.let { " · " + t("pulse.eta", "n" to it) }.orEmpty()
    Row(verticalAlignment = Alignment.CenterVertically) {
        PulseDot(tint, 6.dp)
        Text(t("pulse.${store.liveKitchenLoad}") + suffix, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

/** In-app offers & updates: kitchen status, live flash drops and coupons. */
@Composable
private fun NotificationsSheet(app: AppModel, now: Instant, onApply: (Offer) -> Unit, onDismiss: () -> Unit) {
    val menu by app.menu.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val cart by app.cart.state.collectAsState()
    val c = colors
    val catalog = menu.catalog
    Sheet(onDismiss) {
        Text(t("home.notifications"), style = MaterialTheme.typography.titleLarge)
        val store = catalog?.store
        if (store != null) {
            SandosCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Storefront, tint = loadTint(store.liveKitchenLoad), background = c.cardSunken)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("home.kitchenNow"), style = MaterialTheme.typography.titleSmall)
                        KitchenPulse(store, settings.mode)
                        snoozeOf(store, now)?.let { s ->
                            Text(s.reason ?: t("home.paused.body"), style = MaterialTheme.typography.bodySmall, color = c.amber)
                        }
                    }
                }
            }
        }
        val drops = catalog?.activeFlashDrops.orEmpty().filter { d -> (parseTime(d.expiresAtIst)?.epochSecond ?: 0) > now.epochSecond }
        drops.forEach { drop ->
            SandosCard(padding = 14.dp, color = c.accentTint) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Bolt, background = c.card)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(drop.title, style = MaterialTheme.typography.titleSmall)
                        Text(t("flash.left", "percent" to drop.discountPercent, "n" to drop.remainingQty), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                    val left = (parseTime(drop.expiresAtIst)?.epochSecond ?: 0) - now.epochSecond
                    Text(countdown(left), style = numeric(14), color = c.accent)
                }
            }
        }
        val offers = catalog?.offers.orEmpty()
        offers.forEach { offer ->
            val applied = cart.options.offerCode == offer.code || cart.quote?.appliedOfferCode == offer.code
            SandosCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.LocalOffer)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(offer.title.ifBlank { offer.code }, style = MaterialTheme.typography.titleSmall)
                        offer.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.inkMuted, maxLines = 2) }
                        Text(t("offer.code", "code" to offer.code), style = MaterialTheme.typography.labelMedium, color = c.accent)
                    }
                    Row(
                        Modifier.height(30.dp).clip(PillShape).background(if (applied) c.vegTint else c.accentTint)
                            .clickable(enabled = !applied) { onApply(offer) }.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(t(if (applied) "offer.applied" else "offer.apply"), style = MaterialTheme.typography.labelSmall, color = if (applied) c.veg else c.accent)
                    }
                }
            }
        }
        if (drops.isEmpty() && offers.isEmpty()) {
            Text(t("home.noNotifications"), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted, modifier = Modifier.padding(vertical = 8.dp))
        }
    }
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
    val c = colors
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
        }, Modifier.fillMaxWidth(), icon = Icons.Rounded.MyLocation)
        menu.stores.forEach { store ->
            val selected = store.code == settings.storeCode
            SandosCard(
                color = if (selected) c.accentTint else null,
                border = if (selected) c.accent.copy(alpha = 0.4f) else null,
                padding = 14.dp,
                onClick = {
                    app.menu.selectStore(store.code)
                    app.cart.requote()
                    onDismiss()
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Storefront, background = if (selected) c.card else c.accentTint)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(shortBranchName(store.name), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        store.address?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.inkMuted, maxLines = 2) }
                        KitchenPulse(store, settings.mode)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            store.distanceKm?.let { Text(t("branch.km", "n" to "%.1f".format(it)), style = MaterialTheme.typography.labelMedium, color = c.inkMuted) }
                            if (store.isWithinDeliveryRadius == false) Text(t("branch.outside"), style = MaterialTheme.typography.labelMedium, color = c.amber)
                        }
                    }
                    if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.accent)
                }
            }
        }
    }
}
