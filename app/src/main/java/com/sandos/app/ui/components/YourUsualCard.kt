package com.sandos.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sandos.app.data.YourUsual
import com.sandos.app.domain.localised
import com.sandos.app.domain.rupees
import com.sandos.app.domain.usualSummary
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

private val Thumb = 40.dp
private val Overlap = 22.dp

/** "Your Usual": the customer's most-ordered basket as one compact row with a 1-tap "Add Again" pill or Slide-to-Reorder sheet. */
@Composable
fun YourUsualCard(
    usual: YourUsual,
    imageUrl: (String?) -> String?,
    onAddAgain: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSlide: (() -> Unit)? = null,
) {
    val c = colors
    val language = LocalLanguage.current
    val dishes = usual.items.take(3)
    if (dishes.isEmpty()) return
    val shape = CardShape
    val times = if (usual.orderCount > 1) t("usual.times", "n" to usual.orderCount) else t("usual.once")
    Row(
        modifier.fillMaxWidth().height(72.dp).clip(shape).background(c.card).border(1.dp, c.hairline, shape)
            .then(if (onOpenSlide != null) Modifier.clickable(onClick = onOpenSlide) else Modifier)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(Thumb + Overlap * (dishes.size - 1)).height(Thumb)) {
            dishes.forEachIndexed { i, dish ->
                DishImage(
                    imageUrl(dish.imageUrl.ifBlank { null }), localised(language, dish.name, dish.nameTa),
                    Modifier.offset(x = Overlap * i).size(Thumb).border(2.dp, c.card, CircleShape),
                    shape = CircleShape,
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                "${t("usual.title")} · $times", style = MaterialTheme.typography.labelSmall, color = c.accent,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                usualSummary(usual, language), style = MaterialTheme.typography.titleSmall, color = c.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(rupees(usual.totalPrice), style = numeric(12, FontWeight.SemiBold), color = c.inkMuted)
        }
        AddAgainPill(onAddAgain)
    }
}

/** Ember pill with a slow breathing glow. */
@Composable
private fun AddAgainPill(onClick: () -> Unit) {
    val c = colors
    val glow by rememberInfiniteTransition(label = "usualGlow").animateFloat(
        initialValue = 0.25f, targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow",
    )
    val label = t("usual.addAgain")
    Box(
        Modifier.height(34.dp)
            .shadow(6.dp, PillShape, ambientColor = c.accent.copy(alpha = glow), spotColor = c.accent.copy(alpha = glow))
            .clip(PillShape).background(c.accentGradient)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = c.onAccent, maxLines = 1)
    }
}
