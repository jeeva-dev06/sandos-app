package com.sandos.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.sandos.app.domain.DelayApology
import com.sandos.app.domain.delayHeadline
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t

/** A warm apology for a late order: wallet credit when there is one, the server's own words in English. Animates in on first show. */
@Composable
fun DelayApologyBanner(apology: DelayApology, modifier: Modifier = Modifier) {
    val c = colors
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val headline = delayHeadline(apology, LocalLanguage.current)
    AnimatedVisibility(
        visible = shown,
        modifier = modifier,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(CardShape).background(c.amberTint).border(1.dp, c.amber.copy(alpha = 0.25f), CardShape).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            IconBadge(
                if (apology.amount > 0) Icons.Rounded.Favorite else Icons.Rounded.Schedule,
                tint = c.amber, background = c.card, size = 36.dp, iconSize = 18.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(headline, style = MaterialTheme.typography.titleSmall, color = c.ink)
                Text(t("delay.body"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
    }
}
