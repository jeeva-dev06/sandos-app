package com.sandos.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sandos.app.data.Order
import com.sandos.app.data.ReviewBody
import com.sandos.app.data.SupportBody
import com.sandos.app.domain.ACTIVE_STATUSES
import com.sandos.app.domain.ServerUrl
import com.sandos.app.domain.clockLabel
import com.sandos.app.domain.countdown
import com.sandos.app.domain.dateTimeLabel
import com.sandos.app.domain.parseTime
import com.sandos.app.domain.rupees
import com.sandos.app.domain.timelineIndex
import com.sandos.app.domain.timelineSteps
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.EmptyState
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.KeyValue
import com.sandos.app.ui.components.Page
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.dial
import com.sandos.app.ui.launchSafely
import com.sandos.app.ui.openMap
import com.sandos.app.ui.shareText
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t
import java.io.File

private fun itemSummary(order: Order) = order.items.joinToString { "${it.quantity} × ${it.name}" }

@Composable
fun OrdersScreen(app: AppModel) {
    val state by app.orders.state.collectAsState()
    val menu by app.menu.state.collectAsState()
    val signedIn by app.deps.signedIn.collectAsState()
    LaunchedEffect(signedIn) {
        app.orders.load()
        if (menu.catalog == null) app.menu.refresh()
    }
    Page(t("orders.title"), null) {
        when {
            !signedIn -> SignInPrompt(app)
            state.orders.isEmpty() -> EmptyState(t("orders.empty"), t("common.retry")) { app.orders.load() }
            else -> state.orders.forEach { order ->
                SandosCard(onClick = { app.go(Routes.tracker(order.id)) }) {
                    KeyValue("#${order.tokenNumber.removePrefix("#")} · ${dateTimeLabel(order.createdAtIst)}", rupees(order.grandTotal))
                    Text(
                        t("tracker.status.${order.status}"),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (order.status == "CANCELLED") colors.nonVeg else if (order.status in ACTIVE_STATUSES) colors.accent else colors.veg,
                    )
                    Text(itemSummary(order), color = colors.inkMuted, maxLines = 2)
                    SecondaryButton(t("orders.reorder"), { app.reorderToCart(order) })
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

@Composable
fun Timeline(status: String, fulfillment: String) {
    val reached = timelineIndex(status, fulfillment)
    SandosCard {
        if (status == "CANCELLED") {
            Text(t("tracker.status.CANCELLED"), color = colors.nonVeg, style = MaterialTheme.typography.titleMedium)
        } else {
            timelineSteps(fulfillment).forEachIndexed { index, step ->
                val done = index <= reached
                Text(
                    (if (done) "●  " else "○  ") + t("tracker.status.$step"),
                    style = if (index == reached) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    color = if (index == reached) colors.accent else if (done) colors.ink else colors.inkMuted,
                )
            }
        }
    }
}

@Composable
fun TrackerScreen(app: AppModel, orderId: Int) {
    val state by app.orders.state.collectAsState()
    val cart by app.cart.state.collectAsState()
    val context = LocalContext.current
    val now = rememberNow()
    var message by remember { mutableStateOf("") }
    var showSupport by remember { mutableStateOf(false) }
    var showRating by remember { mutableStateOf(false) }
    val signedIn by app.deps.signedIn.collectAsState()

    DisposableEffect(orderId, signedIn) {
        if (signedIn) app.orders.track(orderId)
        onDispose { app.orders.stopTracking() }
    }

    Page(t("tracker.title"), app.back) {
        if (!signedIn) {
            SignInPrompt(app)
            return@Page
        }
        val order = state.current?.takeIf { it.id == orderId }
        if (order == null) {
            EmptyState(t("tracker.polling"), t("common.retry")) { app.orders.track(orderId) }
            return@Page
        }
        val active = order.status in ACTIVE_STATUSES
        val delivery = order.fulfillmentType == "DELIVERY"
        val pickup = order.fulfillmentType == "SELF_PICKUP" || order.fulfillmentType == "TAKEAWAY"

        SandosCard(color = colors.accentTint) {
            KeyValue("#${order.tokenNumber.removePrefix("#")}", t(if (state.live) "tracker.live" else "tracker.polling"), colors.veg)
            Text(t("tracker.status.${order.status}"), style = MaterialTheme.typography.headlineSmall, color = colors.accent)
            if (active) {
                order.etaMins?.let { Text(t("tracker.eta", "n" to it)) }
                LinearProgressIndicator(progress = { order.progressPercent / 100f }, modifier = Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.card)
            }
            parseTime(order.scheduledFor)?.let { Text(clockLabel(it), style = MaterialTheme.typography.bodySmall) }
        }

        val pin = order.deliveryPin
        if (active && delivery && pin != null) {
            SandosCard {
                Text(t("tracker.pin"), style = MaterialTheme.typography.labelLarge, color = colors.inkMuted)
                Text(pin.toList().joinToString("  "), style = MaterialTheme.typography.displayLarge)
                Text(t("tracker.pinHint"), style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
            }
        }

        if (active && delivery && order.deliveryPartnerName != null) {
            SandosCard {
                SectionTitle(t("tracker.rider"))
                Text(order.deliveryPartnerName)
                order.riderLocation?.let { location ->
                    parseTime(location.updatedAtIst)?.let { Text(t("tracker.riderAt", "time" to clockLabel(it)), style = MaterialTheme.typography.bodySmall) }
                    SecondaryButton(t("tracker.map"), { context.openMap(location.lat, location.lng) })
                }
                order.deliveryPartnerPhone?.let { phone -> SecondaryButton(t("tracker.call"), { context.dial(phone) }) }
            }
        }

        Timeline(order.status, order.fulfillmentType)
        if (order.sealVerified) Text("✓ " + t("tracker.sealed"), color = colors.veg)

        if (active && pickup) {
            val sent = t("tracker.sent")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(t("tracker.fiveAway"), { app.orders.arrival(order.id, "FIVE_MINS_AWAY", sent) }, Modifier.weight(1f), order.pickupArrivalSignal == null)
                SecondaryButton(t("tracker.outside"), { app.orders.arrival(order.id, "ARRIVED", sent) }, Modifier.weight(1f), order.pickupArrivalSignal != "ARRIVED")
            }
        }

        val addonLeft = parseTime(order.addonWindowEndsAtIst)?.let { it.epochSecond - now.epochSecond } ?: 0
        if (order.canAddItems && addonLeft > 0) {
            SandosCard {
                SectionTitle(t("tracker.addItems", "time" to countdown(addonLeft)))
                Text(t("tracker.addItemsHint"), style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                if (cart.lines.isEmpty()) {
                    SecondaryButton(t("menu.add"), { app.go(Routes.HOME) })
                } else {
                    PrimaryButton(t("tracker.addItemsCta"), { app.cart.addToOrder(order.id) { app.orders.track(order.id) } })
                }
            }
        }

        SandosCard {
            order.items.forEach { KeyValue("${it.quantity} × ${it.name}", rupees(it.totalPrice)) }
            KeyValue(t("checkout.grandTotal"), rupees(order.amountPayable ?: order.grandTotal), strong = true)
            val shareUrl = order.shareTrackUrl
            if (active && shareUrl != null) {
                SecondaryButton(t("tracker.share"), {
                    val base = app.prefs.value.serverUrl ?: com.sandos.app.BuildConfig.DEFAULT_API_URL
                    context.shareText(ServerUrl.media(base, shareUrl).orEmpty())
                })
            }
        }

        if (active) {
            SandosCard {
                SectionTitle(t("tracker.chat"))
                state.messages.forEach { Text("${it.senderLabel}: ${it.body}", color = if (it.senderRole == "CUSTOMER") colors.accent else colors.ink) }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.presets.forEach { preset -> Chip(preset, false, { app.orders.send(order.id, preset) }) }
                }
                Field(message, { message = it.take(240) }, t("tracker.message"))
                SecondaryButton(t("tracker.send"), { app.orders.send(order.id, message); message = "" }, enabled = message.isNotBlank())
            }
            if (order.status == "NEW") SecondaryButton(t("tracker.cancel"), { app.orders.cancel(order.id) }, Modifier.fillMaxWidth())
        }

        if (order.status == "COMPLETED") {
            if (!order.hasReview) PrimaryButton(t("tracker.rate"), { showRating = true })
            order.review?.merchantReply?.let { SandosCard { SectionTitle(t("tracker.reply")); Text(it) } }
            SecondaryButton(t("tracker.help"), { showSupport = true }, Modifier.fillMaxWidth())
        }
        if (order.status != "CANCELLED") {
            SecondaryButton(t("tracker.gstPdf"), {
                val target = File(File(context.cacheDir, "invoices"), "sandos-invoice-${order.id}.pdf")
                app.orders.invoice(order.id, target) { openInvoice(context, it) }
            }, Modifier.fillMaxWidth())
        }
    }

    val order = state.current?.takeIf { it.id == orderId } ?: return
    if (showSupport) SupportSheet(app, order) { showSupport = false }
    if (showRating) RatingSheet(app, order) { showRating = false }
}

@Composable
private fun SupportSheet(app: AppModel, order: Order, onDismiss: () -> Unit) {
    val whole = "Whole order"
    var item by remember { mutableStateOf(whole) }
    var issue by remember { mutableStateOf("MISSING") }
    var note by remember { mutableStateOf("") }
    val sent = t("tracker.helpSent")
    Sheet(onDismiss) {
        Text(t("tracker.help"), style = MaterialTheme.typography.titleLarge)
        Chip(t("tracker.whole"), item == whole, { item = whole })
        order.items.map { it.name }.distinct().forEach { name -> Chip(name, item == name, { item = name }) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("MISSING", "SPILLED", "WRONG_ITEM", "COLD", "OTHER").forEach { Chip(t("issue.$it"), issue == it, { issue = it }) }
        }
        Field(note, { note = it.take(400) }, t("tracker.describe"), singleLine = false)
        PrimaryButton(t("common.submit"), {
            app.orders.support(order.id, SupportBody(item, issue, note.trim().ifEmpty { null }), sent)
            onDismiss()
        })
    }
}

@Composable
private fun Stars(value: Int, onChange: (Int) -> Unit) {
    Row { (1..5).forEach { n -> Chip(if (n <= value) "★" else "☆", n <= value, { onChange(n) }) } }
}

@Composable
private fun RatingSheet(app: AppModel, order: Order, onDismiss: () -> Unit) {
    var food by remember { mutableIntStateOf(0) }
    var delivery by remember { mutableIntStateOf(0) }
    var comment by remember { mutableStateOf("") }
    val thanks = t("tracker.thanks")
    Sheet(onDismiss) {
        Text(t("tracker.rate"), style = MaterialTheme.typography.titleLarge)
        SectionTitle(t("tracker.food"))
        Stars(food) { food = it }
        if (order.fulfillmentType == "DELIVERY") {
            SectionTitle(t("tracker.delivery"))
            Stars(delivery) { delivery = it }
        }
        Field(comment, { comment = it.take(500) }, t("tracker.comment"), singleLine = false)
        PrimaryButton(t("common.submit"), {
            app.orders.review(order.id, ReviewBody(food, delivery.takeIf { it > 0 }, comment = comment.trim().ifEmpty { null }), thanks)
            onDismiss()
        }, enabled = food > 0)
    }
}

/** A shared tracking link: status and items only, no sign-in needed. */
@Composable
fun PublicTrackScreen(app: AppModel, token: String) {
    val state by app.orders.state.collectAsState()
    LaunchedEffect(token) { app.orders.publicTrack(token) }
    Page(t("tracker.title"), app.back) {
        val view = state.track
        if (view == null) {
            EmptyState(t("tracker.polling"), t("common.retry")) { app.orders.publicTrack(token) }
            return@Page
        }
        SandosCard(color = colors.accentTint) {
            Text("#${view.tokenNumber.removePrefix("#")} · ${view.store?.name.orEmpty()}")
            Text(t("tracker.status.${view.status}"), style = MaterialTheme.typography.headlineSmall, color = colors.accent)
            view.etaMins?.let { Text(t("tracker.eta", "n" to it)) }
        }
        Timeline(view.status, view.fulfillmentType)
        SandosCard { view.items.forEach { Text("${it.quantity} × ${it.name}") } }
    }
}
