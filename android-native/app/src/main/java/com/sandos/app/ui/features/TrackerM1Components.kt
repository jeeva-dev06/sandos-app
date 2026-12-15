package com.sandos.app.ui.features

import com.sandos.app.BrandConfig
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.sandos.app.domain.features.MAP_ATTRIBUTION_URL
import com.sandos.app.domain.features.MapPoint
import com.sandos.app.domain.features.RiderMapPhase
import com.sandos.app.domain.features.fitViewport
import com.sandos.app.domain.features.riderMapPhase
import com.sandos.app.domain.features.riderProgressFraction
import com.sandos.app.domain.features.tileDisplayPx
import coil.compose.AsyncImagePainter
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.sandos.app.ui.theme.LocalBasementLite
import com.sandos.app.BuildConfig
import com.sandos.app.data.Address
import com.sandos.app.data.Order
import com.sandos.app.data.Store
import com.sandos.app.domain.ServerUrl
import com.sandos.app.domain.features.customerDropPoint
import com.sandos.app.domain.features.freshnessLedger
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
import kotlin.math.roundToInt

/**
 * Inverts the light OpenStreetMap tile into a cool obsidian base (#090A0D family). Used in dark mode only;
 * light mode shows the tiles exactly as OpenStreetMap draws them.
 */
private val DarkTileMatrix = ColorMatrix(
    floatArrayOf(
        -0.239f, -0.470f, -0.091f, 0f, 216f,
        -0.239f, -0.470f, -0.091f, 0f, 218f,
        -0.239f, -0.470f, -0.091f, 0f, 226f,
        0f, 0f, 0f, 1f, 0f,
    ),
)

/** Places each child at an exact pixel offset and size, so neighbouring tiles meet without seams. */
@Composable
private fun PixelGrid(positions: List<IntOffset>, sizePx: Int, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints.fixed(sizePx, sizePx)) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { i, p -> positions.getOrNull(i)?.let { p.place(it.x, it.y) } }
        }
    }
}

/**
 * #3 Live Rider Map: a pixel-exact multi-tile OpenStreetMap grid (policy-compliant loader, cached, attributed)
 * with the kitchen, the drop pin, the route and, once the order is out for delivery, the animated rider.
 */
@Composable
fun LiveRiderMiniMapCard(
    order: Order,
    store: Store?,
    addresses: List<Address>,
    lowBandwidth: Boolean = false,
) {
    val c = colors
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val branch = remember(store) { storeAnchorPoint(store) }
    val customer = remember(order.id, order.deliveryAddress, addresses, branch) {
        customerDropPoint(order, addresses, branch)
    }
    val phase = riderMapPhase(order)
    val live = order.riderLocation?.let { MapPoint(it.lat, it.lng) }
    val rider = live ?: run {
        val f = riderProgressFraction(order).toDouble()
        MapPoint(branch.lat + (customer.lat - branch.lat) * f, branch.lng + (customer.lng - branch.lng) * f)
    }

    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val mapBg = if (c.isDark) c.cardSunken else Color(0xFFEDEAE4)
    val gridLine = if (c.isDark) c.hairline else Color(0xFFDAD4C8)
    val failed = remember { mutableStateMapOf<String, Boolean>() }
    val loaded = remember { mutableStateMapOf<String, Boolean>() }

    SandosCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Map, size = 34.dp, iconSize = 18.dp)
            Spacer(Modifier.width(10.dp))
            Text(t("map.title"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            val (tint, tintBg) = when (phase) {
                RiderMapPhase.LIVE_GPS, RiderMapPhase.DELIVERED -> c.veg to c.vegTint
                RiderMapPhase.ROUTE_ACTIVE -> c.accent to c.accentTint
                RiderMapPhase.KITCHEN_PREPPING, RiderMapPhase.AWAITING_RIDER -> c.amber to c.amberTint
            }
            val slot = if (com.sandos.app.domain.features.isUpcoming(order)) com.sandos.app.domain.features.scheduledSlotLabel(order) else null
            MicroBadge(if (slot != null) t("map.scheduled", "time" to slot) else t(phase.labelKey), tint, tintBg)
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
            val wPx = constraints.maxWidth.coerceAtLeast(1)
            val hPx = constraints.maxHeight.coerceAtLeast(1)
            val tilePx = remember(density) { tileDisplayPx(density).roundToInt() }
            val framed = if (live != null) listOf(branch, customer, live) else listOf(branch, customer)
            val viewport = remember(framed, wPx, hPx, tilePx) {
                fitViewport(framed, wPx.toDouble(), hPx.toDouble(), tileSize = tilePx.toDouble())
            }
            val tiles = remember(viewport) { viewport.tiles() }
            fun screen(p: MapPoint): Offset = viewport.project(p).let { (x, y) -> Offset(x.toFloat(), y.toFloat()) }
            val branchPx = screen(branch)
            val customerPx = screen(customer)
            val riderTarget = screen(rider)
            val riderX by animateFloatAsState(riderTarget.x, spring(stiffness = 220f), label = "riderX")
            val riderY by animateFloatAsState(riderTarget.y, spring(stiffness = 220f), label = "riderY")
            val showTiles = !lowBandwidth && !LocalBasementLite.current

            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = pan.x
                    translationY = pan.y
                },
            ) {
                // Branded placeholder: what shows under a tile that is still loading or could not be fetched.
                Canvas(Modifier.fillMaxSize()) {
                    val step = 28.dp.toPx()
                    var x = step
                    while (x < size.width) {
                        drawLine(gridLine, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        x += step
                    }
                    var y = step
                    while (y < size.height) {
                        drawLine(gridLine, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += step
                    }
                }

                if (showTiles) {
                    val loader = remember(context) { MapTileLoader.get(context) }
                    val positions = remember(tiles) { tiles.map { IntOffset(it.left.roundToInt(), it.top.roundToInt()) } }
                    PixelGrid(positions, tilePx) {
                        tiles.forEach { placed ->
                            val key = placed.tile.cacheKey
                            AsyncImage(
                                model = remember(key) { MapTileLoader.request(context, placed.tile) },
                                imageLoader = loader,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                filterQuality = FilterQuality.High,
                                colorFilter = if (c.isDark) ColorFilter.colorMatrix(DarkTileMatrix) else null,
                                onState = { state ->
                                    when (state) {
                                        is AsyncImagePainter.State.Error -> { failed[key] = true; loaded.remove(key) }
                                        is AsyncImagePainter.State.Success -> { loaded[key] = true; failed.remove(key) }
                                        else -> Unit
                                    }
                                },
                            )
                        }
                    }
                }

                val routeAlpha = if (phase.showRider) 0.8f else 0.35f
                Canvas(Modifier.fillMaxSize()) {
                    val ctrl = Offset((branchPx.x + customerPx.x) / 2f, minOf(branchPx.y, customerPx.y) - size.height * 0.14f)
                    val route = Path().apply {
                        moveTo(branchPx.x, branchPx.y)
                        quadraticTo(ctrl.x, ctrl.y, customerPx.x, customerPx.y)
                    }
                    drawPath(
                        route,
                        color = c.accent.copy(alpha = routeAlpha),
                        style = Stroke(
                            width = if (phase.showRider) 5f else 4f,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                        ),
                    )
                }

                MapPin(branchPx, 28.dp, c.card, c.ink) {
                    Icon(Icons.Rounded.Storefront, contentDescription = t("map.branch"), tint = c.ink, modifier = Modifier.size(16.dp))
                }
                MapPin(customerPx, 28.dp, c.veg, Color.White) {
                    Icon(Icons.Rounded.Home, contentDescription = t("map.you"), tint = Color.White, modifier = Modifier.size(16.dp))
                }
                // Only a rider who is really on the way gets a marker; before dispatch it would sit on the kitchen pin.
                if (phase.showRider) {
                    MapPin(Offset(riderX, riderY), 36.dp, c.accent, Color.White) {
                        Icon(Icons.Rounded.TwoWheeler, contentDescription = t("tracker.rider"), tint = c.onAccent, modifier = Modifier.size(20.dp))
                    }
                }
            }

            if (showTiles && failed.isNotEmpty() && loaded.isEmpty()) {
                Row(
                    Modifier.align(Alignment.TopStart).padding(8.dp).clip(PillShape).background(c.card.copy(alpha = 0.92f))
                        .border(1.dp, c.hairline, PillShape).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = c.inkMuted, modifier = Modifier.size(12.dp))
                    Text(t("map.offline"), style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                }
            }

            if (zoom > 1.05f || pan != Offset.Zero) {
                Row(
                    Modifier.align(Alignment.BottomStart).padding(8.dp).clip(PillShape).background(c.card)
                        .border(1.dp, c.hairline, PillShape).clickable { zoom = 1f; pan = Offset.Zero }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                    Text(t("map.recenter"), style = MaterialTheme.typography.labelSmall, color = c.accent)
                }
            }

            if (showTiles) {
                val a11y = t("map.attributionA11y")
                Text(
                    t("map.attribution"),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    color = c.inkMuted,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(PillShape)
                        .background(c.card.copy(alpha = 0.88f))
                        .clickable { context.launchSafely(Intent(Intent.ACTION_VIEW, Uri.parse(MAP_ATTRIBUTION_URL))) }
                        .semantics { contentDescription = a11y }
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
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

/** A round map pin centred on [center] (pixels). */
@Composable
private fun MapPin(center: Offset, size: androidx.compose.ui.unit.Dp, fill: Color, ring: Color, content: @Composable () -> Unit) {
    val half = with(LocalDensity.current) { (size / 2).roundToPx() }
    Box(
        Modifier.offset { IntOffset(center.x.roundToInt() - half, center.y.roundToInt() - half) }
            .size(size).clip(CircleShape).background(fill).border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) { content() }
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
    val ta = language == "ta"
    val pinPart = order.deliveryPin?.let { if (ta) " | டெலிவரி PIN: $it" else " | Delivery PIN: $it" }.orEmpty()
    val etaPart = order.etaMins?.let { if (ta) " (~$it நிமிடம்)" else " (~$it mins)" }.orEmpty()
    val msg = if (ta) {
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
    val wa = Intent(Intent.ACTION_VIEW, Uri.parse("${BrandConfig.WHATSAPP_SHARE_BASE}?text=${Uri.encode(message)}"))
    try {
        context.startActivity(wa.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        context.shareText(message)
    }
}
