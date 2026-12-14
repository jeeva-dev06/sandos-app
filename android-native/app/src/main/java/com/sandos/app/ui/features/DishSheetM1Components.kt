package com.sandos.app.ui.features

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sandos.app.data.MenuItem
import com.sandos.app.domain.features.chennaiSpiceLevel
import com.sandos.app.ui.components.DishImage
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t

/** #12 Visual 4-level Chennai Spice Meter (Mild → Fiery). */
@Composable
fun ChennaiSpiceMeter(item: MenuItem) {
    val c = colors
    val spice = remember(item.id, item.spiceLevel, item.name) { chennaiSpiceLevel(item) }
    SandosCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = c.nonVeg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(t("spice.meterTitle"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            MicroBadge(t(spice.labelKey), if (spice.level >= 3) c.nonVeg else c.amber, if (spice.level >= 3) c.nonVegTint else c.amberTint)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..4).forEach { idx ->
                val active = idx <= spice.level
                val barColor = when {
                    !active -> c.cardSunken
                    idx <= 1 -> c.veg
                    idx == 2 -> c.amber
                    idx == 3 -> c.accent
                    else -> c.nonVeg
                }
                Box(Modifier.weight(1f).height(7.dp).clip(PillShape).background(barColor))
            }
        }
    }
}

/** #12 Verified customer food photo strip in DishSheet (shown when photos exist). */
@Composable
fun VerifiedPhotosStrip(photos: List<String>, mediaUrl: (String?) -> String?) {
    if (photos.isEmpty()) return
    val c = colors
    var zoomedUrl by remember { mutableStateOf<String?>(null) }

    SandosCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Verified, contentDescription = null, tint = c.veg, modifier = Modifier.size(16.dp))
            Text(t("dish.verifiedPhotos"), style = MaterialTheme.typography.titleSmall)
        }
        LazyRow(contentPadding = PaddingValues(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(photos, key = { it }) { raw ->
                val resolved = mediaUrl(raw)
                DishImage(
                    resolved,
                    t("dish.verifiedPhotos"),
                    Modifier.size(74.dp).clip(RoundedCornerShape(12.dp))
                        .border(1.dp, c.hairline, RoundedCornerShape(12.dp))
                        .clickable { if (resolved != null) zoomedUrl = resolved },
                    shape = RoundedCornerShape(12.dp),
                )
            }
        }
    }

    zoomedUrl?.let { url ->
        Dialog(onDismissRequest = { zoomedUrl = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).clickable { zoomedUrl = null }) {
                DishImage(url, t("dish.verifiedPhotos"), Modifier.fillMaxWidth().height(380.dp).align(Alignment.Center))
                Box(
                    Modifier.align(Alignment.TopEnd).padding(20.dp).size(38.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f)).clickable { zoomedUrl = null },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = t("common.close"), tint = Color.White)
                }
            }
        }
    }
}
