package com.sandos.app.ui.features

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sandos.app.data.YourUsual
import com.sandos.app.domain.paymentMethods
import com.sandos.app.domain.rupees
import com.sandos.app.domain.usualCartLines
import com.sandos.app.domain.usualSummary
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** #2 1-Tap "Slide to Reorder" Bottom Sheet for Your Usual. */
@Composable
fun SlideToReorderSheet(
    app: AppModel,
    usual: YourUsual,
    onDismiss: () -> Unit,
) {
    val account by app.account.state.collectAsState()
    val settings by app.prefs.settings.collectAsState()
    val cart by app.cart.state.collectAsState()
    val language = LocalLanguage.current
    val c = colors

    val result = remember(usual, app.items()) { usualCartLines(usual, app.items()) }
    val defaultAddress = account.addresses.firstOrNull { it.isDefault } ?: account.addresses.firstOrNull()
    // Express reorder never opens a payment sheet, so it offers only pay-at-door / counter methods.
    val methods = com.sandos.app.domain.features.offlinePaymentMethods(paymentMethods(settings.mode))
    val defaultPayment = cart.options.payment?.takeIf { it in methods } ?: methods.first()
    val canExpressPlace = result.lines.isNotEmpty() && (settings.mode != "DELIVERY" || defaultAddress != null)

    Sheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Bolt, tint = c.accent, background = c.accentTint)
            Column(Modifier.weight(1f)) {
                Text(t("usual.slideTitle"), style = MaterialTheme.typography.titleLarge)
                Text(usualSummary(usual, language), style = MaterialTheme.typography.bodySmall, color = c.inkMuted, maxLines = 2)
            }
            Text(rupees(usual.totalPrice), style = numeric(18, FontWeight.ExtraBold), color = c.accent)
        }

        if (result.skipped > 0) {
            Text(t("usual.partial"), style = MaterialTheme.typography.bodySmall, color = c.amber)
        }

        SandosCard(padding = 14.dp) {
            if (settings.mode == "DELIVERY") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("usual.defaultAddr"), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                        Text(
                            defaultAddress?.let { "${t("label.${it.label}")} · ${it.addressLine1}" } ?: t("checkout.needAddress"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (defaultAddress == null) c.nonVeg else c.ink,
                            maxLines = 1,
                        )
                    }
                    if (defaultAddress == null) {
                        TextAction(t("address.new"), { onDismiss(); app.go(Routes.ADDRESSES) })
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Payments, contentDescription = null, tint = c.veg, modifier = Modifier.size(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("usual.defaultPay"), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                    Text(t("pay.$defaultPayment"), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        SlideToConfirmBar(
            hint = if (cart.placing) t("usual.slideDone") else t("usual.slideHint"),
            enabled = canExpressPlace && !cart.placing,
            onConfirmed = {
                app.cart.placeExpressUsual(result.lines, defaultAddress?.id, defaultPayment) { order ->
                    app.orders.load()
                    app.account.load()
                    onDismiss()
                    app.go(Routes.tracker(order.id))
                }
            },
        )

        SecondaryButton(
            t("usual.addAgain"),
            {
                result.lines.forEach { app.addToCart(it) }
                onDismiss()
                app.go(Routes.CHECKOUT)
            },
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun SlideToConfirmBar(
    hint: String,
    enabled: Boolean,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = colors
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thumbSizeDp = 48.dp
    val trackPaddingDp = 4.dp
    var confirmed by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier.fillMaxWidth().height(56.dp).clip(PillShape)
            .background(if (enabled) c.accentTint else c.cardSunken)
            .border(1.dp, if (enabled) c.accent.copy(alpha = 0.35f) else c.hairline, PillShape)
            .padding(trackPaddingDp),
    ) {
        val maxOffsetPx = with(density) { (maxWidth - thumbSizeDp).toPx().coerceAtLeast(1f) }
        val offsetX = remember { Animatable(0f) }
        val progress = (offsetX.value / maxOffsetPx).coerceIn(0f, 1f)

        Box(
            Modifier.fillMaxWidth(progress.coerceAtLeast(0.08f)).height(thumbSizeDp)
                .clip(PillShape).background(c.accent.copy(alpha = 0.22f + 0.65f * progress)),
        )
        Text(
            hint,
            style = MaterialTheme.typography.labelLarge,
            color = if (progress > 0.55f) c.onAccent else c.accent,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 52.dp),
            maxLines = 1,
        )
        Box(
            Modifier.offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(CircleShape)
                .background(if (enabled) c.accentGradient else androidx.compose.ui.graphics.SolidColor(c.inkMuted))
                .pointerInput(enabled, maxOffsetPx) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (offsetX.value >= maxOffsetPx * 0.78f && !confirmed) {
                                    confirmed = true
                                    offsetX.animateTo(maxOffsetPx, spring())
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onConfirmed()
                                } else {
                                    offsetX.animateTo(0f, spring())
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { offsetX.animateTo(0f, spring()) }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            if (!confirmed) {
                                scope.launch {
                                    offsetX.snapTo((offsetX.value + dragAmount).coerceIn(0f, maxOffsetPx))
                                }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (confirmed) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = hint,
                tint = c.onAccent,
            )
        }
    }
}
