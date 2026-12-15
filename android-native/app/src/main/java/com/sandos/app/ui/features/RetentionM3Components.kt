package com.sandos.app.ui.features

import com.sandos.app.BrandConfig
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sandos.app.data.Order
import com.sandos.app.data.features.BoxQrClaimBody
import com.sandos.app.data.features.ScratchPerkRecord
import com.sandos.app.data.features.TasteLabVoteBody
import com.sandos.app.data.statusCode
import com.sandos.app.domain.features.DEFAULT_SANDOS_VPA
import com.sandos.app.domain.features.QrScanAction
import com.sandos.app.domain.features.SEVEN_DAYS_MS
import com.sandos.app.domain.features.STAMP_TARGET
import com.sandos.app.domain.features.StampProgress
import com.sandos.app.domain.features.buildUpiIntentUri
import com.sandos.app.domain.features.classifyScannedQr
import com.sandos.app.domain.features.ecoHeroBadgeUnlocked
import com.sandos.app.domain.features.secretMenuUnlocked
import com.sandos.app.domain.rupees
import com.sandos.app.i18n.tr
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Field
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.Sheet
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate

// ---------------------------------------------------------------- #29 Instant UPI Intent Checkout
@Composable
fun UpiIntentPayCard(app: AppModel, order: Order) {
    val c = colors
    val context = LocalContext.current
    val language = LocalLanguage.current
    val amount = order.amountPayable ?: order.grandTotal
    SandosCard(color = c.accentTint, border = c.accent.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.Payments, tint = c.onAccent, background = c.accent)
            Column(Modifier.weight(1f)) {
                Text(t("upi.instantTitle"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(t("upi.instantSub", "amount" to rupees(amount)), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        PrimaryButton(
            text = t("upi.payNow", "amount" to rupees(amount)),
            icon = Icons.Rounded.Payments,
            onClick = {
                val uri = buildUpiIntentUri(DEFAULT_SANDOS_VPA, BrandConfig.BRAND_NAME, amount, order.tokenNumber)
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                val chooser = Intent.createChooser(intent, tr(language, "upi.chooserTitle"))
                try {
                    context.startActivity(chooser)
                } catch (_: ActivityNotFoundException) {
                    app.deps.notice.value = tr(language, "split.noUpi")
                } catch (_: SecurityException) {
                    app.deps.notice.value = tr(language, "split.noUpi")
                }
            },
        )
    }
}

// ---------------------------------------------------------------- #30 Canvas Scratch Card
@Composable
fun ScratchCardPromoBanner(onOpen: () -> Unit) {
    val c = colors
    SandosCard(
        color = c.amberTint,
        border = c.star.copy(alpha = 0.45f),
        onClick = onOpen,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.AutoAwesome, tint = Color.White, background = c.star)
            Column(Modifier.weight(1f)) {
                Text(t("scratch.bannerTitle"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold))
                Text(t("scratch.bannerSub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            MicroBadge(t("scratch.tapOpen"), c.accent, c.card)
        }
    }
}

@Composable
fun CanvasScratchCardSheet(
    app: AppModel,
    order: Order,
    onDismiss: () -> Unit,
) {
    val c = colors
    val language = LocalLanguage.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val features by app.deps.featurePrefs.state.collectAsState()

    var revealedPerk by remember(order.id) {
        mutableStateOf(features.scratchPerks.firstOrNull { it.orderId == order.id })
    }
    var unlocked by remember(order.id) { mutableStateOf(revealedPerk != null) }
    var loadingPerk by remember { mutableStateOf(false) }

    val paths = remember { mutableStateListOf<Path>() }
    var currentPath by remember { mutableStateOf<Path?>(null) }
    var strokeStep by remember { mutableIntStateOf(0) }
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    val cols = 10
    val rows = 5
    val clearedCells = remember { BooleanArray(cols * rows) }
    var clearedCount by remember { mutableIntStateOf(0) }

    val v45 by app.v45.state.collectAsState()
    val scratchKey = "scratch:${order.id}"
    val serverPerk = v45.scratch[order.id]
    LaunchedEffect(serverPerk) {
        val res = serverPerk ?: return@LaunchedEffect
        val perk = ScratchPerkRecord(
            id = "scratch-${order.id}",
            orderId = order.id,
            titleEn = res.title,
            titleTa = res.titleTa.ifBlank { res.title },
            code = res.code,
            expiresAtEpochMs = System.currentTimeMillis() + res.expiresDays.coerceAtLeast(1) * 24L * 3600L * 1000L,
        )
        revealedPerk = perk
        app.deps.featurePrefs.update { cur ->
            val nextPerks = (cur.scratchPerks.filterNot { it.orderId == order.id } + perk).takeLast(12)
            cur.copy(scratchedOrderIds = cur.scratchedOrderIds + order.id, scratchPerks = nextPerks)
        }
    }

    fun finalizeScratch() {
        if (loadingPerk || revealedPerk != null) return
        unlocked = true
        loadingPerk = true
        view.sandosHaptic(SandosHaptic.FREEBIE_UNLOCKED)
        app.v45.clearError(scratchKey)
        app.v45.scratch(order.id) { loadingPerk = false }
    }

    fun markTouch(pos: Offset) {
        if (unlocked) return
        val w = boxSize.width.coerceAtLeast(1).toFloat()
        val h = boxSize.height.coerceAtLeast(1).toFloat()
        val cx = ((pos.x / w) * cols).toInt().coerceIn(0, cols - 1)
        val cy = ((pos.y / h) * rows).toInt().coerceIn(0, rows - 1)
        for (dx in -1..1) {
            for (dy in -1..1) {
                val nx = (cx + dx).coerceIn(0, cols - 1)
                val ny = (cy + dy).coerceIn(0, rows - 1)
                val idx = ny * cols + nx
                if (!clearedCells[idx]) {
                    clearedCells[idx] = true
                    clearedCount++
                }
            }
        }
        if (clearedCount >= (cols * rows * 0.45f)) {
            finalizeScratch()
        }
    }

    Sheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.AutoAwesome, tint = Color.White, background = c.star)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("scratch.sheetTitle"), style = MaterialTheme.typography.titleLarge)
                Text(t("scratch.sheetSub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }

        val cardShape = RoundedCornerShape(20.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(cardShape)
                .border(1.dp, c.star.copy(alpha = 0.5f), cardShape)
                .onSizeChanged { boxSize = it },
            contentAlignment = Alignment.Center,
        ) {
            // Underlying revealed reward
            val preview = revealedPerk
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(c.accentTint, c.amberTint)))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = c.accent, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(8.dp))
                if (preview != null) {
                    Text(
                        if (language == "ta") preview.titleTa else preview.titleEn,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    MicroBadge(preview.code, c.accent, c.card)
                }
            }

            // Scratchable metallic foil overlay
            if (!unlocked) {
                @Suppress("UNUSED_VARIABLE")
                val trigger = strokeStep
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .pointerInput(unlocked) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val p = Path().apply { moveTo(start.x, start.y) }
                                    currentPath = p
                                    paths.add(p)
                                    markTouch(start)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    strokeStep++
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    currentPath?.lineTo(change.position.x, change.position.y)
                                    markTouch(change.position)
                                    strokeStep++
                                },
                                onDragEnd = { currentPath = null },
                            )
                        },
                ) {
                    drawRect(
                        brush = Brush.linearGradient(listOf(Color(0xFFC9A66B), Color(0xFFE3C993), Color(0xFFB48C4E))),
                    )
                    val strokeStyle = Stroke(width = 72f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    paths.forEach { path ->
                        drawPath(path = path, color = Color.Transparent, style = strokeStyle, blendMode = BlendMode.Clear)
                    }
                }
                Text(
                    t("scratch.dragHint"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color(0xFF4A3410),
                )
            }
        }

        AnimatedVisibility(unlocked && revealedPerk != null, enter = fadeIn()) {
            val perk = revealedPerk ?: return@AnimatedVisibility
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("scratch.validSevenDays"), style = MaterialTheme.typography.labelMedium, color = c.veg)
                PrimaryButton(
                    text = t("scratch.applyCode", "code" to perk.code),
                    icon = Icons.Rounded.CheckCircle,
                    onClick = {
                        app.cart.setOptions { it.copy(offerCode = perk.code) }
                        app.deps.notice.value = tr(language, "offer.copied", "code" to perk.code)
                        onDismiss()
                    },
                )
            }
        }
        v45.errors[scratchKey]?.let { err ->
            Text(err, style = MaterialTheme.typography.bodySmall, color = c.nonVeg)
            if (!loadingPerk) TextAction(t("v45.retry"), { finalizeScratch() })
        }
        if (!unlocked) {
            SecondaryButton(t("scratch.revealNow"), { finalizeScratch() }, Modifier.fillMaxWidth())
        }
    }
}

// ---------------------------------------------------------------- #31 Digital Stamp Card
@Composable
fun DigitalStampCard(
    app: AppModel,
    onClaimed: (String) -> Unit,
) {
    val c = colors
    val v45 by app.v45.state.collectAsState()
    val stamps = v45.hub?.stamps ?: return
    val target = stamps.target.coerceAtLeast(1)
    val filled = stamps.stamps.coerceIn(0, target)
    val ready = stamps.stamps >= target
    val busy = "stamps" in v45.busy

    SandosCard(border = c.accent.copy(alpha = 0.25f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.LocalCafe, tint = c.accent, background = c.accentTint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("stamp.title"), style = MaterialTheme.typography.titleMedium)
                Text(t("stamp.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            MicroBadge(t("stamp.progress", "stamps" to stamps.stamps, "target" to target), c.accent, c.accentTint)
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            (1..target).forEach { slot ->
                val isFilled = slot <= filled
                Box(
                    Modifier
                        .size(if (target > 6) 32.dp else 42.dp)
                        .clip(CircleShape)
                        .background(if (isFilled) c.accent else c.cardSunken)
                        .border(1.5.dp, if (isFilled) c.accent else c.hairline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isFilled) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(18.dp))
                    } else {
                        Text("$slot", style = numeric(13, FontWeight.Bold), color = c.inkMuted)
                    }
                }
            }
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (ready) c.veg else c.amberTint)
                    .border(1.5.dp, if (ready) c.veg else c.star, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.WorkspacePremium,
                    contentDescription = t("stamp.sixthFree"),
                    tint = if (ready) Color.White else c.star,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        v45.errors["stamps"]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
        if (ready) {
            PrimaryButton(
                text = t("stamp.claim"),
                enabled = !busy,
                icon = Icons.Rounded.CardGiftcard,
                color = c.veg,
                onClick = {
                    app.v45.clearError("stamps")
                    app.v45.claimStamps { res -> if (res.ok) onClaimed(res.message) }
                },
            )
        }
    }
}

// ---------------------------------------------------------------- #32 Swiggy/Zomato Box QR Converter + Table QR Scanner
@Composable
fun QrConverterSheet(app: AppModel, onDismiss: () -> Unit) {
    val c = colors
    val language = LocalLanguage.current
    val v45 by app.v45.state.collectAsState()
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var success by remember { mutableStateOf<String?>(null) }
    val busy = "boxqr" in v45.busy || "table" in v45.busy

    fun processCode(raw: String) {
        error = null
        success = null
        when (val action = classifyScannedQr(raw)) {
            is QrScanAction.Table -> {
                app.v45.resolveTable(raw.trim()) { table, res ->
                    if (res.ok && table != null) {
                        if (table.storeCode.isNotBlank()) app.menu.selectStore(table.storeCode)
                        app.prefs.update { it.copy(mode = "DINE_IN", tableNumber = table.tableNumber.take(10)) }
                        app.deps.notice.value = tr(language, "qr.tableSwitched", "table" to table.tableNumber)
                        onDismiss()
                        app.go(Routes.HOME)
                    } else error = res.message
                }
            }
            is QrScanAction.BoxBonus -> {
                app.v45.claimBoxCode(action.code) { res ->
                    if (res.ok) {
                        val code = action.code
                        success = res.message
                        app.cart.applyPromo(code)
                    } else error = res.message
                }
            }
            QrScanAction.Invalid -> error = tr(language, "qr.invalid")
        }
    }

    val scannerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val scanned = result.data?.getStringExtra("SCAN_RESULT")
            ?: result.data?.dataString
        if (!scanned.isNullOrBlank()) {
            input = scanned
            processCode(scanned)
        }
    }

    Sheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.QrCodeScanner, tint = c.accent, background = c.accentTint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("qr.title"), style = MaterialTheme.typography.titleLarge)
                Text(t("qr.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }

        SecondaryButton(
            text = t("qr.openScanner"),
            icon = Icons.Rounded.QrCodeScanner,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val zxing = Intent("com.google.zxing.client.android.SCAN").putExtra("SCAN_MODE", "QR_CODE_MODE")
                try {
                    scannerLauncher.launch(zxing)
                } catch (_: ActivityNotFoundException) {
                    app.deps.notice.value = tr(language, "qr.scannerUnavailable")
                }
            },
        )

        Field(input, { input = it.take(80); error = null; success = null }, t("qr.boxPlaceholder"))
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
        success?.let { Text(it, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = c.veg) }

        PrimaryButton(
            text = if (busy) t("common.working") else t("qr.claimBtn"),
            enabled = input.isNotBlank() && !busy,
            onClick = { processCode(input) },
        )
    }
}

// ---------------------------------------------------------------- #33 Birthday Treat Banner
@Composable
fun BirthdayTreatBanner(app: AppModel) {
    val c = colors
    val v45 by app.v45.state.collectAsState()
    if (v45.hub?.birthdayClaimable != true) return
    val busy = "birthday" in v45.busy
    SandosCard(color = c.accentTint, border = c.accent.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.Cake, tint = Color.White, background = c.accent)
            Column(Modifier.weight(1f)) {
                Text(t("bday.bannerTitle"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold))
                Text(t("bday.bannerSub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            if (!busy) TextAction(t("bday.claim"), { app.v45.clearError("birthday"); app.v45.claimBirthday { r -> if (r.ok) app.deps.notice.value = r.message } })
        }
        v45.errors["birthday"]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
    }
}

// ---------------------------------------------------------------- #36 Sandos Taste Lab
@Composable
fun TasteLabCard(app: AppModel, loyaltyTier: String?) {
    val c = colors
    val language = LocalLanguage.current
    val v45 by app.v45.state.collectAsState()
    val poll = v45.tasteLab ?: return
    val unlocked = secretMenuUnlocked(loyaltyTier)
    val busy = "vote" in v45.busy
    val storeCode = app.prefs.value.storeCode

    SandosCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Science, tint = c.accent, background = c.accentTint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("tastelab.title"), style = MaterialTheme.typography.titleMedium)
                val question = if (language == "ta") poll.questionTa.ifBlank { poll.question } else poll.question
                Text(question.ifBlank { t("tastelab.sub") }, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            MicroBadge(
                if (unlocked) t("tastelab.secretOpen") else t("tastelab.secretLocked"),
                if (unlocked) c.veg else c.amber,
                if (unlocked) c.vegTint else c.amberTint,
            )
        }

        poll.options.forEach { option ->
            val anim by animateFloatAsState((option.percent / 100f).coerceIn(0f, 1f), label = option.id)
            val voted = poll.myVote == option.id
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (voted) c.accentTint else c.cardSunken)
                    .clickable(enabled = !busy) {
                        app.v45.clearError("vote")
                        app.v45.voteTasteLab(option.id, storeCode) { r -> if (r.ok) app.deps.notice.value = tr(language, "tastelab.voted") }
                    }
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (language == "ta") option.nameTa.ifBlank { option.name } else option.name,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${option.percent}% · " + t("tastelab.votes", "n" to option.votes), style = numeric(12, FontWeight.ExtraBold), color = if (voted) c.accent else c.inkMuted)
                }
                LinearProgressIndicator(
                    progress = { anim },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(PillShape),
                    color = if (voted) c.accent else c.veg,
                    trackColor = c.card,
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
            }
        }
        v45.errors["vote"]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.nonVeg) }
    }
}

// ---------------------------------------------------------------- #37 Zero-Plastic Eco-Impact Counter
@Composable
fun EcoImpactCard(savedCount: Int, toNext: Int? = null) {
    val c = colors
    val hero = ecoHeroBadgeUnlocked(savedCount)
    SandosCard(color = c.vegTint, border = c.veg.copy(alpha = 0.3f), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.Eco, tint = c.veg, background = c.card)
            Column(Modifier.weight(1f)) {
                if (toNext != null && toNext > 0) {
                    Text(t("eco.count", "n" to savedCount, "next" to toNext), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.ink)
                } else {
                    Text(t("eco.title", "n" to savedCount), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.ink)
                }
                Text(t("eco.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            if (hero) {
                MicroBadge(t("eco.heroBadge"), c.veg, c.card, Icons.Rounded.Star)
            }
        }
    }
}

// ---------------------------------------------------------------- #40 Severe Allergen Hard Lock Dialog
@Composable
fun AllergenHardLockDialog(
    dishName: String,
    conflicts: List<String>,
    onCancel: () -> Unit,
    onOverrideConfirm: () -> Unit,
) {
    val c = colors
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.nonVeg) },
        title = { Text(t("allergen.lockTitle")) },
        text = {
            Text(
                t("allergen.lockBody", "dish" to dishName, "list" to conflicts.joinToString(", ")),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onOverrideConfirm) {
                Text(t("allergen.override"), color = c.nonVeg, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(t("common.cancel"))
            }
        },
    )
}
