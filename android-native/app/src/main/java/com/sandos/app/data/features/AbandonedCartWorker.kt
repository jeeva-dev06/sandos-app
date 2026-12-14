package com.sandos.app.data.features

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sandos.app.MainActivity
import com.sandos.app.R
import com.sandos.app.domain.features.shouldFireAbandonedCartNudge
import com.sandos.app.domain.features.shouldScheduleAbandonedCartNudge
import com.sandos.app.domain.rupees
import com.sandos.app.i18n.tr
import java.util.concurrent.TimeUnit

private const val WORK_NAME = "sandos_abandoned_cart_nudge"
private const val PREF_FILE = "sandos_abandoned_cart_meta"
private const val KEY_SUBTOTAL = "cart_subtotal"
private const val KEY_LANGUAGE = "language"
private const val KEY_LAST_NUDGE_MS = "last_nudge_ms"
private const val CHANNEL_ID = "sandos_cart_nudge_channel"
private const val NOTIF_ID = 7901

object AbandonedCartScheduler {
    fun sync(context: Context, subtotal: Double, language: String, lastNudgeEpochMs: Long) {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        prefs.edit()
            .putFloat(KEY_SUBTOTAL, subtotal.toFloat())
            .putString(KEY_LANGUAGE, language)
            .apply {
                val existing = prefs.getLong(KEY_LAST_NUDGE_MS, 0L)
                if (lastNudgeEpochMs > existing) putLong(KEY_LAST_NUDGE_MS, lastNudgeEpochMs)
            }
            .apply()

        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (shouldScheduleAbandonedCartNudge(subtotal)) {
            val req = OneTimeWorkRequestBuilder<AbandonedCartWorker>()
                .setInitialDelay(20, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, req)
        } else {
            wm.cancelUniqueWork(WORK_NAME)
        }
    }

    fun cancel(context: Context) {
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit()
            .putFloat(KEY_SUBTOTAL, 0f)
            .apply()
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME) }
    }
}

class AbandonedCartWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val subtotal = prefs.getFloat(KEY_SUBTOTAL, 0f).toDouble()
        val lastMs = prefs.getLong(KEY_LAST_NUDGE_MS, 0L)
        val nowMs = System.currentTimeMillis()
        if (!shouldFireAbandonedCartNudge(subtotal, nowMs, lastMs)) {
            return Result.success()
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) {
            return Result.success()
        }

        val lang = prefs.getString(KEY_LANGUAGE, "en") ?: "en"
        ensureChannel(lang)
        val open = Intent(Intent.ACTION_VIEW, Uri.parse("sandos://action/checkout"), applicationContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(
            applicationContext,
            NOTIF_ID,
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = tr(lang, "nudge.title")
        val body = tr(lang, "nudge.body", "amount" to rupees(subtotal))
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sandos)
            .setColor(0xFFE8590C.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(NOTIF_ID, notif)
            prefs.edit().putLong(KEY_LAST_NUDGE_MS, nowMs).apply()
        }
        return Result.success()
    }

    private fun ensureChannel(lang: String) {
        if (Build.VERSION.SDK_INT < 26) return
        val mgr = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(CHANNEL_ID, tr(lang, "nudge.channel"), NotificationManager.IMPORTANCE_DEFAULT)
        mgr.createNotificationChannel(ch)
    }
}
