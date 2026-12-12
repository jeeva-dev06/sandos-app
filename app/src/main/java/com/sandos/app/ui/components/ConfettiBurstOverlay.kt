package com.sandos.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.sandos.app.domain.FreebieStage
import com.sandos.app.ui.theme.colors
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val PARTICLES = 72
private const val DURATION_MS = 900

/** True only when the freebie was just earned: LOCKED to UNLOCKED or CLAIMED. Never on first composition or CLAIMED to UNLOCKED. */
fun shouldCelebrate(previous: FreebieStage?, next: FreebieStage): Boolean =
    previous == FreebieStage.LOCKED && (next == FreebieStage.UNLOCKED || next == FreebieStage.CLAIMED)

private class Particle(
    val angle: Float,
    val speed: Float,
    val spin: Float,
    val size: Float,
    val color: Int,
    val wide: Boolean,
)

private fun particles(seed: Int): List<Particle> {
    val rnd = Random(seed)
    return List(PARTICLES) {
        Particle(
            // Mostly upward fan, so the pieces rise before gravity pulls them down.
            angle = (-90f + (rnd.nextFloat() - 0.5f) * 150f) * (Math.PI.toFloat() / 180f),
            speed = 0.45f + rnd.nextFloat() * 0.75f,
            spin = (rnd.nextFloat() - 0.5f) * 900f,
            size = 0.7f + rnd.nextFloat() * 0.8f,
            color = rnd.nextInt(4),
            wide = rnd.nextBoolean(),
        )
    }
}

/**
 * One-shot confetti. Plays each time [trigger] changes to a new non-null value, with a single long-press haptic
 * per burst. Draws nothing when idle and never intercepts touches.
 */
@Composable
fun ConfettiBurstOverlay(trigger: Any?, modifier: Modifier = Modifier) {
    val c = colors
    val haptic = LocalHapticFeedback.current
    val progress = remember { Animatable(1f) }
    var burst by remember { mutableStateOf<List<Particle>?>(null) }
    LaunchedEffect(trigger) {
        if (trigger == null) return@LaunchedEffect
        burst = particles(trigger.hashCode())
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        progress.snapTo(0f)
        progress.animateTo(1f, tween(DURATION_MS, easing = LinearEasing))
        burst = null
    }
    val pieces = burst ?: return
    val palette = listOf(c.accent, c.amber, c.veg, c.star)
    Canvas(modifier.fillMaxSize()) {
        val t = progress.value
        val origin = Offset(size.width / 2f, size.height * 0.35f)
        val reach = size.minDimension * 1.1f
        val gravity = size.height * 0.9f
        val fade = if (t < 0.7f) 1f else (1f - t) / 0.3f
        pieces.forEach { p ->
            val x = origin.x + cos(p.angle) * p.speed * reach * t
            val y = origin.y + sin(p.angle) * p.speed * reach * t + gravity * t * t
            val side = 7.dp.toPx() * p.size
            val color: Color = palette[p.color].copy(alpha = fade.coerceIn(0f, 1f))
            rotate(p.spin * t, Offset(x, y)) {
                drawRect(color, Offset(x - side / 2f, y - side / 2f), Size(if (p.wide) side * 1.6f else side, side))
            }
        }
    }
}
