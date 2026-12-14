package com.sandos.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.Preferences
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.features.SmartReorderPlan
import com.sandos.app.domain.features.planSmartReorder
import com.sandos.app.domain.reorder
import com.sandos.app.domain.stockCap
import com.sandos.app.i18n.tr
import com.sandos.app.state.AccountViewModel
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import com.sandos.app.state.GroupViewModel
import com.sandos.app.state.MenuViewModel
import com.sandos.app.state.OrdersViewModel
import com.sandos.app.state.PersonalViewModel
import com.sandos.app.state.RewardsViewModel
import com.sandos.app.state.V45ViewModel
import kotlinx.coroutines.flow.MutableStateFlow

object Routes {
    const val HOME = "home"
    const val ORDERS = "orders"
    const val FAVORITES = "favorites"
    const val PROFILE = "profile"
    const val CHECKOUT = "checkout"
    const val AUTH = "auth"
    const val ADDRESSES = "addresses"
    const val LEGAL = "legal"
    const val DELETE = "delete"
    const val REWARDS = "rewards"
    const val GROUP = "group"
    const val TRACKER = "tracker/{id}"
    const val TRACK = "track/{token}"
    fun tracker(id: Int) = "tracker/$id"
    fun track(token: String) = "track/$token"
    val TABS = listOf(HOME, ORDERS, FAVORITES, PROFILE)
}

/** Everything a screen needs: the shared view models, preferences and navigation. */
class AppModel(
    val deps: Deps,
    val menu: MenuViewModel,
    val cart: CartViewModel,
    val account: AccountViewModel,
    val orders: OrdersViewModel,
    val group: GroupViewModel,
    val rewards: RewardsViewModel,
    val personal: PersonalViewModel,
    val v45: V45ViewModel,
    val mediaUrl: (String?) -> String?,
    val appVersion: String,
    val go: (String) -> Unit,
    val back: () -> Unit,
    val setServerUrl: (String?) -> Unit,
    val enterPiP: (() -> Unit)? = null,
) {
    val prefs: Preferences get() = deps.prefs
    val quickAction = MutableStateFlow<String?>(null)
    val smartReorderPlan = MutableStateFlow<SmartReorderPlan?>(null)

    fun capOf(menuItemId: Int): Int =
        stockCap(menu.state.value.catalog?.items?.firstOrNull { it.id == menuItemId })

    fun addToCart(line: CartLine) = cart.add(line, ::capOf)

    fun items(): List<MenuItem> = menu.state.value.catalog?.items.orEmpty()

    fun reorderToCart(order: Order) {
        val menuItems = items()
        val plan = planSmartReorder(order, menuItems)
        if (plan.substitutions.isNotEmpty()) {
            smartReorderPlan.value = plan
            return
        }
        val result = reorder(order, menuItems)
        val language = prefs.value.language
        if (result.lines.isEmpty()) {
            deps.notice.value = tr(language, "orders.reorderNone")
            return
        }
        result.lines.forEach { addToCart(it) }
        if (result.skipped > 0) deps.notice.value = tr(language, "orders.reorderSome")
        go(Routes.CHECKOUT)
    }
}

/** Starts an external app, ignoring devices that have nothing to handle the request. */
fun Context.launchSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}

fun Context.shareText(text: String) {
    launchSafely(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
}

fun Context.dial(phone: String) = launchSafely(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))

fun Context.email(address: String) = launchSafely(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$address")))

fun Context.openMap(lat: Double, lng: Double) = launchSafely(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng")))
