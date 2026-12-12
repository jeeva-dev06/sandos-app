package com.sandos.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sandos.app.data.KitchenPulse
import com.sandos.app.domain.kitchenLoad
import com.sandos.app.domain.kitchenPulseLabel
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors

/** Live kitchen load as a crisp pill: a breathing dot tinted by load (quiet, steady, busy) and "3 orders on the grill · ~18 min". */
@Composable
fun KitchenPulsePill(pulse: KitchenPulse, modifier: Modifier = Modifier) {
    val c = colors
    val tone = when (kitchenLoad(pulse)) {
        "BUSY" -> c.nonVeg
        "MODERATE" -> c.amber
        else -> c.veg
    }
    val label = kitchenPulseLabel(pulse, LocalLanguage.current)
    Row(
        modifier.clip(PillShape).background(c.card).border(1.dp, c.hairline, PillShape).padding(start = 6.dp, end = 12.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PulseDot(tone, size = 6.dp)
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
