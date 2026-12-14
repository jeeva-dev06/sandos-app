package com.sandos.app.ui.features

import androidx.compose.runtime.staticCompositionLocalOf
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sandos.app.data.Order
import com.sandos.app.domain.features.GatewayResult
import com.sandos.app.domain.features.PayInterrupt
import com.sandos.app.domain.features.PayStep
import com.sandos.app.state.CartViewModel
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t

fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** The subtle badge shown beside "Payment" while the server uses a Razorpay test key. */
@Composable
fun TestModeBadge() {
    val c = colors
    MicroBadge(t("razorpay.testMode"), c.amber, c.amberTint, icon = Icons.Rounded.Science)
}

/** Preloads Checkout on entering the cart, and reads the payment config once. */
@Composable
fun RazorpayCheckoutPreload(cart: CartViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        RazorpayLauncher.preload(context)
        cart.loadPaymentsConfig()
    }
}

/**
 * How the Razorpay sheet is opened: the real SDK in the app; journey tests provide a stand-in that records the
 * attempt, then feed the gateway's result back exactly as `MainActivity` does.
 */
val LocalRazorpayOpener = staticCompositionLocalOf<(android.app.Activity, com.sandos.app.data.features.RazorpayOrder, com.sandos.app.data.Order) -> Boolean> {
    RazorpayLauncher::open
}

/** Opens the Razorpay sheet exactly once for each attempt the cart asks for. */
@Composable
fun RazorpayGatewayEffect(cart: CartViewModel, step: PayStep) {
    val context = LocalContext.current
    val open = LocalRazorpayOpener.current
    val waiting = step as? PayStep.AwaitingGateway
    LaunchedEffect(waiting?.rzp?.razorpayOrderId, waiting?.opened) {
        if (waiting == null || waiting.opened) return@LaunchedEffect
        val activity = context.findActivity()
        if (activity != null && open(activity, waiting.rzp, waiting.order)) {
            cart.gatewayOpened()
        } else {
            cart.onGatewayResult(GatewayResult.Failed(-1, null))
        }
    }
}

/** A one-line status above the pay button while the order is placed, the sheet opens or the payment is checked. */
@Composable
fun PaymentProgressLine(step: PayStep) {
    val key = when (step) {
        PayStep.PlacingOrder -> "razorpay.placing"
        is PayStep.CreatingAttempt, is PayStep.AwaitingGateway -> "razorpay.opening"
        is PayStep.Verifying -> "razorpay.verifying"
        else -> return
    }
    val c = colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(14.dp), color = c.accent, strokeWidth = 2.dp)
        Text(t(key), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
    }
}

/**
 * After a cancel or failure: the cart is untouched, and the customer chooses to try UPI again or pay in cash
 * (at the door for delivery, at the counter for pickup).
 */
@Composable
fun PaymentInterruptedSheet(
    cart: CartViewModel,
    step: PayStep.Interrupted,
    mode: String,
    onPlaced: (Order) -> Unit,
    onSignIn: () -> Unit,
) {
    val c = colors
    if (step.reason == PayInterrupt.SIGN_IN) {
        // Never a dead-end "Not authenticated": sign in with OTP, come straight back, and UPI carries on.
        Sheet(onDismiss = { cart.dismissPayment() }, footer = {
            PrimaryButton(t("razorpay.signInToPay"), onSignIn, icon = Icons.Rounded.Lock)
        }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
                Text(t("razorpay.signInTitle"), style = MaterialTheme.typography.titleLarge)
            }
            Text(t(step.reason.messageKey), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
            TextAction(t("razorpay.close"), { cart.dismissPayment() })
        }
        return
    }
    Sheet(onDismiss = { cart.dismissPayment() }, footer = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(
                t(if (mode == "DELIVERY") "razorpay.switchCash" else "razorpay.switchCounter"),
                { cart.switchToCash(onPlaced) },
                Modifier.weight(1f),
            )
            PrimaryButton(t("razorpay.retry"), { cart.retryPayment() }, Modifier.weight(1f), icon = Icons.Rounded.Payments)
        }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.amber, modifier = Modifier.size(22.dp))
            Text(t("razorpay.title"), style = MaterialTheme.typography.titleLarge)
        }
        Text(t(step.reason.messageKey), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
        step.detail?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.inkMuted) }
        TextAction(t("razorpay.close"), { cart.dismissPayment() })
    }
}
