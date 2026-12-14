package com.sandos.app.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sandos.app.MainActivity
import com.sandos.app.R
import com.sandos.app.data.Order
import com.sandos.app.domain.features.shortCriticalChipText
import com.sandos.app.i18n.tr

/** What the lock-screen notification shows for one order at one moment. */
data class LiveContent(
    val title: String,
    val text: String,
    val bigText: String,
    val step: Int,
    val max: Int,
    val pin: String?,
    val isTerminal: Boolean,
    val chipText: String = "",
)

/** Pure mapping from an order to its live notification content; no Android types. */
object LiveOrderModel {
    const val MAX_STEP = 4
    private val PIN_SHAPE = Regex("^\\d{4,6}$")

    /** The PIN, but only while a delivery order is out for delivery and the value is 4-6 digits. */
    fun visiblePin(order: Order): String? {
        if (order.status != "OUT_FOR_DELIVERY" || order.fulfillmentType != "DELIVERY") return null
        return order.deliveryPin?.trim()?.takeIf { PIN_SHAPE.matches(it) }
    }

    /** Null for a status the notification does not know; a terminal result means dismiss. */
    fun liveContent(order: Order, language: String): LiveContent? {
        val delivery = order.fulfillmentType == "DELIVERY"
        val (step, stageKey) = when (order.status) {
            "NEW" -> 1 to if (com.sandos.app.domain.features.isUpcoming(order)) "live.stage.scheduled" else "live.stage.confirmed"
            "PREPARING" -> 2 to "live.stage.grilling"
            "READY" -> 3 to if (delivery) "live.stage.packing" else "live.stage.ready"
            "OUT_FOR_DELIVERY" -> 4 to "live.stage.out"
            "COMPLETED", "CANCELLED" -> return LiveContent("", "", "", 0, MAX_STEP, null, isTerminal = true)
            else -> return null
        }
        val stage = tr(language, stageKey)
        val title = tr(language, "live.title", "token" to "#" + order.tokenNumber.removePrefix("#"), "stage" to stage)
        val eta = order.etaMins?.takeIf { it > 0 && com.sandos.app.domain.features.showsLiveEta(order) }?.let {
            tr(language, if (delivery) "live.eta" else "live.etaPickup", "n" to it)
        }
        val pin = visiblePin(order)
        val pinLine = pin?.let { tr(language, "live.pin", "pin" to it) }
        val text = listOfNotNull(eta, pinLine).joinToString(" · ").ifEmpty { stage }
        val bigText = listOfNotNull(eta, pinLine, pin?.let { tr(language, "live.pinHint") })
            .joinToString("\n").ifEmpty { stage }
        val chip = shortCriticalChipText(order, language)
        return LiveContent(title, text, bigText, step, MAX_STEP, pin, isTerminal = false, chipText = chip)
    }

    /** Only the first post and the arrival at Out for Delivery alert; everything else is silent. */
    fun shouldAlert(previous: LiveContent?, next: LiveContent): Boolean = when {
        next.isTerminal -> false
        previous == null -> true
        else -> next.step == MAX_STEP && previous.step != MAX_STEP
    }
}

/** Posts and updates the ongoing, lock-screen-visible & Android 16+ promoted Live Update notification. */
class LiveOrderNotifier(context: Context) {
    private val app = context.applicationContext
    private val last = HashMap<Int, LiveContent>()

    companion object {
        const val CHANNEL_ID = "sandos_live_order_channel"
        const val ALERT_CHANNEL_ID = "sandos_live_order_alerts"
        const val PERMISSION = Manifest.permission.POST_NOTIFICATIONS
        private const val ID_BASE = 7000
        private const val ACCENT = 0xFFE8590C.toInt()
        private const val TRACK_COLOR = 0xFF15803D.toInt()
        private const val MUTED_SEGMENT = 0xFFDAD4C8.toInt()

        fun notificationId(orderId: Int) = ID_BASE + orderId
    }

    /** True when a notification would actually be shown (permission granted on 13+, not blocked). */
    fun canPost(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(app).areNotificationsEnabled()
    }

    /** Idempotent; safe to call before every post. */
    private fun ensureChannels(language: String) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        val quiet = NotificationChannel(CHANNEL_ID, tr(language, "live.channel"), NotificationManager.IMPORTANCE_LOW).apply {
            description = tr(language, "live.channelBody")
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val alerts = NotificationChannel(ALERT_CHANNEL_ID, tr(language, "live.channel"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = tr(language, "live.channelBody")
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(quiet)
        manager.createNotificationChannel(alerts)
    }

    /** Posts or refreshes the order's notification; terminal orders clear it. Never throws. */
    fun update(order: Order, language: String) {
        val content = LiveOrderModel.liveContent(order, language) ?: return
        if (content.isTerminal) {
            cancel(order.id)
            return
        }
        val previous = last[order.id]
        if (previous == content) return
        if (!canPost()) return
        val alert = LiveOrderModel.shouldAlert(previous, content)
        try {
            ensureChannels(language)
            val notification = build(order.id, content, alert)
            NotificationManagerCompat.from(app).notify(notificationId(order.id), notification)
            last[order.id] = content
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post.
        }
    }

    fun cancel(orderId: Int) {
        last.remove(orderId)
        try {
            NotificationManagerCompat.from(app).cancel(notificationId(orderId))
        } catch (_: SecurityException) {
        }
    }

    fun cancelAll() {
        val ids = last.keys.toList()
        last.clear()
        val manager = NotificationManagerCompat.from(app)
        try {
            ids.forEach { manager.cancel(notificationId(it)) }
        } catch (_: SecurityException) {
        }
    }

    private fun build(orderId: Int, c: LiveContent, alert: Boolean): Notification {
        val open = Intent(Intent.ACTION_VIEW, Uri.parse("sandos://tracker/$orderId"), app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(app, notificationId(orderId), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val channelId = if (alert) ALERT_CHANNEL_ID else CHANNEL_ID

        // #15 Android 16+ (API 36+) Promoted Live Updates with ProgressStyle segments & critical status-bar chip
        if (Build.VERSION.SDK_INT >= 36) {
            val segments = (1..c.max).map { idx ->
                Notification.ProgressStyle.Segment(25)
                    .setColor(if (idx <= c.step) TRACK_COLOR else MUTED_SEGMENT)
            }
            val points = listOf(25, 50, 75, 100).map { pos ->
                Notification.ProgressStyle.Point(pos).setColor(if (pos <= c.step * 25) ACCENT else MUTED_SEGMENT)
            }
            val progressStyle = Notification.ProgressStyle()
                .setStyledByProgress(true)
                .setProgress((c.step * 25).coerceIn(0, 100))
                .setProgressSegments(segments)
                .setProgressPoints(points)
                .setProgressTrackerIcon(Icon.createWithResource(app, R.drawable.ic_stat_sandos))

            val promotedExtras = Bundle().apply {
                putBoolean("android.requestPromotedOngoing", true)
            }
            return Notification.Builder(app, channelId)
                .setSmallIcon(R.drawable.ic_stat_sandos)
                .setColor(ACCENT)
                .setContentTitle(c.title)
                .setContentText(c.text)
                .setShortCriticalText(c.chipText.take(12))
                .setStyle(progressStyle)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addExtras(promotedExtras)
                .setContentIntent(tap)
                .build()
        }

        val publicVersion = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sandos)
            .setColor(ACCENT)
            .setContentTitle(c.title)
            .setContentText(c.text)
            .setProgress(c.max, c.step, false)
            .build()

        return NotificationCompat.Builder(app, channelId)
            .setSmallIcon(R.drawable.ic_stat_sandos)
            .setColor(ACCENT)
            .setContentTitle(c.title)
            .setContentText(c.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(c.bigText))
            .setProgress(c.max, c.step, false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPublicVersion(publicVersion)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(tap)
            .apply { if (!alert) setSilent(true) }
            .build()
    }
}
