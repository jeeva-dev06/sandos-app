package com.sandos.app.ui

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sandos.app.BuildConfig
import com.sandos.app.data.LiveSocket
import com.sandos.app.data.Network
import com.sandos.app.domain.DeepLink
import com.sandos.app.state.AccountViewModel
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import com.sandos.app.state.GroupViewModel
import com.sandos.app.state.MenuViewModel
import com.sandos.app.state.OrdersViewModel
import com.sandos.app.state.RewardsViewModel
import com.sandos.app.ui.components.PrimaryButton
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
import kotlinx.coroutines.flow.MutableStateFlow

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
    link: MutableStateFlow<DeepLink?>,
) {
    val settings by deps.prefs.settings.collectAsState()
    SandosTheme(settings.theme, settings.language) {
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
        val app = remember(nav) {
            AppModel(
                deps, menu, cart, account, orders, group, rewards,
                mediaUrl = network::mediaUrl,
                appVersion = BuildConfig.VERSION_NAME,
                go = { nav.open(it) },
                back = { if (!nav.popBackStack()) nav.open(Routes.HOME) },
                setServerUrl = { url ->
                    val before = deps.prefs.value.serverUrl ?: BuildConfig.DEFAULT_API_URL
                    // Tokens belong to one server; never send them to another.
                    if ((url ?: BuildConfig.DEFAULT_API_URL) != before) {
                        deps.sessionEnded()
                        cart.clear()
                        orders.clear()
                        group.leave()
                        deps.prefs.update { it.copy(serverUrl = url, storeCode = null) }
                        menu.selectStore("")
                    }
                },
            )
        }
        val signedIn by deps.signedIn.collectAsState()
        val menuState by menu.state.collectAsState()
        val groupState by group.state.collectAsState()
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) { menu.checkConfig() }
        LaunchedEffect(signedIn) {
            account.load()
            if (!signedIn) orders.clear()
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
                onFrame = { frame -> if (frame.kind == "CATALOG_UPDATED") menu.refresh() else orders.onFrame(frame) },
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
        LaunchedEffect(pending) {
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
            snackbar.showSnackbar(text)
            deps.notice.value = null
        }
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route

        Scaffold(
            containerColor = colors.canvas,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (route in Routes.TABS) {
                    NavigationBar(containerColor = colors.card) {
                        listOf(
                            Triple(Routes.HOME, "nav.home", Icons.Filled.Home),
                            Triple(Routes.ORDERS, "nav.orders", Icons.Filled.ReceiptLong),
                            Triple(Routes.FAVORITES, "nav.favorites", Icons.Filled.Favorite),
                            Triple(Routes.PROFILE, "nav.profile", Icons.Filled.Person),
                        ).forEach { (target, label, icon) ->
                            NavigationBarItem(
                                selected = route == target,
                                onClick = { nav.open(target) },
                                icon = { Icon(icon, contentDescription = null) },
                                label = { Text(t(label)) },
                            )
                        }
                    }
                }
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
    }
}

/** Full-screen maintenance or force-update notice, driven by the server's app config. */
@Composable
private fun GateScreen(app: AppModel) {
    val menu by app.menu.state.collectAsState()
    val config = menu.config ?: return
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            LanguagePill(app)
            if (config.forceUpdate) {
                Text(t("gate.update"), style = MaterialTheme.typography.displaySmall, color = colors.ink)
                Text(t("gate.updateBody", "v" to (config.minSupportedVersion ?: "")), color = colors.inkMuted)
            } else {
                Text(t("gate.maintenance"), style = MaterialTheme.typography.displaySmall, color = colors.ink)
                config.maintenanceMessage?.let { Text(it, color = colors.inkMuted) }
            }
            PrimaryButton(t("gate.retry"), { app.menu.checkConfig() })
        }
    }
}
