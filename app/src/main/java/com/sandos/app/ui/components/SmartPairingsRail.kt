package com.sandos.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sandos.app.data.Pairing
import com.sandos.app.domain.localised
import com.sandos.app.domain.rupees
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

/** "Pairs great with your order": up to three compact suggestions with a 1-tap add. Renders nothing when empty. */
@Composable
fun SmartPairingsRail(
    pairings: List<Pairing>,
    imageUrl: (String?) -> String?,
    inCart: (Int) -> Int,
    onAdd: (Pairing) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pairings.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(t("pairings.title"))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 4.dp)) {
            items(pairings, key = { it.dishId }) { pairing ->
                PairingCard(pairing, imageUrl(pairing.imageUrl.ifBlank { null }), inCart(pairing.dishId), onAdd = { onAdd(pairing) })
            }
        }
    }
}

@Composable
private fun PairingCard(pairing: Pairing, image: String?, qty: Int, onAdd: () -> Unit) {
    val c = colors
    val language = LocalLanguage.current
    val name = localised(language, pairing.name, pairing.nameTa)
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.width(132.dp).clip(shape).background(c.card).border(1.dp, c.hairline, shape).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DishImage(image, name, Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(12.dp))
        Text(
            name, style = MaterialTheme.typography.labelLarge, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            minLines = 2,
        )
        Text(rupees(pairing.unitPrice), style = numeric(13, FontWeight.Bold), color = c.ink)
        if (pairing.reason.isNotBlank()) {
            Text(
                pairing.reason, style = MaterialTheme.typography.labelSmall, color = c.amber, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clip(PillShape).background(c.amberTint).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        AddPill(qty, onAdd)
    }
}

/** "+ ADD", then a check and the quantity once in the cart (still tappable to add one more). */
@Composable
private fun AddPill(qty: Int, onClick: () -> Unit) {
    val c = colors
    val added = qty > 0
    val label = t("pairings.add")
    Box(
        Modifier.fillMaxWidth().height(32.dp).clip(PillShape)
            .background(if (added) c.vegTint else c.accentTint)
            .border(1.dp, if (added) c.veg.copy(alpha = 0.3f) else c.accent.copy(alpha = 0.3f), PillShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (added) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = c.veg, modifier = Modifier.size(14.dp))
                Text("$qty", style = numeric(13), color = c.veg)
            }
        } else {
            Text(label, style = MaterialTheme.typography.labelLarge, color = c.accent, maxLines = 1)
        }
    }
}
