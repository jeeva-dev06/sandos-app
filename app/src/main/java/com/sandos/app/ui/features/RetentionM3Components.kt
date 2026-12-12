package com.sandos.app.ui.features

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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import com.sandos.app.domain.features.TASTE_LAB_DISHES
import com.sandos.app.domain.features.buildUpiIntentUri
import com.sandos.app.domain.features.classifyScannedQr
import com.sandos.app.domain.features.deterministicScratchPerk
import com.sandos.app.domain.features.ecoHeroBadgeUnlocked
import com.sandos.app.domain.features.secretMenuUnlocked
import com.sandos.app.domain.features.tasteLabTallies
import com.sandos.app.domain.rupees
import com.sandos.app.i18n.tr
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.Routes
import com.sandos.app.ui.components.Chip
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
                val uri = buildUpiIntentUri(DEFAULT_SANDOS_VPA, "Sandos", amount, order.tokenNumber)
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

    fun finalizeScratch() {
        if (unlocked || loadingPerk) return
        unlocked = true
        loadingPerk = true
        view.sandosHaptic(SandosHaptic.FREEBIE_UNLOCKED)
        scope.launch {
            val nowMs = System.currentTimeMillis()
            val perk = runCatching {
                val res = app.deps.api.claimScratchCard(order.id)
                ScratchPerkRecord(
                    id = "scratch-${order.id}",
                    orderId = order.id,
                    titleEn = res.title.ifBlank { "₹50 Off Next Sando Order" },
                    titleTa = res.titleTa.ifBlank { res.title.ifBlank { "அடுத்த ஆர்டரில் ₹50 தள்ளுபடி" } },
                    code = res.code.ifBlank { "SCRATCH50" },
                    expiresAtEpochMs = nowMs + res.expiresDays.coerceAtLeast(1) * 24L * 3600L * 1000L,
                )
            }.getOrElse { e ->
                val missing = e.statusCode().let { it == 404 || it == 405 }
                if (missing || e is IOException) deterministicScratchPerk(order.id, nowMs)
                else deterministicScratchPerk(order.id, nowMs)
            }
            revealedPerk = perk
            loadingPerk = false
            app.deps.featurePrefs.update { cur ->
                val nextPerks = (cur.scratchPerks.filterNot { it.orderId == order.id } + perk).takeLast(12)
                cur.copy(scratchedOrderIds = cur.scratchedOrderIds + order.id, scratchPerks = nextPerks)
            }
        }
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
            val preview = revealedPerk ?: deterministicScratchPerk(order.id, System.currentTimeMillis())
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
                Text(
                    if (language == "ta") preview.titleTa else preview.titleEn,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                MicroBadge(preview.code, c.accent, c.card)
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
        if (!unlocked) {
            SecondaryButton(t("scratch.revealNow"), { finalizeScratch() }, Modifier.fillMaxWidth())
        }
    }
}

// ---------------------------------------------------------------- #31 Digital Stamp Card
@Composable
fun DigitalStampCard(
    app: AppModel,
    progress: StampProgress,
    onClaimed: (String) -> Unit,
) {
    val c = colors
    val language = LocalLanguage.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    SandosCard(border = c.accent.copy(alpha = 0.25f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.LocalCafe, tint = c.accent, background = c.accentTint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("stamp.title"), style = MaterialTheme.typography.titleMedium)
                Text(t("stamp.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            MicroBadge("${progress.filledSlots}/$STAMP_TARGET", c.accent, c.accentTint)
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            (1..STAMP_TARGET).forEach { slot ->
                val filled = slot <= progress.filledSlots
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (filled) c.accent else c.cardSunken)
                        .border(1.5.dp, if (filled) c.accent else c.hairline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (filled) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(20.dp))
                    } else {
                        Text("$slot", style = numeric(13, FontWeight.Bold), color = c.inkMuted)
                    }
                }
            }
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (progress.readyToClaim) c.veg else c.amberTint)
                    .border(1.5.dp, if (progress.readyToClaim) c.veg else c.star, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.WorkspacePremium,
                    contentDescription = t("stamp.sixthFree"),
                    tint = if (progress.readyToClaim) Color.White else c.star,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        if (progress.readyToClaim) {
            PrimaryButton(
                text = t("stamp.claim"),
                enabled = !busy,
                icon = Icons.Rounded.CardGiftcard,
                color = c.veg,
                onClick = {
                    busy = true
                    scope.launch {
                        val code = runCatching {
                            app.deps.api.claimStampReward().voucherCode.ifBlank { "STAMP6FREE" }
                        }.getOrDefault("STAMP6FREE")
                        val nowMs = System.currentTimeMillis()
                        app.deps.featurePrefs.update { cur ->
                            val perk = ScratchPerkRecord(
                                id = "stamp-${cur.stampRedeemedCount + 1}",
                                orderId = 0,
                                titleEn = "6th Free Sando Stamp Reward",
                                titleTa = "6-வது இலவச சான்டோ பரிசு",
                                code = code,
                                expiresAtEpochMs = nowMs + SEVEN_DAYS_MS,
                            )
                            cur.copy(
                                stampRedeemedCount = cur.stampRedeemedCount + 1,
                                scratchPerks = (cur.scratchPerks + perk).takeLast(12),
                            )
                        }
                        busy = false
                        onClaimed(tr(language, "stamp.claimed", "code" to code))
                    }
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
    val scope = rememberCoroutineScope()
    val features by app.deps.featurePrefs.state.collectAsState()
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun processCode(raw: String) {
        error = null
        when (val action = classifyScannedQr(raw)) {
            is QrScanAction.Table -> {
                if (!action.storeCode.isNullOrBlank()) {
                    app.menu.selectStore(action.storeCode)
                }
                app.prefs.update { it.copy(mode = "DINE_IN", tableNumber = action.tableNumber.take(10)) }
                app.deps.notice.value = tr(language, "qr.tableSwitched", "table" to action.tableNumber)
                onDismiss()
                app.go(Routes.HOME)
            }
            is QrScanAction.BoxBonus -> {
                if (action.code in features.boxQrClaimedCodes) {
                    error = tr(language, "qr.alreadyClaimed")
                    return
                }
                busy = true
                scope.launch {
                    val bonus = runCatching {
                        app.deps.api.claimBoxQr(BoxQrClaimBody(action.code))
                    }.getOrNull()
                    val voucherCode = bonus?.code?.ifBlank { "DIRECT50" } ?: "DIRECT50"
                    val amount = bonus?.bonusAmount ?: 50.0
                    val nowMs = System.currentTimeMillis()
                    app.deps.featurePrefs.update { cur ->
                        val perk = ScratchPerkRecord(
                            id = "boxqr-${action.code}",
                            orderId = 0,
                            titleEn = "Direct Box Switch Bonus (${rupees(amount)})",
                            titleTa = "நேரடி ஆர்டர் போனஸ் (${rupees(amount)})",
                            code = voucherCode,
                            expiresAtEpochMs = nowMs + SEVEN_DAYS_MS,
                        )
                        cur.copy(
                            boxQrClaimedCodes = cur.boxQrClaimedCodes + action.code,
                            scratchPerks = (cur.scratchPerks + perk).takeLast(12),
                        )
                    }
                    busy = false
                    app.cart.setOptions { it.copy(offerCode = voucherCode) }
                    app.deps.notice.value = tr(language, "qr.boxSuccess", "amount" to rupees(amount), "code" to voucherCode)
                    onDismiss()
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

        Field(input, { input = it.take(80); error = null }, t("qr.inputHint"))
        if (error != null) {
            Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = c.nonVeg)
        }

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("SANDOS-DIRECT-100", false, { input = "SANDOS-DIRECT-100" })
            Chip("sandos://table/ANNA/T4", false, { input = "sandos://table/ANNA/T4" })
        }

        PrimaryButton(
            text = t("qr.claimBtn"),
            enabled = input.isNotBlank() && !busy,
            onClick = { processCode(input) },
        )
    }
}

// ---------------------------------------------------------------- #33 Birthday Treat Banner
@Composable
fun BirthdayTreatBanner(app: AppModel, onClaim: () -> Unit) {
    val c = colors
    SandosCard(color = c.accentTint, border = c.accent.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.Cake, tint = Color.White, background = c.accent)
            Column(Modifier.weight(1f)) {
                Text(t("bday.bannerTitle"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold))
                Text(t("bday.bannerSub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            TextAction(t("bday.claim"), onClaim)
        }
    }
}

fun claimBirthdayTreat(app: AppModel, language: String) {
    val nowMs = System.currentTimeMillis()
    val year = LocalDate.now().year
    app.deps.featurePrefs.update { cur ->
        val perk = ScratchPerkRecord(
            id = "bday-$year",
            orderId = 0,
            titleEn = "Birthday Week Freebie Treat",
            titleTa = "பிறந்தநாள் வார சிறப்பு இலவசம்",
            code = "BDAYTREAT",
            expiresAtEpochMs = nowMs + SEVEN_DAYS_MS,
        )
        cur.copy(
            birthdayTreatClaimedYear = year,
            scratchPerks = (cur.scratchPerks.filterNot { it.id == perk.id } + perk).takeLast(12),
        )
    }
    app.cart.setOptions { it.copy(offerCode = "BDAYTREAT") }
    app.deps.notice.value = tr(language, "bday.claimed")
}

// ---------------------------------------------------------------- #36 Sandos Taste Lab
@Composable
fun TasteLabCard(app: AppModel, loyaltyTier: String?) {
    val c = colors
    val language = LocalLanguage.current
    val scope = rememberCoroutineScope()
    val features by app.deps.featurePrefs.state.collectAsState()
    val userVote = features.tasteLabVotes["current"]
    val tallies = remember(userVote) { tasteLabTallies(userVote) }
    val unlocked = secretMenuUnlocked(loyaltyTier)

    SandosCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Science, tint = c.accent, background = c.accentTint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("tastelab.title"), style = MaterialTheme.typography.titleMedium)
                Text(t("tastelab.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
            MicroBadge(
                if (unlocked) t("tastelab.secretOpen") else t("tastelab.secretLocked"),
                if (unlocked) c.veg else c.amber,
                if (unlocked) c.vegTint else c.amberTint,
            )
        }

        TASTE_LAB_DISHES.forEach { dish ->
            val pct = tallies[dish.id] ?: 0
            val anim by animateFloatAsState((pct / 100f).coerceIn(0f, 1f), label = dish.id)
            val voted = userVote == dish.id
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (voted) c.accentTint else c.cardSunken)
                    .clickable {
                        app.deps.featurePrefs.update { cur ->
                            cur.copy(tasteLabVotes = cur.tasteLabVotes + ("current" to dish.id))
                        }
                        scope.launch {
                            runCatching { app.deps.api.voteTasteLab(TasteLabVoteBody(dish.id)) }
                        }
                    }
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (language == "ta") dish.nameTa else dish.nameEn,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Text("$pct%", style = numeric(13, FontWeight.ExtraBold), color = if (voted) c.accent else c.inkMuted)
                }
                Text(
                    if (language == "ta") dish.descTa else dish.descEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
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
    }
}

// ---------------------------------------------------------------- #37 Zero-Plastic Eco-Impact Counter
@Composable
fun EcoImpactCard(savedCount: Int) {
    val c = colors
    val hero = ecoHeroBadgeUnlocked(savedCount)
    SandosCard(color = c.vegTint, border = c.veg.copy(alpha = 0.3f), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.Eco, tint = c.veg, background = c.card)
            Column(Modifier.weight(1f)) {
                Text(t("eco.title", "n" to savedCount), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.ink)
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
