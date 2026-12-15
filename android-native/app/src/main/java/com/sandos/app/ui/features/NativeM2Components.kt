package com.sandos.app.ui.features

import com.sandos.app.BrandConfig
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.features.SmartReorderPlan
import com.sandos.app.domain.features.buildCartLineWithDefaults
import com.sandos.app.domain.features.computeCartNutrition
import com.sandos.app.domain.features.continueOnDeepLink
import com.sandos.app.domain.money
import com.sandos.app.domain.rupees
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.components.HairlineDivider
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.PulseDot
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.shareText
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import kotlin.math.abs

// ---------------------------------------------------------------- #18 Interactive Picture-in-Picture Tracker View
@Composable
fun PipTrackerOverlay(order: Order?, onExpand: () -> Unit) {
    val c = colors
    Box(
        Modifier.fillMaxSize().background(c.canvas).clickable(onClick = onExpand).padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (order == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(BrandConfig.BRAND_NAME.uppercase(), style = MaterialTheme.typography.labelLarge, color = c.accent)
                Text(t("pip.noOrder"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PulseDot(c.accent, 6.dp)
                    Spacer(Modifier.width(4.dp))
                    Text("#${order.tokenNumber.removePrefix("#")}", style = numeric(13, FontWeight.ExtraBold), modifier = Modifier.weight(1f))
                    order.etaMins?.let {
                        Text(t("tracker.eta", "n" to it), style = numeric(13, FontWeight.Bold), color = c.accent)
                    }
                }
                Text(
                    t("tracker.status.${order.status}"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { (order.progressPercent / 100f).coerceIn(0.08f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(PillShape),
                    color = c.accent,
                    trackColor = c.cardSunken,
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
                order.deliveryPin?.takeIf { it.isNotBlank() }?.let { pin ->
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(c.accentTint).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text("PIN: $pin", style = numeric(13, FontWeight.ExtraBold), color = c.accent)
                    }
                }
            }
        }
    }
}

@Composable
fun PipFloatButton(onFloat: () -> Unit) {
    SecondaryButton(
        t("pip.float"),
        onClick = onFloat,
        modifier = Modifier.fillMaxWidth(),
        icon = Icons.Rounded.PictureInPictureAlt,
    )
}

// ---------------------------------------------------------------- #19 Zero-Permission Contacts Picker (PickContact)
data class PickedContact(val name: String, val phone: String)

@Composable
fun rememberContactPickerLauncher(onPicked: (PickedContact) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) {
            extractContact(context, uri)?.let(onPicked)
        }
    }
    return {
        launcher.launch(null)
    }
}

private fun extractContact(context: Context, contactUri: Uri): PickedContact? {
    return runCatching {
        var displayName = ""
        var contactId: String? = null
        context.contentResolver.query(
            contactUri,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                contactId = cursor.getString(0)
                displayName = cursor.getString(1).orEmpty()
            }
        }
        var phone = ""
        if (contactId != null) {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(contactId),
                null,
            )?.use { pCursor ->
                if (pCursor.moveToFirst()) {
                    val digits = pCursor.getString(0).orEmpty().filter(Char::isDigit)
                    phone = if (digits.length > 10) digits.takeLast(10) else digits
                }
            }
        }
        if (displayName.isBlank() && phone.isBlank()) null
        else PickedContact(displayName, phone)
    }.getOrNull()
}

@Composable
fun PickContactChip(onClick: () -> Unit) {
    TextAction(t("contact.pick"), onClick = onClick, icon = Icons.Rounded.Contacts)
}

// ---------------------------------------------------------------- #20 Continue-On Cross-Device Handoff
@Composable
fun ContinueOnDeviceCard(route: String?, activeOrderId: Int?, groupCode: String?) {
    val c = colors
    val context = LocalContext.current
    val handoffUrl = remember(route, activeOrderId, groupCode) {
        continueOnDeepLink(route, activeOrderId, groupCode)
    }
    SandosCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Devices, tint = c.accent, background = c.accentTint, size = 34.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("handoff.title"), style = MaterialTheme.typography.titleSmall)
                Text(t("handoff.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            TextAction(t("handoff.cta"), { context.shareText(handoffUrl) }, icon = Icons.Rounded.Share)
        }
    }
}

// ---------------------------------------------------------------- #23 Live Cart Calorie & Protein Tally (Gym Mode)
@Composable
fun CartNutritionBar(lines: List<CartLine>, catalogItems: List<MenuItem>, modifier: Modifier = Modifier) {
    val c = colors
    val tally = remember(lines, catalogItems) { computeCartNutrition(lines, catalogItems) }
    if (tally.itemCount == 0) return
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.vegTint)
            .border(1.dp, c.veg.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = c.veg, modifier = Modifier.size(18.dp))
        Text(t("gym.tallyTitle"), style = MaterialTheme.typography.labelLarge, color = c.veg, modifier = Modifier.weight(1f))
        Text(
            "${tally.totalKcal} kcal · ${tally.totalProteinG.toInt()}g protein",
            style = numeric(13, FontWeight.ExtraBold),
            color = c.ink,
        )
    }
}

// ---------------------------------------------------------------- #24 1-Tap Smart Substitution on Reorder Sheet
@Composable
fun SmartReorderSubstitutionSheet(
    app: AppModel,
    plan: SmartReorderPlan,
    onDismiss: () -> Unit,
) {
    val c = colors
    val acceptedMap = remember(plan) {
        mutableStateMapOf<String, Boolean>().apply {
            plan.substitutions.forEach { put(it.missingItemName, true) }
        }
    }
    com.sandos.app.ui.components.Sheet(
        onDismiss = onDismiss,
        footer = {
            PrimaryButton(
                t("sub.applyCta"),
                onClick = {
                    val finalLines = plan.readyLines + plan.substitutions
                        .filter { acceptedMap[it.missingItemName] != false }
                        .map { buildCartLineWithDefaults(it.replacement, it.quantity) }
                    if (finalLines.isNotEmpty()) {
                        app.cart.replaceCart(finalLines)
                        app.go(com.sandos.app.ui.Routes.CHECKOUT)
                    }
                    onDismiss()
                },
            )
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.SwapHoriz, tint = c.amber, background = c.amberTint)
            Column(Modifier.weight(1f)) {
                Text(t("sub.title"), style = MaterialTheme.typography.titleLarge)
                Text(t("sub.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        plan.substitutions.forEach { sub ->
            val accepted = acceptedMap[sub.missingItemName] != false
            val deltaSign = if (sub.priceDelta >= 0) "+" else "-"
            val deltaStr = "$deltaSign${rupees(abs(sub.priceDelta))}"
            SandosCard(
                color = if (accepted) c.accentTint.copy(alpha = 0.45f) else c.card,
                border = if (accepted) c.accent.copy(alpha = 0.4f) else c.hairline,
                onClick = { acceptedMap[sub.missingItemName] = !accepted },
                padding = 12.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VegMark(sub.replacement.isVeg, 14.dp)
                    Column(Modifier.weight(1f)) {
                        Text(t("sub.soldOut", "name" to sub.missingItemName), style = MaterialTheme.typography.labelSmall, color = c.nonVeg)
                        Text(t("sub.swapTo", "name" to sub.replacement.name), style = MaterialTheme.typography.titleSmall)
                    }
                    MicroBadge(deltaStr, if (sub.priceDelta <= 0) c.veg else c.amber, if (sub.priceDelta <= 0) c.vegTint else c.amberTint)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- #25 Interactive Layer-by-Layer Sando Builder
@Composable
fun InteractiveSandoBuilder(item: MenuItem, selectedLabels: List<String>) {
    val c = colors
    val lowerAll = (selectedLabels + item.name).joinToString(" ").lowercase()
    val hasCheese = "cheese" in lowerAll || "cheddar" in lowerAll || "mozz" in lowerAll
    val hasExtraSauce = "sauce" in lowerAll || "mayo" in lowerAll || "garlic" in lowerAll || "spicy" in lowerAll
    val isParotta = "parotta" in item.name.lowercase() || "parota" in item.name.lowercase()
    val fillingColor = if (item.isVeg) Color(0xFF2E8B57) else Color(0xFFB8421B)
    val breadColor = if (isParotta) Color(0xFFE7B971) else Color(0xFFD9A05B)
    val cheeseHeight by animateDpAsState(if (hasCheese) 10.dp else 4.dp, spring(), label = "cheese")
    val sauceHeight by animateDpAsState(if (hasExtraSauce) 9.dp else 4.dp, spring(), label = "sauce")

    SandosCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Layers, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
            Text(t("builder.title"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            MicroBadge(t(if (isParotta) "builder.parotta" else "builder.brioche"), c.ink, c.cardSunken)
        }
        Spacer(Modifier.height(4.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // Top bun / flaky crust
            Box(Modifier.fillMaxWidth(0.86f).height(14.dp).clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 4.dp)).background(breadColor))
            // Sauce glaze
            Box(Modifier.fillMaxWidth(0.82f).height(sauceHeight).clip(PillShape).background(Color(0xFFE8501A)))
            // Cheese melt
            AnimatedVisibility(visible = true, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Box(Modifier.fillMaxWidth(0.84f).height(cheeseHeight).clip(PillShape).background(Color(0xFFF6C445)))
            }
            // Main filling / protein
            Box(Modifier.fillMaxWidth(0.88f).height(16.dp).clip(RoundedCornerShape(6.dp)).background(fillingColor))
            // Crisp crunch / slaw
            Box(Modifier.fillMaxWidth(0.82f).height(6.dp).clip(PillShape).background(Color(0xFF65A30D)))
            // Bottom bun / crust
            Box(Modifier.fillMaxWidth(0.86f).height(12.dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 10.dp, bottomEnd = 10.dp)).background(breadColor.copy(alpha = 0.9f)))
        }
        if (selectedLabels.isNotEmpty()) {
            HairlineDivider()
            Text(
                selectedLabels.joinToString(" + "),
                style = MaterialTheme.typography.labelSmall,
                color = c.inkMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------- #27 Biometric / Passkey Quick Unlock
object BiometricAuthHelper {
    fun canAuthenticate(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        val res = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
        return res == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val activity = context as? FragmentActivity
        if (activity == null) {
            onError("Biometric prompt requires FragmentActivity")
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    // Backing out of the prompt is a choice, not a failure; anything else is shown.
                    val userCancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON || errorCode == BiometricPrompt.ERROR_CANCELED
                    if (!userCancelled) onError(errString.toString())
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()
        prompt.authenticate(info)
    }
}

@Composable
fun BiometricVerifyRow(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    val c = colors
    val available = remember { BiometricAuthHelper.canAuthenticate(context) }
    val promptTitle = t("bio.promptTitle")
    val promptSub = t("bio.promptSub")
    SandosCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Fingerprint, tint = c.accent, background = c.accentTint, size = 36.dp, iconSize = 20.dp)
            Column(Modifier.weight(1f)) {
                Text(t("bio.title"), style = MaterialTheme.typography.titleSmall)
                Text(
                    t(if (available) "bio.sub" else "bio.unavailable"),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
            }
            if (enabled || available) {
                TextAction(
                    t(if (enabled) "bio.disable" else "bio.enable"),
                    onClick = {
                        if (enabled) {
                            onToggle(false)
                        } else if (available) {
                            BiometricAuthHelper.authenticate(
                                context,
                                promptTitle,
                                promptSub,
                                onSuccess = { onToggle(true) },
                                onError = { message -> android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show() },
                            )
                        }
                    },
                )
            }
        }
    }
}
