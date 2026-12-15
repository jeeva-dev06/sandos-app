package com.sandos.app.ui

import com.sandos.app.data.features.liteOverride
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sandos.app.BuildConfig
import com.sandos.app.appfunctions.SandosAppFunctions
import com.sandos.app.data.LiveSocket
import com.sandos.app.data.Network
import com.sandos.app.data.features.AbandonedCartScheduler
import com.sandos.app.domain.ACTIVE_STATUSES
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.DeepLink
import com.sandos.app.domain.FreebieStage
import com.sandos.app.domain.previewTotal
import com.sandos.app.domain.unitPrice
import com.sandos.app.notifications.LiveOrderNotifier
import com.sandos.app.state.AccountViewModel
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import com.sandos.app.state.GroupViewModel
import com.sandos.app.state.MenuViewModel
import com.sandos.app.state.OrdersViewModel
import com.sandos.app.state.PersonalViewModel
import com.sandos.app.state.RewardsViewModel
import com.sandos.app.state.V45ViewModel
import com.sandos.app.state.freebie
import com.sandos.app.ui.components.ConfettiBurstOverlay
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.shouldCelebrate
import com.sandos.app.ui.features.PipTrackerOverlay
import com.sandos.app.ui.features.SandosHaptic
import com.sandos.app.ui.features.SmartReorderSubstitutionSheet
import com.sandos.app.ui.features.sandosHaptic
import com.sandos.app.ui.screens.AddressesScreen
import com.sandos.app.ui.screens.AuthScreen
import com.sandos.app.ui.screens.CheckoutScreen
import com.sandos.app.ui.screens.DeleteAccountScreen
import com.sandos.app.ui.screens.FavoritesScreen
import com.sandos.app.ui.screens.GroupScreen
import com.sandos.app.ui.screens.HomeScreen
import com.sandos.app.ui.screens.LanguagePill
import com.sandos.app.ui.screens.LegalScreen
import com.sandos.app.ui.screens.OrdersScreen
import com.sandos.app.ui.screens.ProfileScreen
import com.sandos.app.ui.screens.PublicTrackScreen
import com.sandos.app.ui.screens.RewardsScreen
import com.sandos.app.ui.screens.TrackerScreen
import com.sandos.app.ui.theme.SandosTheme
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t
import com.sandos.app.widget.WidgetSnapshotStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private fun NavHostController.open(route: String) {
    if (route in Routes.TABS) {
        navigate(route) {
            popUpTo(Routes.HOME) { inclusive = route == Routes.HOME }
            launchSingleTop = true
        }
    } else {
        navigate(route) { launchSingleTop = true }
    }
}

@Composable
fun SandosRoot(
    deps: Deps,
    network: Network,
    menu: MenuViewModel,
    cart: CartViewModel,
    account: AccountViewModel,
    orders: OrdersViewModel,
    group: GroupViewModel,
    rewards: RewardsViewModel,
    personal: PersonalViewModel,
    v45: V45ViewModel,
    link: MutableStateFlow<DeepLink?>,
    inPipMode: StateFlow<Boolean> = MutableStateFlow(false),
    enterPiP: (() -> Unit)? = null,
) {
    val settings by deps.prefs.settings.collectAsState()
    val features by deps.featurePrefs.state.collectAsState()
    val isPip by inPipMode.collectAsState()
    val rootContext = LocalContext.current
    val basementLite = remember(features.liteOverride, rootContext) {
        val cm = rootContext.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val caps = runCatching { cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) } }.getOrNull()
        val downKbps = caps?.linkDownstreamBandwidthKbps
        val metered = cm?.isActiveNetworkMetered ?: false
        com.sandos.app.domain.features.isBasementLiteActive(features.liteOverride, downKbps, metered)
    }

    SandosTheme(settings.theme, settings.language, seniorSimpleMode = features.seniorSimpleMode, basementLite = basementLite) {
        val view = LocalView.current
        val dark = colors.isDark
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        val nav = rememberNavController()
        var referral by remember { mutableStateOf<String?>(null) }
        val app = remember(nav, enterPiP) {
            AppModel(
                deps, menu, cart, account, orders, group, rewards, personal, v45,
                mediaUrl = network::mediaUrl,
                appVersion = BuildConfig.VERSION_NAME,
                go = { nav.open(it) },
                back = { if (!nav.popBackStack()) nav.open(Routes.HOME) },
                setServerUrl = { url ->
                    val before = deps.prefs.value.serverUrl ?: BuildConfig.DEFAULT_API_URL
                    if ((url ?: BuildConfig.DEFAULT_API_URL) != before) {
                        deps.sessionEnded()
                        cart.clear()
                        orders.clear()
                        personal.clear()
                        v45.clear()
                        group.leave()
                        deps.prefs.update { it.copy(serverUrl = url, storeCode = null) }
                        menu.selectStore("")
                    }
                },
                enterPiP = enterPiP,
            )
        }
        val signedIn by deps.signedIn.collectAsState()
        val menuState by menu.state.collectAsState()
        val groupState by group.state.collectAsState()
        val personalState by personal.state.collectAsState()
        val scope = rememberCoroutineScope()

        // Lock-screen & Promoted Live Updates tracker + Glance widget sync
        val context = LocalContext.current
        val notifier = remember { LiveOrderNotifier(context) }
        val ordersState by orders.state.collectAsState()
        val todaysOffer by deps.todaysOffer.collectAsState()
        var askedNotifications by remember { mutableStateOf(false) }
        val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        LaunchedEffect(ordersState.current, ordersState.orders, settings.language, signedIn) {
            val all = if (!signedIn) emptyList() else (listOfNotNull(ordersState.current) + ordersState.orders).distinctBy { it.id }
            if (!signedIn) {
                notifier.cancelAll()
            } else {
                all.forEach { notifier.update(it, settings.language) }
                if (!askedNotifications && Build.VERSION.SDK_INT >= 33 && all.any { it.status in ACTIVE_STATUSES } && !notifier.canPost()) {
                    askedNotifications = true
                    notificationPermission.launch(LiveOrderNotifier.PERMISSION)
                }
            }
            WidgetSnapshotStore.sync(context, settings.language, all, todaysOffer, personalState.usual)
        }
        LaunchedEffect(todaysOffer, personalState.usual, settings.language) {
            val all = if (!signedIn) emptyList() else (listOfNotNull(ordersState.current) + ordersState.orders).distinctBy { it.id }
            WidgetSnapshotStore.sync(context, settings.language, all, todaysOffer, personalState.usual)
            SandosAppFunctions.pushLauncherShortcuts(context, settings.language)
        }

        // #18 Compact PiP view when user minimizes app while order is active
        if (isPip) {
            val activeOrder = ordersState.current?.takeIf { it.status in ACTIVE_STATUSES }
                ?: ordersState.orders.firstOrNull { it.status in ACTIVE_STATUSES }
            PipTrackerOverlay(activeOrder) {
                if (activeOrder != null) nav.open(Routes.tracker(activeOrder.id)) else nav.open(Routes.HOME)
            }
            return@SandosTheme
        }

        // Confetti & custom haptics (#21) + Abandoned-Cart WorkManager nudge (#34)
        val cartState by cart.state.collectAsState()
        val totalQty = remember(cartState.lines) { cartState.lines.sumOf { it.quantity } }
        var prevQty by remember { mutableIntStateOf(totalQty) }
        LaunchedEffect(totalQty) {
            if (totalQty > prevQty) view.sandosHaptic(SandosHaptic.ADD)
            prevQty = totalQty
        }
        LaunchedEffect(cartState.lines, settings.language) {
            AbandonedCartScheduler.sync(context, previewTotal(cartState.lines), settings.language, features.lastAbandonedNudgeEpochMs)
        }

        val freebieStage = cartState.freebie(todaysOffer)?.stage
        var lastStage by remember { mutableStateOf<FreebieStage?>(null) }
        var confetti by remember { mutableStateOf<Int?>(null) }
        LaunchedEffect(freebieStage) {
            if (freebieStage != null) {
                if (shouldCelebrate(lastStage, freebieStage)) {
                    confetti = (confetti ?: 0) + 1
                    view.sandosHaptic(SandosHaptic.FREEBIE_UNLOCKED)
                }
                lastStage = freebieStage
            }
        }

        LaunchedEffect(Unit) { menu.checkConfig() }
        LaunchedEffect(signedIn) {
            account.load()
            if (!signedIn) { orders.clear(); v45.clear() }
            if (menu.state.value.catalog != null) menu.refresh()
        }
        LifecycleStartEffect(signedIn, settings.serverUrl, settings.storeCode) {
            val socket = if (!signedIn) null else LiveSocket(
                network.socketClient, scope,
                baseUrl = { deps.prefs.value.serverUrl ?: BuildConfig.DEFAULT_API_URL },
                path = "/ws/app" + (deps.prefs.value.storeCode?.takeIf { it.isNotEmpty() }?.let { "?store_code=$it" }.orEmpty()),
                token = { deps.tokens.read()?.accessToken },
                onAuthRejected = { network.refresher.refresh(it) },
                onConnected = orders::setLive,
                onFrame = { frame ->
                    when {
                        frame.kind == "CATALOG_UPDATED" -> menu.refresh()
                        orders.onFrame(frame) != null -> account.load()
                    }
                },
            ).also { it.start() }
            onStopOrDispose { socket?.stop() }
        }
        LifecycleStartEffect(groupState.code, settings.serverUrl) {
            val socket = groupState.code?.let { code ->
                LiveSocket(
                    network.socketClient, scope,
                    baseUrl = { deps.prefs.value.serverUrl ?: BuildConfig.DEFAULT_API_URL },
                    path = "/ws/group/$code",
                    onFrame = { if (it.kind == "GROUP_CART_UPDATED") group.reload() },
                ).also { it.start() }
            }
            onStopOrDispose { socket?.stop() }
        }

        val pending by link.collectAsState()
        LaunchedEffect(pending, menuState.catalog) {
            when (val target = pending) {
                is DeepLink.Group -> {
                    group.open(target.code)
                    nav.open(Routes.GROUP)
                }
                is DeepLink.Referral -> {
                    referral = target.code
                    nav.open(Routes.REWARDS)
                }
                is DeepLink.Tracker -> nav.open(Routes.tracker(target.orderId))
                is DeepLink.Track -> nav.open(Routes.track(target.token))
                is DeepLink.Action -> when (target.action) {
                    "track" -> {
                        val active = ordersState.orders.firstOrNull { it.status in ACTIVE_STATUSES } ?: ordersState.current
                        if (active != null) nav.open(Routes.tracker(active.id)) else nav.open(Routes.ORDERS)
                    }
                    "usual" -> {
                        app.quickAction.value = "usual"
                        nav.open(Routes.HOME)
                    }
                    "voice" -> {
                        app.quickAction.value = "voice"
                        nav.open(Routes.HOME)
                    }
                    "group" -> nav.open(Routes.GROUP)
                    "checkout" -> nav.open(Routes.CHECKOUT)
                }
                is DeepLink.AppFunction -> {
                    val active = ordersState.orders.firstOrNull { it.status in ACTIVE_STATUSES } ?: ordersState.current
                    val res = SandosAppFunctions.invoke(
                        target.fn,
                        target.query,
                        menuState.catalog?.items.orEmpty(),
                        personalState.usual,
                        active,
                        settings.language,
                    )
                    deps.notice.value = res.headline + if (res.details.isNotBlank()) ": ${res.details}" else ""
                    if (target.fn.lowercase().startsWith("search") && !target.query.isNullOrBlank()) {
                        menu.setQuery(target.query)
                        nav.open(Routes.HOME)
                    } else if (target.fn.lowercase().startsWith("reorder")) {
                        app.quickAction.value = "usual"
                        nav.open(Routes.HOME)
                    } else if (active != null) {
                        nav.open(Routes.tracker(active.id))
                    }
                }
                is DeepLink.SharedCart -> {
                    val itemsMap = menuState.catalog?.items.orEmpty().associateBy { it.id }
                    if (itemsMap.isEmpty()) return@LaunchedEffect
                    if (!target.storeCode.isNullOrBlank() && target.storeCode != settings.storeCode) {
                        menu.selectStore(target.storeCode)
                    }
                    val parsed = target.itemsSpec.split(',').mapNotNull { token ->
                        val parts = token.split(':')
                        val id = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                        val qty = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 20)
                        val item = itemsMap[id]?.takeIf { it.isAvailable } ?: return@mapNotNull null
                        val reqIds = item.modifierGroups.filter { it.isRequired && it.maxSelect == 1 }
                            .mapNotNull { g -> g.options.firstOrNull { it.isAvailable }?.id }
                        CartLine(
                            menuItemId = item.id,
                            name = item.name,
                            isVeg = item.isVeg,
                            unitPrice = unitPrice(item, reqIds),
                            quantity = qty,
                            optionIds = reqIds,
                            optionLabels = com.sandos.app.domain.optionLabels(item, reqIds),
                        )
                    }
                    if (parsed.isNotEmpty()) {
                        cart.replaceCart(parsed)
                        nav.open(Routes.CHECKOUT)
                    }
                }
                is DeepLink.TableQr -> {
                    if (!target.storeCode.isNullOrBlank() && target.storeCode != settings.storeCode) {
                        menu.selectStore(target.storeCode)
                    }
                    deps.prefs.update { it.copy(mode = "DINE_IN", tableNumber = target.tableNumber.take(10)) }
                    nav.open(Routes.HOME)
                }
                null -> return@LaunchedEffect
            }
            link.value = null
        }

        if (menuState.blocked) {
            GateScreen(app)
            return@SandosTheme
        }

        val snackbar = remember { SnackbarHostState() }
        val notice by deps.notice.collectAsState()
        LaunchedEffect(notice) {
            val text = notice ?: return@LaunchedEffect
            snackbar.showSnackbar(com.sandos.app.data.clientMessage(settings.language, text))
            deps.notice.value = null
        }
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route
        val smartPlan by app.smartReorderPlan.collectAsState()

        Box(Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = colors.canvas,
                contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = {
                    if (route in Routes.TABS) SandosBottomBar(route) { nav.open(it) }
                },
            ) { padding ->
                NavHost(
                    nav,
                    startDestination = Routes.HOME,
                    modifier = Modifier.fillMaxSize().padding(padding).then(
                        if (route in Routes.TABS) Modifier else Modifier.navigationBarsPadding(),
                    ),
                ) {
                    composable(Routes.HOME) { HomeScreen(app) }
                    composable(Routes.ORDERS) { OrdersScreen(app) }
                    composable(Routes.FAVORITES) { FavoritesScreen(app) }
                    composable(Routes.PROFILE) { ProfileScreen(app) }
                    composable(Routes.CHECKOUT) { CheckoutScreen(app) }
                    composable(Routes.AUTH) { AuthScreen(app) }
                    composable(Routes.ADDRESSES) { AddressesScreen(app) }
                    composable(Routes.LEGAL) { LegalScreen(app) }
                    composable(Routes.DELETE) { DeleteAccountScreen(app) }
                    composable(Routes.REWARDS) { RewardsScreen(app, referral) }
                    composable(Routes.GROUP) { GroupScreen(app) }
                    composable(Routes.TRACKER) { TrackerScreen(app, it.arguments?.getString("id")?.toIntOrNull() ?: 0) }
                    composable(Routes.TRACK) { PublicTrackScreen(app, it.arguments?.getString("token").orEmpty()) }
                }
            }
            ConfettiBurstOverlay(confetti, Modifier.fillMaxSize())
        }

        smartPlan?.let { plan ->
            SmartReorderSubstitutionSheet(app, plan) {
                app.smartReorderPlan.value = null
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val on: ImageVector, val off: ImageVector)

private val TAB_ITEMS = listOf(
    Tab(Routes.HOME, "nav.home", Icons.Rounded.Home, Icons.Outlined.Home),
    Tab(Routes.ORDERS, "nav.orders", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong),
    Tab(Routes.FAVORITES, "nav.favorites", Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
    Tab(Routes.PROFILE, "nav.profile", Icons.Rounded.Person, Icons.Outlined.Person),
)

@Composable
private fun SandosBottomBar(route: String?, onSelect: (String) -> Unit) {
    val c = colors
    Column(Modifier.fillMaxWidth().background(c.card)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TAB_ITEMS.forEach { tab ->
                val on = route == tab.route
                val pill by animateDpAsState(if (on) 56.dp else 32.dp, spring(dampingRatio = 0.7f), label = "tabPill")
                val bg by animateColorAsState(if (on) c.accentTint else Color.Transparent, label = "tabBg")
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(tab.route) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.width(pill).height(30.dp).clip(RoundedCornerShape(999.dp)).background(bg), contentAlignment = Alignment.Center) {
                        Icon(if (on) tab.on else tab.off, contentDescription = null, tint = if (on) c.accent else c.inkMuted, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        t(tab.label),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, letterSpacing = 0.sp),
                        color = if (on) c.ink else c.inkMuted, maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun GateScreen(app: AppModel) {
    val menu by app.menu.state.collectAsState()
    val config = menu.config ?: return
    val c = colors
    Box(Modifier.fillMaxSize().background(c.canvas).padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            LanguagePill(app)
            IconBadge(
                if (config.forceUpdate) Icons.Rounded.SystemUpdate else Icons.Rounded.Construction,
                size = 88.dp, iconSize = 40.dp,
            )
            if (config.forceUpdate) {
                Text(t("gate.update"), style = MaterialTheme.typography.displaySmall, color = c.ink, textAlign = TextAlign.Center)
                Text(t("gate.updateBody", "v" to (config.minSupportedVersion ?: "")), color = c.inkMuted, textAlign = TextAlign.Center)
            } else {
                Text(t("gate.maintenance"), style = MaterialTheme.typography.displaySmall, color = c.ink, textAlign = TextAlign.Center)
                config.maintenanceMessage?.let { Text(it, color = c.inkMuted, textAlign = TextAlign.Center) }
            }
            PrimaryButton(t("gate.retry"), { app.menu.checkConfig() }, icon = Icons.Rounded.Refresh)
        }
    }
}
