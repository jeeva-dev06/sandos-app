package com.sandos.app.ui.screens

import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import com.sandos.app.ui.components.DelayApologyBanner
import com.sandos.app.ui.components.SplitBillButton
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sandos.app.data.Order
import com.sandos.app.data.ReviewBody
import com.sandos.app.data.SupportBody
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.ACTIVE_STATUSES
import com.sandos.app.domain.ServerUrl
import com.sandos.app.domain.clockLabel
import com.sandos.app.domain.countdown
import com.sandos.app.domain.dateTimeLabel
import com.sandos.app.domain.features.RIDER_TIP_PRESETS
import com.sandos.app.domain.features.careTipKeyForOrder
import com.sandos.app.data.features.MicroIssueResponse
import com.sandos.app.domain.features.isScratchEligible
import com.sandos.app.domain.features.needsUpiPayment
import com.sandos.app.domain.parseTime
import com.sandos.app.domain.rupees
import com.sandos.app.domain.timelineIndex
import com.sandos.app.domain.timelineSteps
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.EmptyState
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.HairlineDivider
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.KeyValue
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.Page
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.PulseDot
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.components.softShadow
import com.sandos.app.ui.dial
import com.sandos.app.ui.features.CanvasScratchCardSheet
import com.sandos.app.ui.features.ContinueOnDeviceCard
import com.sandos.app.ui.features.DineInRunningTabCard
import com.sandos.app.ui.features.FreshnessLedgerCard
import com.sandos.app.ui.features.GstMonthlyBundleCard
import com.sandos.app.ui.features.KitchenHygieneProofCard
import com.sandos.app.ui.features.PipFloatButton
import com.sandos.app.ui.features.ScratchCardPromoBanner
import com.sandos.app.ui.features.UpiIntentPayCard
import com.sandos.app.ui.features.WhatsAppLiveTrackCard
import com.sandos.app.domain.features.gstZipFilename
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalDining
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.sandos.app.ui.launchSafely
import com.sandos.app.ui.openMap
import com.sandos.app.ui.shareText
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import java.io.File

private fun itemSummary(order: Order) = order.items.joinToString { "${it.quantity} × ${it.name}" }

private fun tokenOf(token: String) = com.sandos.app.domain.features.displayToken(token)

@Composable
private fun statusTint(status: String) = when (status) {
    "CANCELLED" -> colors.nonVeg
    in ACTIVE_STATUSES -> colors.accent
    else -> colors.veg
}

private fun statusIcon(status: String): ImageVector = when (status) {
    "CANCELLED" -> Icons.Rounded.Cancel
    "COMPLETED" -> Icons.Rounded.CheckCircle
    "OUT_FOR_DELIVERY" -> Icons.Rounded.TwoWheeler
    "READY" -> Icons.Rounded.Storefront
    else -> Icons.Rounded.Schedule
}

@Composable
fun OrdersScreen(app: AppModel) {
    val state by app.orders.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    val context = LocalContext.current
    var exportingZip by remember { mutableStateOf(false) }
    val c = colors
    LaunchedEffect(signedIn) {
        app.orders.load()
        if (menu.catalog == null) app.menu.refresh()
    }
    Page(t("orders.title"), null) {
        when {
            !signedIn -> SignInPrompt(app)
            state.orders.isEmpty() -> EmptyState(t("orders.empty"), t("common.retry"), Icons.AutoMirrored.Rounded.ReceiptLong) { app.orders.load() }
            else -> {
                GstMonthlyBundleCard(state.orders, exportingZip) { ym, matching ->
                    exportingZip = true
                    val target = File(File(context.cacheDir, "invoices"), gstZipFilename(ym))
                    app.orders.exportMonthlyGstBundle(
                        orders = matching,
                        targetZip = target,
                        onReady = { file, _ -> openZipBundle(context, file) },
                        onFinished = { exportingZip = false },
                    )
                }
                state.orders.forEach { order ->
                val tint = statusTint(order.status)
                SandosCard(onClick = { app.go(Routes.tracker(order.id)) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(statusIcon(order.status), tint = tint, background = tint.copy(alpha = 0.12f))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                // "#P-0001" pre-order tokens stay on one line: the badge gives way first.
                                Text(tokenOf(order.tokenNumber), style = numeric(15, FontWeight.ExtraBold), maxLines = 1, softWrap = false,
                                    modifier = Modifier.testTag("order-token-${order.id}"))
                                com.sandos.app.domain.features.orderTypeBadgeKey(order)?.let { key ->
                                    Box(Modifier.weight(1f, fill = false)) {
                                        MicroBadge(t(key), c.accent, c.accentTint, modifier = Modifier.testTag("order-type-${order.id}"))
                                    }
                                }
                            }
                            Text(dateTimeLabel(order.createdAtIst), style = MaterialTheme.typography.bodySmall, color = c.inkMuted, maxLines = 1)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(rupees(order.grandTotal), style = numeric(15, FontWeight.ExtraBold), maxLines = 1, softWrap = false)
                            MicroBadge(t(com.sandos.app.domain.features.statusKey(order)), tint, tint.copy(alpha = 0.12f))
                        }
                    }
                    Text(itemSummary(order), style = MaterialTheme.typography.bodySmall, color = c.inkMuted, maxLines = 2)
                    HairlineDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (order.status in ACTIVE_STATUSES) {
                            PulseDot(c.accent, 6.dp)
                            Text(t("tracker.title"), style = MaterialTheme.typography.labelLarge, color = c.accent)
                        }
                        Spacer(Modifier.weight(1f))
                        TextAction(t("orders.reorder"), { app.reorderToCart(order) }, icon = Icons.Rounded.Replay)
                    }
                }
            }
            }
        }
    }
}

private fun openInvoice(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(null, uri)
    context.launchSafely(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

private fun openZipBundle(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(null, uri)
    context.launchSafely(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

/** Vertical stepper with connector lines; the current step breathes. */
@Composable
fun Timeline(status: String, fulfillment: String, placedAt: String? = null) {
    val reached = timelineIndex(status, fulfillment)
    val c = colors
    SandosCard {
        SectionTitle(t("tracker.timeline"))
        if (status == "CANCELLED") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Cancel, tint = c.nonVeg, background = c.nonVegTint)
                Spacer(Modifier.width(12.dp))
                Text(t("tracker.status.CANCELLED"), color = c.nonVeg, style = MaterialTheme.typography.titleMedium)
            }
        } else {
            val steps = timelineSteps(fulfillment)
            Column {
                steps.forEachIndexed { index, step ->
                    val done = index < reached
                    val current = index == reached
                    Row(Modifier.heightIn(min = 44.dp)) {
                        Column(Modifier.width(28.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                                when {
                                    done -> Box(Modifier.size(20.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(14.dp))
                                    }
                                    current -> PulseDot(c.accent, 10.dp)
                                    else -> Box(Modifier.size(14.dp).border(2.dp, c.hairline, CircleShape))
                                }
                            }
                            if (index < steps.lastIndex) {
                                Box(Modifier.width(2.dp).height(22.dp).background(if (done) c.accent else c.hairline))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f).padding(top = 1.dp)) {
                            Text(
                                t("tracker.status.$step"),
                                style = if (current) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium,
                                color = when {
                                    current -> c.accent
                                    done -> c.ink
                                    else -> c.inkMuted
                                },
                            )
                        }
                        if (index == 0 && placedAt != null) {
                            Text(dateTimeLabel(placedAt), style = MaterialTheme.typography.labelMedium, color = c.inkMuted)
                        }
                    }
                }
            }
        }
    }
}

/** Track with a gradient fill and a breathing head. */
@Composable
private fun LiveProgress(percent: Int) {
    val c = colors
    val progress by animateFloatAsState((percent / 100f).coerceIn(0.03f, 1f), tween(900), label = "progress")
    BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(6.dp).clip(PillShape).background(c.card))
        Box(Modifier.width(maxWidth * progress).height(6.dp).clip(PillShape).background(c.accentGradient))
        Box(Modifier.offset(x = (maxWidth * progress) - 9.dp)) { PulseDot(c.accent, 8.dp) }
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, modifier: Modifier, tint: Color? = null, onClick: () -> Unit) {
    val c = colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.softShadow(2.dp, shape).clip(shape).background(c.card).border(1.dp, c.hairline, shape).clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconBadge(icon, tint = tint ?: c.accent, background = (tint ?: c.accent).copy(alpha = 0.12f))
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
fun TrackerScreen(app: AppModel, orderId: Int) {
    val state by app.orders.state.collectAsState()
    val cart by app.cart.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    val account by app.account.state.collectAsState()
    val features by app.deps.featurePrefs.state.collectAsState()
    val context = LocalContext.current
    val now = rememberNow()
    val c = colors
    var message by remember { mutableStateOf("") }
    var showSupport by remember { mutableStateOf(false) }
    var showRating by remember { mutableStateOf(false) }
    var showScratch by remember { mutableStateOf(false) }
    val signedIn by app.deps.signedIn.collectAsState()

    DisposableEffect(orderId, signedIn) {
        if (signedIn) app.orders.track(orderId)
        onDispose { app.orders.stopTracking() }
    }
    LifecycleResumeEffect(orderId, signedIn) {
        if (signedIn) app.orders.refreshOnce(orderId)
        onPauseOrDispose {}
    }

    Page(t("tracker.title"), app.back) {
        if (!signedIn) {
            SignInPrompt(app)
            return@Page
        }
        val order = state.current?.takeIf { it.id == orderId }
        if (order == null) {
            EmptyState(t("tracker.polling"), t("common.retry"), Icons.Rounded.Schedule) { app.orders.track(orderId) }
            return@Page
        }
        val active = order.status in ACTIVE_STATUSES
        val delivery = order.fulfillmentType == "DELIVERY"
        val pickup = order.fulfillmentType == "SELF_PICKUP" || order.fulfillmentType == "TAKEAWAY"
        val tint = statusTint(order.status)

        state.apologyFor(orderId)?.let { DelayApologyBanner(it) }
        if (needsUpiPayment(order)) {
            UpiIntentPayCard(app, order)
        }
        if (isScratchEligible(order, features.scratchedOrderIds)) {
            ScratchCardPromoBanner { showScratch = true }
        }
        val heroShape = RoundedCornerShape(20.dp)
        Column(
            Modifier.fillMaxWidth().softShadow(4.dp, heroShape).clip(heroShape).background(c.card).background(c.warmGradient)
                .border(1.dp, c.accent.copy(alpha = 0.18f), heroShape).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tokenOf(order.tokenNumber), style = numeric(14, FontWeight.ExtraBold), color = c.inkMuted, maxLines = 1, softWrap = false,
                    modifier = Modifier.weight(1f).testTag("tracker-token"))
                com.sandos.app.domain.features.orderTypeBadgeKey(order)?.let { key ->
                    MicroBadge(t(key), c.accent, c.accentTint, modifier = Modifier.padding(end = 6.dp).testTag("tracker-order-type"))
                }
                Row(
                    Modifier.clip(PillShape).background(c.card).padding(start = 4.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PulseDot(if (state.live) c.veg else c.amber, 6.dp)
                    Text(t(if (state.live) "tracker.live" else "tracker.polling"), style = MaterialTheme.typography.labelSmall, color = if (state.live) c.veg else c.amber)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t(com.sandos.app.domain.features.statusKey(order)), style = MaterialTheme.typography.displaySmall, color = tint,
                        modifier = Modifier.testTag("tracker-status"))
                    order.stageLabel?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.inkMuted) }
                }
                IconBadge(statusIcon(order.status), tint = tint, background = c.card, size = 56.dp, iconSize = 30.dp)
            }
            val upcoming = com.sandos.app.domain.features.isUpcoming(order)
            if (active && !upcoming) {
                order.etaMins?.let { Text(t("tracker.eta", "n" to it), style = numeric(18, FontWeight.Bold), color = c.ink) }
                LiveProgress(order.progressPercent)
            }
            com.sandos.app.domain.features.scheduledSlotLabel(order)?.let { slot ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(16.dp))
                    Text(t("tracker.scheduled", "time" to slot), style = MaterialTheme.typography.labelMedium, color = c.inkMuted,
                        modifier = Modifier.testTag("tracker-slot"))
                }
            }
            if (upcoming) {
                val prep = com.sandos.app.domain.features.prepStartLabel(order)
                Text(if (prep != null) t("tracker.upcomingHint", "time" to prep) else t("tracker.upcomingNoTime"),
                    style = MaterialTheme.typography.bodySmall, color = c.inkMuted, modifier = Modifier.testTag("tracker-upcoming"))
            }
        }

        com.sandos.app.domain.features.paymentSummary(order)?.let { (key, method) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Payments, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(16.dp))
                Text(t(key, "method" to t(method)), style = MaterialTheme.typography.labelMedium, color = c.inkMuted)
            }
        }

        SplitBillButton(app, paymentMethod = order.paymentMethod) { app.deps.api.orderSplit(order.id) }

        val pin = order.deliveryPin
        if (active && delivery && pin != null) {
            SandosCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(t("tracker.pin"), style = MaterialTheme.typography.titleMedium)
                }
                Row(
                    Modifier.fillMaxWidth().semantics { contentDescription = pin.toList().joinToString(" ") },
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    pin.forEach { digit ->
                        Box(
                            Modifier.size(width = 56.dp, height = 64.dp).clip(RoundedCornerShape(14.dp)).background(c.accentTint)
                                .border(1.dp, c.accent.copy(alpha = 0.3f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Text("$digit", style = numeric(30, FontWeight.ExtraBold, 34), color = c.accent) }
                    }
                }
                Text(t("tracker.pinHint"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }

        if (active && delivery) {
            com.sandos.app.ui.features.TrackerMapCard(app.deps.api, order, menu.catalog?.store, account.addresses, simulateRider = features.simulatedRiderPreview)
        }

        if (active && delivery && order.deliveryPartnerName != null) {
            SandosCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.TwoWheeler, size = 48.dp, iconSize = 26.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("tracker.rider"), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                        Text(order.deliveryPartnerName, style = MaterialTheme.typography.titleMedium)
                        order.riderLocation?.let { location ->
                            parseTime(location.updatedAtIst)?.let { Text(t("tracker.riderAt", "time" to clockLabel(it)), style = MaterialTheme.typography.bodySmall, color = c.inkMuted) }
                        }
                    }
                    order.riderLocation?.let { location ->
                        RoundAction(Icons.Rounded.Map, t("tracker.map"), c.accent) { context.openMap(location.lat, location.lng) }
                        Spacer(Modifier.width(8.dp))
                    }
                    order.deliveryPartnerPhone?.let { phone -> RoundAction(Icons.Rounded.Call, t("tracker.call"), c.veg) { context.dial(phone) } }
                }
            }
        }

        if (active && pickup) {
            val sent = t("tracker.sent")
            if (features.curbsideVehicleTag.isNotBlank()) {
                MicroBadge(t("curbside.badge", "vehicle" to features.curbsideVehicleTag), c.veg, c.vegTint, Icons.Rounded.DirectionsCar)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(t("tracker.fiveAway"), { app.orders.arrival(order.id, "FIVE_MINS_AWAY", sent) }, Modifier.weight(1f), order.pickupArrivalSignal == null, Icons.AutoMirrored.Rounded.DirectionsWalk)
                SecondaryButton(t("tracker.outside"), { app.orders.arrival(order.id, "ARRIVED", sent) }, Modifier.weight(1f), order.pickupArrivalSignal != "ARRIVED", Icons.Rounded.Storefront)
            }
            SecondaryButton(
                t("curbside.arrivedBtn"),
                { app.orders.arrival(order.id, "ARRIVED", sent) },
                Modifier.fillMaxWidth(),
                order.pickupArrivalSignal != "ARRIVED",
                Icons.Rounded.DirectionsCar,
            )
        }

        if (order.fulfillmentType == "DINE_IN" && order.status != "CANCELLED") {
            DineInRunningTabCard(app, order, cart.lines.isNotEmpty())
        }

        if (active) {
            app.enterPiP?.let { fn -> PipFloatButton(fn) }
            ContinueOnDeviceCard("tracker", order.id, null)
            WhatsAppLiveTrackCard(app, order)
            KitchenHygieneProofCard(app, menu.catalog?.store, menu.config?.legal?.fssaiLicense)
        }

        Timeline(order.status, order.fulfillmentType, order.createdAtIst)
        FreshnessLedgerCard(order, state.transitions[order.id].orEmpty())
        if (order.sealVerified) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.vegTint).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Verified, contentDescription = null, tint = c.veg)
                Text(t("tracker.sealed"), color = c.veg, style = MaterialTheme.typography.labelLarge)
            }
        }

        val addonLeft = parseTime(order.addonWindowEndsAtIst)?.let { it.epochSecond - now.epochSecond } ?: 0
        if (order.canAddItems && addonLeft > 0) {
            SandosCard(color = c.accentTint, border = c.accent.copy(alpha = 0.25f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.AddShoppingCart, background = c.card)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("tracker.addItems", "time" to "").trim(), style = MaterialTheme.typography.titleSmall)
                        Text(t("tracker.addItemsHint"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                    Text(countdown(addonLeft), style = numeric(15, FontWeight.ExtraBold), color = c.accent)
                }
                if (cart.lines.isEmpty()) {
                    SecondaryButton(t("menu.add"), { app.go(Routes.HOME) }, Modifier.fillMaxWidth())
                } else {
                    PrimaryButton(t("tracker.addItemsCta"), { app.cart.addToOrder(order.id) { app.orders.track(order.id) } })
                }
            }
        }

        SandosCard {
            SectionTitle(t("tracker.items"))
            val menuPrices = app.items().associate { it.id to effectivePrice(it) }
            val language = LocalLanguage.current
            order.items.forEach { line ->
                if (line.isFreebie) {
                    val name = if (language == "ta" && !line.nameTa.isNullOrBlank()) line.nameTa else line.name
                    FreebieLineRow(name, line.quantity, line.menuItemId?.let { menuPrices[it] })
                } else {
                    KeyValue("${line.quantity} × ${line.name}", rupees(line.totalPrice), muted = true)
                }
            }
            HairlineDivider()
            KeyValue(t("checkout.grandTotal"), rupees(order.amountPayable ?: order.grandTotal), strong = true)
        }

        val shareUrl = order.shareTrackUrl
        val showShare = active && shareUrl != null
        val showInvoice = order.status != "CANCELLED"
        val showHelp = order.status == "COMPLETED"
        if (showShare || showInvoice || showHelp) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showInvoice) {
                    ActionTile(Icons.AutoMirrored.Rounded.ReceiptLong, t("tracker.invoice"), Modifier.weight(1f)) {
                        val target = File(File(context.cacheDir, "invoices"), "sandos-invoice-${order.id}.pdf")
                        app.orders.invoice(order.id, target) { openInvoice(context, it) }
                    }
                }
                if (showShare) {
                    ActionTile(Icons.Rounded.Share, t("tracker.shareShort"), Modifier.weight(1f), c.veg) {
                        val base = app.prefs.value.serverUrl ?: com.sandos.app.BuildConfig.DEFAULT_API_URL
                        context.shareText(ServerUrl.media(base, shareUrl).orEmpty())
                    }
                }
                if (showHelp) {
                    ActionTile(Icons.AutoMirrored.Rounded.HelpOutline, t("tracker.helpShort"), Modifier.weight(1f), c.amber) { showSupport = true }
                }
            }
        }

        if (active) {
            SandosCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.AutoMirrored.Rounded.Chat, size = 34.dp, iconSize = 18.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(t("tracker.chat"), style = MaterialTheme.typography.titleMedium)
                }
                state.messages.forEach { msg ->
                    val mine = msg.senderRole == "CUSTOMER"
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                        Column(
                            Modifier.widthIn(max = 260.dp)
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = if (mine) 14.dp else 4.dp, bottomEnd = if (mine) 4.dp else 14.dp))
                                .background(if (mine) c.accentTint else c.cardSunken).padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            if (!mine) Text(msg.senderLabel, style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                            Text(msg.body, style = MaterialTheme.typography.bodyMedium, color = if (mine) c.accent else c.ink)
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.presets.forEach { preset -> Chip(preset, false, { app.orders.send(order.id, preset) }, height = 32.dp) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(message, { message = it.take(240) }, t("tracker.message"), Modifier.weight(1f))
                    val enabled = message.isNotBlank()
                    val sendLabel = t("tracker.send")
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(if (enabled) c.accentGradient else androidx.compose.ui.graphics.SolidColor(c.cardSunken))
                            .clickable(enabled = enabled) { app.orders.send(order.id, message); message = "" }
                            .semantics { contentDescription = sendLabel },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = if (enabled) c.onAccent else c.inkMuted, modifier = Modifier.size(20.dp)) }
                }
            }
            if (order.status == "NEW") {
                var confirmCancel by remember(order.id) { mutableStateOf(false) }
                SecondaryButton(t("tracker.cancel"), { confirmCancel = true }, Modifier.fillMaxWidth().testTag("tracker-cancel"), icon = Icons.Rounded.Cancel)
                if (confirmCancel) {
                    AlertDialog(
                        onDismissRequest = { confirmCancel = false },
                        icon = { Icon(Icons.Rounded.Cancel, contentDescription = null, tint = c.nonVeg) },
                        title = { Text(t("tracker.cancelConfirmTitle")) },
                        text = { Text(t("tracker.cancelConfirmBody"), style = MaterialTheme.typography.bodyMedium) },
                        confirmButton = {
                            TextButton(onClick = { confirmCancel = false; app.orders.cancel(order.id) }, Modifier.testTag("tracker-cancel-confirm")) {
                                Text(t("tracker.cancel"), color = c.nonVeg, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text(t("tracker.cancelKeep")) } },
                    )
                }
            }
        }

        if (order.status == "COMPLETED") {
            SandosCard(color = c.amberTint, border = c.amber.copy(alpha = 0.25f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconBadge(Icons.Rounded.LocalDining, tint = c.amber, background = c.card, size = 34.dp, iconSize = 18.dp)
                    Column(Modifier.weight(1f)) {
                        Text(t("care.title"), style = MaterialTheme.typography.titleSmall)
                        Text(t(careTipKeyForOrder(order)), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                }
            }
            if (delivery && (order.hasReview || features.tippedOrders[order.id] != null)) RiderTipCard(app, order)
            if (!order.hasReview) PrimaryButton(t("tracker.rate"), { showRating = true }, icon = Icons.Rounded.Star)
            order.review?.merchantReply?.let {
                SandosCard(color = c.vegTint) {
                    Text(t("tracker.reply"), style = MaterialTheme.typography.labelLarge, color = c.veg)
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    val order = state.current?.takeIf { it.id == orderId } ?: return
    if (showSupport) SupportSheet(app, order) { showSupport = false }
    if (showRating) RatingSheet(app, order) { showRating = false }
    if (showScratch) CanvasScratchCardSheet(app, order) { showScratch = false }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(tint.copy(alpha = 0.12f)).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun SupportSheet(app: AppModel, order: Order, onDismiss: () -> Unit) {
    val whole = "Whole order"
    var item by remember { mutableStateOf(whole) }
    var issue by remember { mutableStateOf("MISSING") }
    var note by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<MicroIssueResponse?>(null) }
    val v45 by app.v45.state.collectAsState()
    val key = "micro:${order.id}"
    val busy = key in v45.busy
    val completed = order.status == "COMPLETED"
    val sent = t("tracker.helpSent")
    val c = colors
    DisposableEffect(Unit) { onDispose { app.v45.clearError(key) } }
    Sheet(onDismiss, footer = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (completed && result == null) {
                PrimaryButton(t(if (busy) "split.saving" else "micro.submit"), {
                    app.v45.clearError(key)
                    app.v45.reportMicroIssue(order.id, issue, item, note.trim()) { resp, res -> if (res.ok) result = resp }
                }, Modifier.fillMaxWidth(), enabled = !busy, icon = Icons.Rounded.Verified)
            }
            if (result == null) {
                val regular: @Composable () -> Unit = {
                    val onClick = {
                        app.orders.support(order.id, SupportBody(item, issue, note.trim().ifEmpty { null }), sent)
                        onDismiss()
                    }
                    if (completed) SecondaryButton(t("common.submit"), onClick, Modifier.fillMaxWidth(), enabled = !busy)
                    else PrimaryButton(t("common.submit"), onClick, Modifier.fillMaxWidth())
                }
                regular()
            } else SecondaryButton(t("common.close"), onDismiss, Modifier.fillMaxWidth())
        }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.AutoMirrored.Rounded.HelpOutline, tint = c.amber, background = c.amberTint)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(t(if (completed) "micro.title" else "tracker.help"), style = MaterialTheme.typography.titleLarge)
                if (completed) Text(t("micro.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        val done = result
        if (done != null) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (done.credited) c.vegTint else c.amberTint).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    if (done.credited) t("micro.credited", "amount" to rupees(done.amount)) else t("micro.review"),
                    style = MaterialTheme.typography.titleSmall, color = if (done.credited) c.veg else c.amber,
                )
                if (!done.credited && done.message.isNotBlank()) Text(done.message, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                Text(t("micro.ticket", "id" to done.ticketId), style = numeric(12), color = c.inkMuted)
            }
            return@Sheet
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(t("tracker.whole"), item == whole, { item = whole })
            order.items.map { it.name }.distinct().forEach { name -> Chip(name, item == name, { item = name }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("MISSING", "SPILLED", "WRONG_ITEM", "COLD", "OTHER").forEach { Chip(t("issue.$it"), issue == it, { issue = it }) }
        }
        Field(note, { note = it.take(300) }, t("tracker.describe"), singleLine = false)
        v45.errors[key]?.let { InlineError(it) }
    }
}

@Composable
private fun InlineError(message: String, onRetry: (() -> Unit)? = null) {
    val c = colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.amberTint).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(message, style = MaterialTheme.typography.bodySmall, color = c.amber, modifier = Modifier.weight(1f))
        if (onRetry != null) TextAction(t("v45.retry"), onRetry)
    }
}

/** Wallet-paid rider tip; "Tipped" appears only from a confirmed server answer. */
@Composable
private fun RiderTipCard(app: AppModel, order: Order) {
    val v45 by app.v45.state.collectAsState()
    val features by app.deps.featurePrefs.state.collectAsState()
    val account by app.account.state.collectAsState()
    val c = colors
    val confirmed = v45.tips[order.id]
    val prior = features.tippedOrders[order.id]
    if (confirmed != null || prior != null) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.vegTint).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.VolunteerActivism, contentDescription = null, tint = c.veg)
            val text = if (confirmed != null && confirmed.riderName.isNotBlank()) t("tip.done", "amount" to rupees(confirmed.amount), "name" to confirmed.riderName)
            else t("tip.confirmed", "amount" to rupees(confirmed?.amount ?: prior ?: 0.0))
            Text(text, color = c.veg, style = MaterialTheme.typography.labelLarge)
        }
        return
    }
    var preset by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf("") }
    val amount = custom.toIntOrNull() ?: preset
    val balance = v45.walletBalance ?: account.me?.walletBalance
    val key = "tip:${order.id}"
    val busy = key in v45.busy
    val short = balance != null && amount > 0 && balance < amount
    SandosCard {
        SectionTitle(t("tip.title"))
        Text(
            if (balance != null) t("tip.walletLine", "amount" to rupees(balance)) else t("tip.promise"),
            style = MaterialTheme.typography.bodySmall, color = c.veg,
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RIDER_TIP_PRESETS.forEach { amt ->
                Chip(rupees(amt.toDouble()), preset == amt && custom.isEmpty(), {
                    preset = if (preset == amt) 0 else amt
                    custom = ""
                    app.v45.clearError(key)
                }, icon = Icons.Rounded.VolunteerActivism, iconTint = c.veg)
            }
        }
        Field(custom, { custom = it.filter(Char::isDigit).take(3); if (custom.isNotEmpty()) preset = 0; app.v45.clearError(key) }, t("tip.custom"), keyboard = KeyboardType.Number)
        if (short && balance != null) Text(t("tip.insufficient", "amount" to rupees(balance)), style = MaterialTheme.typography.bodySmall, color = c.amber)
        else if (amount != 0 && amount !in 10..500) Text(t("tip.range"), style = MaterialTheme.typography.bodySmall, color = c.amber)
        v45.errors[key]?.let { InlineError(it) }
        PrimaryButton(
            if (busy) t("tip.sending") else t("tip.send", "amount" to rupees(amount.toDouble())),
            { app.v45.tipRider(order.id, amount, balance) },
            Modifier.fillMaxWidth(), enabled = amount in 10..500 && !short && !busy, icon = Icons.Rounded.VolunteerActivism,
        )
    }
}

@Composable
private fun Stars(value: Int, onChange: (Int) -> Unit) {
    val c = colors
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (1..5).forEach { n ->
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable { onChange(n) }.semantics { contentDescription = "$n" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (n <= value) Icons.Rounded.Star else Icons.Rounded.StarBorder, contentDescription = null, tint = if (n <= value) c.star else c.inkMuted, modifier = Modifier.size(36.dp))
            }
        }
    }
}

@Composable
private fun RatingSheet(app: AppModel, order: Order, onDismiss: () -> Unit) {
    var food by remember { mutableIntStateOf(0) }
    var delivery by remember { mutableIntStateOf(0) }
    var comment by remember { mutableStateOf("") }
    val thanks = t("tracker.thanks")
    Sheet(onDismiss, footer = {
        PrimaryButton(t("common.submit"), {
            app.orders.review(order.id, ReviewBody(food, delivery.takeIf { it > 0 }, comment = comment.trim().ifEmpty { null }), thanks)
            onDismiss()
        }, enabled = food > 0)
    }) {
        Text(t("tracker.rate"), style = MaterialTheme.typography.titleLarge)
        SectionTitle(t("tracker.food"))
        Stars(food) { food = it }
        if (order.fulfillmentType == "DELIVERY") {
            SectionTitle(t("tracker.delivery"))
            Stars(delivery) { delivery = it }
            RiderTipCard(app, order)
        }
        Field(comment, { comment = it.take(500) }, t("tracker.comment"), singleLine = false)
    }
}

/** A shared tracking link: status and items only, no sign-in needed. */
@Composable
fun PublicTrackScreen(app: AppModel, token: String) {
    val state by app.orders.state.collectAsState()
    val c = colors
    LaunchedEffect(token) { app.orders.publicTrack(token) }
    Page(t("tracker.title"), app.back) {
        val view = state.track
        if (view == null) {
            EmptyState(t("tracker.polling"), t("common.retry"), Icons.Rounded.Schedule) { app.orders.publicTrack(token) }
            return@Page
        }
        val heroShape = RoundedCornerShape(20.dp)
        Column(
            Modifier.fillMaxWidth().clip(heroShape).background(c.card).background(c.warmGradient).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("${tokenOf(view.tokenNumber)} · ${view.store?.name.orEmpty()}", style = MaterialTheme.typography.labelLarge, color = c.inkMuted)
            Text(t("tracker.status.${view.status}"), style = MaterialTheme.typography.displaySmall, color = statusTint(view.status))
            view.etaMins?.let { Text(t("tracker.eta", "n" to it), style = numeric(18)) }
        }
        Timeline(view.status, view.fulfillmentType)
        SandosCard {
            SectionTitle(t("tracker.items"))
            view.items.forEach { Text("${it.quantity} × ${it.name}", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
