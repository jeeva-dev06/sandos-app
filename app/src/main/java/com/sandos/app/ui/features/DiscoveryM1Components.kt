package com.sandos.app.ui.features

import android.net.Uri
import android.widget.VideoView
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sandos.app.data.Catalog
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Store
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.features.CravingMood
import com.sandos.app.domain.features.expressEtaMinutes
import com.sandos.app.domain.features.truePriceAmount
import com.sandos.app.domain.rupees
import com.sandos.app.domain.unitPrice
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.components.Chip
import com.sandos.app.ui.components.DishImage
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PrimaryButton
import com.sandos.app.ui.components.VegMark
import com.sandos.app.ui.components.softShadow
import com.sandos.app.ui.screens.displayDescription
import com.sandos.app.ui.screens.displayName
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t

/** #1 "Ready in 10 Mins" Express Strip (Bolt Killer). */
@Composable
fun ExpressReadyStrip(
    app: AppModel,
    items: List<MenuItem>,
    store: Store?,
    catalog: Catalog?,
    truePriceMode: Boolean,
    onOpenDish: (MenuItem) -> Unit,
) {
    if (items.isEmpty()) return
    val c = colors
    Column(Modifier.padding(top = 10.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconBadge(Icons.Rounded.Bolt, tint = c.accent, background = c.accentTint, size = 28.dp, iconSize = 16.dp)
            Column(Modifier.weight(1f)) {
                Text(t("express.title"), style = MaterialTheme.typography.titleMedium)
                Text(t("express.sub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items.take(8), key = { "express-${it.id}" }) { item ->
                val eta = expressEtaMinutes(item, store, catalog)
                val shownPrice = truePriceAmount(effectivePrice(item), truePriceMode)
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.width(156.dp).softShadow(2.dp, shape).clip(shape).background(c.card)
                        .border(1.dp, c.hairline, shape).clickable { onOpenDish(item) }.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(92.dp)) {
                        DishImage(app.mediaUrl(item.imageUrl), item.name, Modifier.fillMaxSize(), shape = RoundedCornerShape(12.dp))
                        Box(Modifier.align(Alignment.TopStart).padding(6.dp)) {
                            MicroBadge(
                                t("express.etaBadge", "n" to eta),
                                c.onAccent,
                                c.accent,
                                Icons.Rounded.Bolt,
                            )
                        }
                        Box(Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                            VegMark(item.isVeg, 12.dp)
                        }
                    }
                    Text(displayName(item), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(rupees(shownPrice), style = numeric(13, FontWeight.ExtraBold), modifier = Modifier.weight(1f))
                        Box(
                            Modifier.height(26.dp).clip(PillShape).background(c.accentTint)
                                .clickable {
                                    if (item.modifierGroups.isNotEmpty()) {
                                        onOpenDish(item)
                                    } else {
                                        app.addToCart(
                                            CartLine(
                                                menuItemId = item.id,
                                                name = item.name,
                                                isVeg = item.isVeg,
                                                unitPrice = unitPrice(item, emptyList()),
                                            ),
                                        )
                                    }
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(t("menu.add"), style = MaterialTheme.typography.labelSmall, color = c.accent)
                        }
                    }
                }
            }
        }
    }
}

/** #4 Craving & Mood Picker ("What's Your Vibe?"). */
@Composable
fun MoodPickerStrip(selected: CravingMood?, onToggle: (CravingMood) -> Unit) {
    val c = colors
    Column(Modifier.padding(top = 6.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t("mood.title"), style = MaterialTheme.typography.labelLarge, color = c.inkMuted, modifier = Modifier.padding(horizontal = 16.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CravingMood.entries, key = { it.name }) { mood ->
                val (icon, tint) = when (mood) {
                    CravingMood.SPICY_FIERY -> Icons.Rounded.LocalFireDepartment to c.nonVeg
                    CravingMood.HIGH_PROTEIN -> Icons.Rounded.FitnessCenter to c.veg
                    CravingMood.RAINY_COMFORT -> Icons.Rounded.Umbrella to c.amber
                    CravingMood.UNDER_250_FILLING -> Icons.Rounded.Savings to c.accent
                }
                Chip(t(mood.labelKey), selected == mood, { onToggle(mood) }, icon = icon, iconTint = tint, height = 34.dp)
            }
        }
    }
}

/** #5 Interactive Dish Stories / Short Sizzle Clips modal. */
@Composable
fun DishStoryModal(app: AppModel, item: MenuItem, truePriceMode: Boolean, onAddAndClose: () -> Unit, onDismiss: () -> Unit) {
    val c = colors
    val kenBurns by rememberInfiniteTransition(label = "sizzle").animateFloat(
        initialValue = 1.0f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(4500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "kenBurns",
    )
    val panX by rememberInfiniteTransition(label = "sizzlePan").animateFloat(
        initialValue = -14f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(tween(5200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "panX",
    )
    val videoFullUrl = item.videoUrl?.takeIf { it.isNotBlank() }?.let { app.mediaUrl(it) }
    val shownPrice = truePriceAmount(effectivePrice(item), truePriceMode)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0D0C0B))) {
            if (videoFullUrl != null) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse(videoFullUrl))
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                mp.setVolume(0f, 0f)
                                start()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DishImage(
                    app.mediaUrl(item.imageUrl),
                    item.name,
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = kenBurns
                        scaleY = kenBurns
                        translationX = panX
                    },
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.55f),
                        0.35f to Color.Transparent,
                        0.65f to Color.Black.copy(alpha = 0.35f),
                        1f to Color.Black.copy(alpha = 0.88f),
                    ),
                ),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MicroBadge(t("story.tapPreview"), Color.White, c.accent, Icons.Rounded.PlayArrow)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = t("story.close"), tint = Color.White)
                }
            }
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VegMark(item.isVeg, 16.dp)
                    item.caloriesKcal?.let { MicroBadge("$it kcal", Color.White, Color.White.copy(alpha = 0.16f)) }
                    item.proteinG?.takeIf { it > 0 }?.let { MicroBadge(t("dish.proteinBadge", "g" to it.toInt()), Color.White, Color.White.copy(alpha = 0.16f)) }
                }
                Text(displayName(item), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                val desc = displayDescription(item)
                if (desc.isNotBlank()) {
                    Text(desc, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 3)
                }
                PrimaryButton(
                    t("menu.addToCart", "price" to rupees(shownPrice)),
                    onClick = onAddAndClose,
                    enabled = item.isAvailable,
                )
            }
        }
    }
}

/** #14 Honest Rain & Peak-Rush Transparency Banner (₹0 Surge Promise). */
@Composable
fun RushHonestyBanner(etaMins: Int, modifier: Modifier = Modifier) {
    val c = colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(c.amberTint).border(1.dp, c.amber.copy(alpha = 0.35f), shape).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBadge(Icons.Rounded.Verified, tint = c.amber, background = c.card, size = 36.dp, iconSize = 20.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(t("surge.title"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = c.amber)
            Text(t("surge.body", "eta" to etaMins), style = MaterialTheme.typography.bodySmall, color = c.ink)
        }
    }
}
