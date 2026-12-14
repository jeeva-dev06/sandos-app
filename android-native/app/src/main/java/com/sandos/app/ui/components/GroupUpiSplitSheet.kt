package com.sandos.app.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sandos.app.data.GroupCart
import com.sandos.app.data.GroupSplit
import com.sandos.app.data.SandosApi
import com.sandos.app.data.SplitPart
import com.sandos.app.data.statusCode
import com.sandos.app.domain.features.nudgeParticipantMessage
import com.sandos.app.domain.fromLegacy
import com.sandos.app.domain.hostStatusLabel
import com.sandos.app.domain.isHostBillPaid
import com.sandos.app.domain.payLinkFor
import com.sandos.app.domain.rupees
import com.sandos.app.domain.shareMessage
import com.sandos.app.i18n.tr
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import kotlinx.coroutines.CancellationException
import java.io.IOException

/**
 * Loads the split from the v4.3 routes (group code first, then order id). A backend without them (404/405) or
 * an unreachable one falls back to the v4.2 [legacyCart] summary; null means there is nothing to show yet.
 */
suspend fun loadSplit(api: SandosApi, code: String?, orderId: Int?, legacyCart: GroupCart?, payeeVpa: String? = null): GroupSplit? {
    try {
        if (!code.isNullOrBlank()) return api.groupSplit(code, payeeVpa)
        if (orderId != null) return api.orderSplit(orderId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val missing = e.statusCode().let { it == 404 || it == 405 }
        if (!missing && e !is IOException) throw e
    }
    return legacyCart?.takeIf { it.splitSummary.isNotEmpty() }?.let { fromLegacy(it, it.splitSummary) }
}

private fun Context.launch(intent: Intent): Boolean = try {
    startActivity(if (this is Activity) intent else intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** One card per participant, a 1-tap UPI payment for each non-host, settlement tracking (#38), and WhatsApp share. */
@Composable
fun GroupUpiSplitSheet(app: AppModel, split: GroupSplit, paymentMethod: String? = null, onDismiss: () -> Unit) {
    val c = colors
    val context = LocalContext.current
    val language = LocalLanguage.current
    val notice = app.deps.notice
    val v45 by app.v45.state.collectAsState()
    val orderId = split.orderId
    val settleKey = "settle:$orderId"
    var savingName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(orderId) { if (orderId != null) app.v45.loadSettlement(orderId) }
    val settlement = orderId?.let { v45.settlements[it] }
    val hostPaid = isHostBillPaid(split)
    val hostStatus = hostStatusLabel(split, language, paymentMethod)

    fun pay(link: String) {
        if (!context.launch(Intent(Intent.ACTION_VIEW, Uri.parse(link)))) notice.value = tr(language, "split.noUpi")
    }

    fun sendWhatsApp(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        if (!context.launch(Intent(send).setPackage("com.whatsapp"))) {
            notice.value = tr(language, "split.noWhatsapp")
            context.launch(Intent.createChooser(send, null))
        }
    }

    fun toggleSettled(name: String, paid: Boolean) {
        if (orderId == null || savingName != null) return
        savingName = name
        app.v45.markSettlement(orderId, name, !paid) { savingName = null }
    }

    Sheet(
        onDismiss,
        header = {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("split.title"), style = MaterialTheme.typography.headlineSmall, color = c.ink)
                Text(t("split.subtitle"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                Text(t("split.grand", "amount" to rupees(split.grandTotal)), style = numeric(15, FontWeight.ExtraBold), color = c.accent)
                if (settlement != null) {
                    Text(
                        t("split.collected", "collected" to rupees(settlement.collected), "pending" to rupees(settlement.pending)),
                        style = numeric(13, FontWeight.SemiBold), color = c.veg,
                    )
                }
            }
        },
        footer = { PrimaryButton(t("split.share"), onClick = { sendWhatsApp(shareMessage(split, language)) }, icon = Icons.Rounded.Share) },
    ) {
        v45.errors[settleKey]?.takeIf { orderId != null }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = c.amber)
        }
        split.shares.forEach { share ->
            val link = payLinkFor(share, split)
            val isParticipantPaid = settlement?.participants?.firstOrNull { it.participantName == share.participantName }?.paid == true
            ShareCard(
                share = share,
                hostStatus = hostStatus,
                hostPaid = hostPaid,
                participantPaid = isParticipantPaid,
                canMark = orderId != null,
                saving = savingName == share.participantName,
                payLink = link,
                payee = split.payeeName,
                onPay = ::pay,
                onTogglePaid = { toggleSettled(share.participantName, isParticipantPaid) },
                onNudge = { sendWhatsApp(nudgeParticipantMessage(share.participantName, share.total, link, language)) },
            )
        }
    }
}

@Composable
private fun ShareCard(
    share: SplitPart,
    hostStatus: String,
    hostPaid: Boolean,
    participantPaid: Boolean,
    canMark: Boolean,
    saving: Boolean,
    payLink: String?,
    payee: String,
    onPay: (String) -> Unit,
    onTogglePaid: () -> Unit,
    onNudge: () -> Unit,
) {
    val c = colors
    SandosCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(share.participantName, style = MaterialTheme.typography.titleMedium, color = c.ink)
            if (share.isHost) MicroBadge(t("split.host"), c.accent, c.accentTint)
            Text(
                share.participantPhone.orEmpty(), style = MaterialTheme.typography.labelMedium, color = c.inkMuted,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
        share.items.forEach { line ->
            Row(Modifier.fillMaxWidth()) {
                Text("${line.quantity} × ${line.name}", style = MaterialTheme.typography.bodySmall, color = c.inkMuted, modifier = Modifier.weight(1f))
                Text(rupees(line.lineTotal), style = numeric(12, FontWeight.SemiBold), color = c.inkMuted)
            }
        }
        DashedDivider()
        AmountRow(t("split.items"), rupees(share.itemsTotal))
        AmountRow(t("split.tax"), rupees(share.taxShare))
        AmountRow(t("split.fees"), rupees(share.feeShare))
        if (share.discountShare > 0) AmountRow(t("split.discount"), "−" + rupees(share.discountShare), c.veg)
        AmountRow(t("split.total"), rupees(share.total), strong = true)
        if (share.isHost) {
            Text(hostStatus, style = MaterialTheme.typography.labelMedium, color = if (hostPaid) c.veg else c.amber)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canMark) Chip(
                    text = t(if (saving) "split.saving" else if (participantPaid) "split.markPaid" else "split.markPending"),
                    selected = participantPaid,
                    onClick = onTogglePaid,
                    enabled = !saving,
                    icon = if (participantPaid) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                    iconTint = if (participantPaid) c.veg else c.amber,
                    height = 34.dp,
                )
                if (!participantPaid) {
                    TextAction(t("split.nudgeWhatsapp"), onClick = onNudge, icon = Icons.Rounded.NotificationsActive)
                }
            }
            if (payLink != null && !participantPaid) {
                PrimaryButton(
                    t("split.payUpi") + " · " + rupees(share.total), onClick = { onPay(payLink) },
                    icon = Icons.Rounded.Payments,
                )
                if (payee.isNotBlank()) Text(t("split.payee", "name" to payee), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
            }
        }
    }
}

@Composable
private fun AmountRow(label: String, value: String, tint: androidx.compose.ui.graphics.Color? = null, strong: Boolean = false) {
    val c = colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (strong) c.ink else c.inkMuted, modifier = Modifier.weight(1f),
        )
        Text(value, style = numeric(if (strong) 16 else 13, if (strong) FontWeight.ExtraBold else FontWeight.SemiBold), color = tint ?: c.ink)
    }
}
