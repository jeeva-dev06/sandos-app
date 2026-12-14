package com.sandos.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sandos.app.domain.MAX_ITEM_QTY
import com.sandos.app.i18n.tr
import com.sandos.app.domain.rupees
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import com.sandos.app.voice.VoiceInputController
import com.sandos.app.voice.VoiceInputState
import com.sandos.app.voice.VoiceLine
import com.sandos.app.voice.VoiceOrderUiState
import com.sandos.app.voice.VoicePhase
import com.sandos.app.voice.changeQuantity
import com.sandos.app.voice.failed
import com.sandos.app.voice.listening
import com.sandos.app.voice.parseVoice
import com.sandos.app.voice.parsing
import com.sandos.app.voice.toCartLines
import com.sandos.app.voice.voiceLanguageTag
import com.sandos.app.voice.voiceResultState
import com.sandos.app.voice.withPartial
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Voice ordering: speak or type an order in English, Tamil or Tanglish, review the dishes, add them all. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceOrderSheet(app: AppModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember { VoiceInputController(context) }
    DisposableEffect(controller) { onDispose { controller.destroy() } }

    var ui by remember { mutableStateOf(VoiceOrderUiState()) }
    var text by remember { mutableStateOf("") }
    var permissionDenied by remember { mutableStateOf(false) }
    val input by controller.state.collectAsState()
    val rms = (input as? VoiceInputState.Listening)?.rmsLevel ?: 0f

    fun parse(raw: String) {
        val query = raw.trim()
        if (query.isEmpty()) return
        controller.stop()
        ui = ui.parsing(query)
        scope.launch {
            val items = app.items()
            ui = try {
                voiceResultState(parseVoice(app.deps.api, query, app.prefs.value.storeCode, items), items, query)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ui.failed()
            }
        }
    }

    LaunchedEffect(input) {
        when (val s = input) {
            is VoiceInputState.Listening -> if (ui.phase != VoicePhase.Listening) ui = ui.listening()
            is VoiceInputState.Partial -> ui = ui.withPartial(s.text)
            is VoiceInputState.Final -> {
                text = s.text
                parse(s.text)
                controller.reset()
            }
            is VoiceInputState.Error -> {
                if (ui.phase == VoicePhase.Listening || ui.phase == VoicePhase.Idle) ui = ui.failed()
                controller.reset()
            }
            else -> Unit
        }
    }

    fun startListening() {
        text = ""
        ui = VoiceOrderUiState().listening()
        controller.start(voiceLanguageTag(app.prefs.value.language))
        if (controller.state.value is VoiceInputState.Unavailable) ui = VoiceOrderUiState()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        if (granted) startListening()
    }

    fun onMic() {
        if (ui.phase == VoicePhase.Listening) {
            controller.stop()
            return
        }
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            permissionDenied = false
            startListening()
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val c = colors
    val language = LocalLanguage.current
    val footer: (@Composable () -> Unit)? = if (ui.phase == VoicePhase.Results && ui.lines.isNotEmpty()) {
        {
            PrimaryButton(
                text = t("voice.addAll", "price" to rupees(ui.total)),
                icon = Icons.Rounded.ShoppingBag,
                onClick = {
                    val lines = toCartLines(ui, app.items())
                    lines.forEach { app.addToCart(it) }
                    app.deps.notice.value = if (lines.size == 1) tr(language, "voice.addedOne") else tr(language, "voice.added", "n" to lines.size)
                    onDismiss()
                },
            )
        }
    } else {
        null
    }

    Sheet(
        onDismiss = onDismiss,
        header = {
            VoiceHeader(
                ui = ui,
                rms = rms,
                status = statusText(ui, input, permissionDenied),
                onMic = ::onMic,
            )
        },
        footer = footer,
    ) {
        // Typed fallback, so the sheet works on emulators and in noisy places.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Field(value = text, onChange = { text = it }, label = t("voice.typeInstead")) }
            SecondaryButton(t("voice.parse"), onClick = { parse(text) }, enabled = text.isNotBlank() && ui.phase != VoicePhase.Parsing)
        }
        Text(t("voice.typeHint"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)

        if (ui.phase == VoicePhase.Idle || ui.phase == VoicePhase.Error || ui.phase == VoicePhase.Empty) {
            Text(t("voice.try"), style = MaterialTheme.typography.labelMedium, color = c.inkMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("voice.example1", "voice.example2").forEach { key ->
                    val example = t(key)
                    Chip(example, selected = false, onClick = { text = example; parse(example) })
                }
            }
        }

        if (ui.phase == VoicePhase.Empty) {
            Text(t("voice.empty"), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }

        if (ui.phase == VoicePhase.Results || ui.phase == VoicePhase.Empty) {
            if (ui.lines.isNotEmpty()) {
                SectionTitle(t("voice.matched") + " “" + ui.transcript + "”")
                ui.lines.forEachIndexed { index, line ->
                    VoiceLineRow(app, line, onChange = { delta -> ui = ui.changeQuantity(index, delta) })
                }
            }
            if (ui.unmatched.isNotEmpty()) Notice(t("voice.unmatched", "phrases" to ui.unmatched.joinToString(", ")))
            if (ui.soldOut.isNotEmpty()) Notice(t("voice.soldOut", "names" to ui.soldOut.joinToString(", ") { it.name.ifBlank { it.phrase } }))
        }
    }
}

@Composable
private fun statusText(ui: VoiceOrderUiState, input: VoiceInputState, permissionDenied: Boolean): String = when {
    permissionDenied -> t("voice.permission")
    input is VoiceInputState.Unavailable -> t("voice.unavailable")
    ui.phase == VoicePhase.Listening -> t("voice.listening")
    ui.phase == VoicePhase.Parsing -> t("voice.thinking")
    ui.phase == VoicePhase.Error -> t("voice.error")
    else -> t("voice.tapToSpeak")
}

/** A pulsing ember mic ring that swells with the input level, the title and the live transcript. */
@Composable
private fun VoiceHeader(ui: VoiceOrderUiState, rms: Float, status: String, onMic: () -> Unit) {
    val c = colors
    val listening = ui.phase == VoicePhase.Listening
    val pulse by rememberInfiniteTransition(label = "voicePulse").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "voiceRing",
    )
    val level by animateFloatAsState(if (listening) rms else 0f, tween(120), label = "voiceLevel")
    val ring = if (listening) 1f + pulse * 0.55f + level * 0.25f else 1f + pulse * 0.18f
    val ringAlpha = if (listening) (1f - pulse) * 0.45f else (1f - pulse) * 0.18f
    val micLabel = t("voice.title")

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(width = 36.dp, height = 4.dp).clip(PillShape).background(c.hairline))
        Spacer(Modifier.height(10.dp))
        Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(84.dp).scale(ring).alpha(ringAlpha).background(c.accent, CircleShape))
            Box(Modifier.size(84.dp).scale(1f + level * 0.12f).alpha(0.16f).background(c.accent, CircleShape))
            Box(
                Modifier.size(68.dp).clip(CircleShape).background(c.accentGradient)
                    .clickable(role = Role.Button, onClick = onMic)
                    .semantics { contentDescription = micLabel },
                contentAlignment = Alignment.Center,
            ) { Icon(if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null, tint = c.onAccent, modifier = Modifier.size(30.dp)) }
        }
        Text(t("voice.title"), style = MaterialTheme.typography.titleLarge, color = c.ink, textAlign = TextAlign.Center)
        Text(t("voice.subtitle"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted, textAlign = TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (listening) PulseDot(c.accent, 6.dp)
            Text(
                if (listening && ui.partial.isNotBlank()) "“${ui.partial}”" else status,
                style = MaterialTheme.typography.titleSmall,
                color = if (listening) c.accent else c.inkMuted,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun VoiceLineRow(app: AppModel, line: VoiceLine, onChange: (Int) -> Unit) {
    val c = colors
    val ta = LocalLanguage.current == "ta" && line.nameTa.isNotBlank()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DishImage(app.mediaUrl(line.imageUrl), line.name, Modifier.size(56.dp), RoundedCornerShape(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (ta) line.nameTa else line.name, style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(rupees(line.unitPrice * line.quantity), style = numeric(14, FontWeight.Bold), color = c.ink)
            if (line.spiceLevel != null || line.note.isNotBlank()) {
                FlowPills(line)
            }
        }
        Stepper(line.quantity, onChange, canAdd = line.quantity < MAX_ITEM_QTY, compact = true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowPills(line: VoiceLine) {
    val c = colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        line.spiceLevel?.let { MicroBadge(t("voice.spice.$it"), c.accent, c.accentTint, Icons.Rounded.LocalFireDepartment) }
        if (line.note.isNotBlank()) MicroBadge(line.note, c.inkMuted, c.cardSunken, Icons.Rounded.EditNote)
    }
}

@Composable
private fun Notice(message: String) {
    val c = colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.amberTint).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = c.amber, modifier = Modifier.weight(1f))
    }
}
