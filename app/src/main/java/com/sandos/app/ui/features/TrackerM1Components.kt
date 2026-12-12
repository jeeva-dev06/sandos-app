package com.sandos.app.ui.features

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.sandos.app.BuildConfig
import com.sandos.app.data.Address
import com.sandos.app.data.Order
import com.sandos.app.data.Store
import com.sandos.app.domain.ServerUrl
import com.sandos.app.domain.features.customerDropPoint
import com.sandos.app.domain.features.freshnessLedger
import com.sandos.app.domain.features.projectMiniMap
import com.sandos.app.domain.features.storeAnchorPoint
import com.sandos.app.ui.AppModel
import com.sandos.app.ui.components.HairlineDivider
import com.sandos.app.ui.components.IconBadge
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.components.PillShape
import com.sandos.app.ui.components.PulseDot
import com.sandos.app.ui.components.SandosCard
import com.sandos.app.ui.components.SecondaryButton
import com.sandos.app.ui.components.SectionTitle
import com.sandos.app.ui.components.TextAction
import com.sandos.app.ui.launchSafely
import com.sandos.app.ui.openMap
import com.sandos.app.ui.shareText
import com.sandos.app.ui.theme.LocalLanguage
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.numeric
import com.sandos.app.ui.theme.t
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

private fun osmTileUrl(lat: Double, lng: Double, zoom: Int = 14): String {
    val n = 1 shl zoom
    val x = (((lng + 180.0) / 360.0) * n).toInt().coerceIn(0, n - 1)
    val rad = lat * PI / 180.0
    val y = ((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
    return "https://tile.openstreetmap.org/$zoom/$x/$y.png"
}

/** #3 In-App Live Rider Mini-Map with native OSM tile + vector route canvas and animated rider marker. */
@Composable
fun LiveRiderMiniMapCard(
    order: Order,
    store: Store?,
    addresses: List<Address>,
    lowBandwidth: Boolean = false,
) {
    val c = colors
    val context = LocalContext.current
    val branch = remember(store) { storeAnchorPoint(store) }
    val customer = remember(order.id, order.deliveryAddress, addresses, branch) {
        customerDropPoint(order, addresses, branch)
    }
    val frame = remember(branch, customer, order.riderLocation, order.status, order.progressPercent) {
        projectMiniMap(branch, customer, order)
    }
    val animRiderX by animateFloatAsState(frame.riderX, spring(stiffness = 220f), label = "riderX")
    val animRiderY by animateFloatAsState(frame.riderY, spring(stiffness = 220f), label = "riderY")

    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    val centerLat = (branch.lat + customer.lat) / 2.0
    val centerLng = (branch.lng + customer.lng) / 2.0
    val mapBg = if (c.isDark) Color(0xFF171A1F) else Color(0xFFEDEAE4)
    val roadMinor = if (c.isDark) Color(0xFF282D36) else Color(0xFFDAD4C8)
    val roadMajor = if (c.isDark) Color(0xFF363D49) else Color(0xFFFFFFFF)

    SandosCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Map, size = 34.dp, iconSize = 18.dp)
            Spacer(Modifier.width(10.dp))
            Text(t("map.title"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MicroBadge(
                t(if (frame.liveGpsActive) "map.liveGps" else "map.estimatedRoute"),
                if (frame.liveGpsActive) c.veg else c.amber,
                if (frame.liveGpsActive) c.vegTint else c.amberTint,
            )
        }

        BoxWithConstraints(
            Modifier.fillMaxWidth().height(188.dp).clip(RoundedCornerShape(14.dp))
                .background(mapBg).border(1.dp, c.hairline, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, drag, z, _ ->
                        zoom = (zoom * z).coerceIn(1f, 2.2f)
                        pan = if (zoom <= 1.02f) Offset.Zero else Offset(
                            (pan.x + drag.x).coerceIn(-160f, 160f),
                            (pan.y + drag.y).coerceIn(-90f, 90f),
                        )
                    }
                },
        ) {
            val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = pan.x
                    translationY = pan.y
                },
            ) {
                if (!lowBandwidth) {
                    AsyncImage(
                        model = osmTileUrl(centerLat, centerLng),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = if (c.isDark) 0.24f else 0.42f,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Canvas(Modifier.fillMaxSize()) {
                    val stepX = size.width / 6f
                    val stepY = size.height / 4f
                    for (i in 1..5) {
                        drawLine(roadMinor, Offset(stepX * i, 0f), Offset(stepX * i, size.height), strokeWidth = 2f)
                    }
                    for (j in 1..3) {
                        drawLine(roadMinor, Offset(0f, stepY * j), Offset(size.width, stepY * j), strokeWidth = 2f)
                    }
                    // Diagonal Chennai arterial road
                    drawLine(roadMajor, Offset(0f, size.height * 0.72f), Offset(size.width, size.height * 0.22f), strokeWidth = 6f)

                    val start = Offset(frame.branchX * size.width, frame.branchY * size.height)
                    val end = Offset(frame.customerX * size.width, frame.customerY * size.height)
                    val ctrl = Offset((start.x + end.x) / 2f, minOf(start.y, end.y) - size.height * 0.16f)
                    val route = Path().apply {
                        moveTo(start.x, start.y)
                        quadraticTo(ctrl.x, ctrl.y, end.x, end.y)
                    }
                    drawPath(
                        route,
                        color = c.accent.copy(alpha = 0.75f),
                        style = Stroke(width = 5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                    )
                }

                // Branch pin
                Box(
                    Modifier.offset {
                        IntOffset((frame.branchX * wPx).roundToInt() - 42, (frame.branchY * hPx).roundToInt() - 42)
                    }.size(28.dp).clip(CircleShape).background(c.card).border(2.dp, c.ink, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Storefront, contentDescription = t("map.branch"), tint = c.ink, modifier = Modifier.size(16.dp))
                }

                // Customer drop pin
                Box(
                    Modifier.offset {
                        IntOffset((frame.customerX * wPx).roundToInt() - 42, (frame.customerY * hPx).roundToInt() - 42)
                    }.size(28.dp).clip(CircleShape).background(c.veg).border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = t("map.you"), tint = Color.White, modifier = Modifier.size(16.dp))
                }

                // Animated SandosRider marker
                Box(
                    Modifier.offset {
                        IntOffset((animRiderX * wPx).roundToInt() - 52, (animRiderY * hPx).roundToInt() - 52)
                    }.size(36.dp).clip(CircleShape).background(c.accent).border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.TwoWheeler, contentDescription = t("tracker.rider"), tint = c.onAccent, modifier = Modifier.size(20.dp))
                }
            }

            if (zoom > 1.05f || pan != Offset.Zero) {
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(PillShape).background(c.card)
                        .border(1.dp, c.hairline, PillShape).clickable { zoom = 1f; pan = Offset.Zero }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                    Text(t("map.recenter"), style = MaterialTheme.typography.labelSmall, color = c.accent)
                }
            }
        }

        val targetLoc = order.riderLocation
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("● ${t("map.branch")}", style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                Text("● ${t("map.you")}", style = MaterialTheme.typography.labelSmall, color = c.veg)
            }
            if (targetLoc != null) {
                TextAction(t("map.openExternal"), { context.openMap(targetLoc.lat, targetLoc.lng) }, icon = Icons.Rounded.Map)
            } else {
                TextAction(t("map.openExternal"), { context.openMap(customer.lat, customer.lng) }, icon = Icons.Rounded.Map)
            }
        }
    }
}

/** #13 Farm-to-Door Freshness Timestamp Ledger on TrackerScreen. */
@Composable
fun FreshnessLedgerCard(order: Order, transitions: Map<String, String>) {
    val c = colors
    val steps = remember(order, transitions) { freshnessLedger(order, transitions) }
    SandosCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Verified, contentDescription = null, tint = c.veg, modifier = Modifier.size(18.dp))
            SectionTitle(t("freshness.title"))
        }
        steps.forEachIndexed { index, step ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    when {
                        step.completed -> Box(Modifier.size(16.dp).clip(CircleShape).background(c.veg), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                        }
                        step.active -> PulseDot(c.accent, 8.dp)
                        else -> Box(Modifier.size(10.dp).border(1.5.dp, c.hairline, CircleShape))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    t(step.labelKey),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (step.completed || step.active) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (step.completed || step.active) c.ink else c.inkMuted,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    step.timeLabel ?: t("freshness.pending"),
                    style = numeric(12, FontWeight.SemiBold),
                    color = if (step.timeLabel != null) c.ink else c.inkMuted,
                )
            }
            if (index < steps.lastIndex) HairlineDivider(start = 30.dp)
        }
    }
}

/** #11 1-tap WhatsApp Live-Tracking Share Card on TrackerScreen. */
@Composable
fun WhatsAppLiveTrackCard(app: AppModel, order: Order) {
    val c = colors
    val context = LocalContext.current
    val language = LocalLanguage.current
    val base = app.prefs.value.serverUrl ?: BuildConfig.DEFAULT_API_URL
    val url = order.shareTrackUrl?.let { ServerUrl.media(base, it) } ?: "$base/orders/${order.id}"
    val pinPart = order.deliveryPin?.let { " | Delivery PIN: $it" }.orEmpty()
    val etaPart = order.etaMins?.let { " (~$it mins)" }.orEmpty()
    val msg = if (language == "ta") {
        "Sandos நேரலை டிராக்கிங் #${order.tokenNumber}$etaPart: $url$pinPart"
    } else {
        "Track your Sandos order #${order.tokenNumber}$etaPart live: $url$pinPart"
    }

    SandosCard(color = c.vegTint.copy(alpha = 0.65f), border = c.veg.copy(alpha = 0.25f), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Rounded.Share, tint = c.veg, background = c.card, size = 36.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text(t("tracker.whatsappTitle"), style = MaterialTheme.typography.titleSmall, color = c.veg)
                Text(t("tracker.whatsappSub"), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
            }
        }
        SecondaryButton(t("tracker.whatsappCta"), { shareToWhatsAppOrChooser(context, msg) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Share)
    }
}

fun shareToWhatsAppOrChooser(context: Context, message: String) {
    val wa = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=${Uri.encode(message)}"))
    try {
        context.startActivity(wa.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        context.shareText(message)
    }
}
