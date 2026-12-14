package com.sandos.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sandos.app.data.DirectSavings
import com.sandos.app.domain.lifetimeSavingsLabel
import com.sandos.app.domain.rupees
import com.sandos.app.domain.savingsExpandable
import com.sandos.app.domain.savingsRows
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

/** Checkout strip: "You're saving ₹118 vs aggregator apps · ₹0 platform fee". Taps open a breakdown when the server sent one. */
@Composable
fun DirectSavingsStrip(savings: DirectSavings, modifier: Modifier = Modifier) {
    val c = colors
    val rows = savingsRows(savings)
    val expandable = savingsExpandable(savings)
    var open by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    val shape = CardShape
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.vegTint).border(1.dp, c.veg.copy(alpha = 0.22f), shape)
            .then(if (expandable) Modifier.clickable(role = Role.Button) { open = !open } else Modifier)
            .animateContentSize()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.Savings, contentDescription = null, tint = c.veg, modifier = Modifier.size(20.dp))
            Text(
                t("savings.strip", "amount" to rupees(savings.totalSaved)),
                style = MaterialTheme.typography.labelLarge, color = c.veg, modifier = Modifier.weight(1f),
            )
            if (expandable) Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = c.veg, modifier = Modifier.size(20.dp).rotate(turn))
        }
        DirectBenefitLine(Modifier.padding(start = 30.dp))
        if (open && expandable) {
            Column(Modifier.padding(start = 30.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("savings.breakdown"), style = MaterialTheme.typography.labelSmall, color = c.veg.copy(alpha = 0.8f))
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(t(row.labelKey), style = MaterialTheme.typography.bodySmall, color = c.veg, modifier = Modifier.weight(1f))
                        Text(rupees(row.amount), style = numeric(13), color = c.veg)
                    }
                }
            }
        }
    }
}

/** "Direct from Sandos · ₹0 platform fee": the benefit that used to sit permanently on Home. */
@Composable
fun DirectBenefitLine(modifier: Modifier = Modifier) {
    val c = colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.Verified, contentDescription = null, tint = c.veg, modifier = Modifier.size(14.dp))
        Text(t("direct.savingsNote"), style = MaterialTheme.typography.bodySmall, color = c.veg)
    }
}

/** Profile badge card: "Lifetime Direct Savings · ₹1,420 saved ordering direct". Hidden at zero. */
@Composable
fun LifetimeSavingsCard(amount: Double, modifier: Modifier = Modifier) {
    val c = colors
    val line = lifetimeSavingsLabel(amount, LocalLanguage.current) ?: return
    SandosCard(modifier, color = c.vegTint, border = c.veg.copy(alpha = 0.22f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.Verified, tint = c.veg, background = c.card, size = 40.dp, iconSize = 22.dp)
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(t("savings.lifetimeTitle"), style = MaterialTheme.typography.labelMedium, color = c.veg)
                Text(line, style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text(t("savings.lifetimeBody"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
    }
}
