package com.sandos.app.ui.features

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.Circle
import com.sandos.app.domain.features.CameraFollow
import com.sandos.app.domain.features.REFRAME_AFTER_METRES
import com.sandos.app.domain.features.RIDER_GLIDE_MS
import com.sandos.app.domain.features.SIMULATED_FIX_EVERY_MS
import com.sandos.app.domain.features.cameraTargets
import com.sandos.app.domain.features.easeInOut
import com.sandos.app.domain.features.etaPill
import com.sandos.app.domain.features.glideFrame
import com.sandos.app.domain.features.glidePath
import com.sandos.app.domain.features.lerpBearing
import com.sandos.app.domain.features.metresBetween
import com.sandos.app.domain.features.radarRing
import com.sandos.app.domain.features.roadBearingAt
import com.sandos.app.domain.features.samePlace
import com.sandos.app.domain.features.simulatedRiderPoint
import com.sandos.app.domain.features.splitRoute
import com.sandos.app.ui.components.PulseDot
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import com.sandos.app.BuildConfig
import com.sandos.app.R
import com.sandos.app.data.Address
import com.sandos.app.data.Order
import com.sandos.app.data.SandosApi
import com.sandos.app.data.Store
import com.sandos.app.data.features.MapsRoute
import com.sandos.app.domain.features.GeoBounds
import com.sandos.app.domain.features.MapPoint
import com.sandos.app.domain.features.RiderMapPhase
import com.sandos.app.domain.features.boundsOf
import com.sandos.app.domain.features.customerDropPoint
import com.sandos.app.domain.features.isRoadRoute
import com.sandos.app.domain.features.pointAlong
import com.sandos.app.domain.features.riderMapPhase
import com.sandos.app.domain.features.riderProgressFraction
import com.sandos.app.domain.features.routeBody
import com.sandos.app.domain.features.routeCacheKey
import com.sandos.app.domain.features.routeLine
import com.sandos.app.domain.features.storeAnchorPoint
import com.sandos.app.domain.features.MapsEngine
import com.sandos.app.domain.features.mapsEngineFor
import com.sandos.app.ui.components.MicroBadge
import com.sandos.app.ui.theme.LocalBasementLite
import com.sandos.app.ui.theme.colors
import com.sandos.app.ui.theme.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Kitchen pin: Ember. */
val PIN_EMBER = Color(0xFFFF5722)

/** Drop pin: Emerald. */
val PIN_EMERALD = Color(0xFF22C55E)

fun MapPoint.toLatLng() = LatLng(lat, lng)

fun LatLng.toMapPoint() = MapPoint(latitude, longitude)

fun GeoBounds.toLatLngBounds() = LatLngBounds(LatLng(south, west), LatLng(north, east))

/** The Maps key the tracker uses; tests provide "" to always render the OpenStreetMap card. */
val LocalMapsApiKey = androidx.compose.runtime.staticCompositionLocalOf { BuildConfig.GOOGLE_MAPS_API_KEY }

/**
 * The tracker's map: the native Google map when this build has a Maps key, otherwise the policy-compliant
 * OpenStreetMap preview. Both show the same pre-dispatch states and draw the rider only once it is out.
 */
@Composable
fun TrackerMapCard(
    api: SandosApi,
    order: Order,
    store: Store?,
    addresses: List<Address>,
    lowBandwidth: Boolean = false,
    simulateRider: Boolean = false,
) {
    if (mapsEngineFor(LocalMapsApiKey.current, lowBandwidth || LocalBasementLite.current) == MapsEngine.GOOGLE) {
        GoogleLiveMapCard(api, order, store, addresses, simulateRider)
    } else {
        LiveRiderMiniMapCard(order, store, addresses, lowBandwidth)
    }
}

/** The map's look: Warm Obsidian at night, daylight otherwise. */
@Composable
fun rememberMapStyle(dark: Boolean): MapStyleOptions? {
    val context = LocalContext.current
    return remember(dark) {
        runCatching { MapStyleOptions.loadRawResourceStyle(context, if (dark) R.raw.map_style_obsidian else R.raw.map_style_daylight) }.getOrNull()
    }
}

/** Fits the camera to [bounds] with [paddingPx]; quietly skipped while the map has no size yet. */
suspend fun CameraPositionState.fitTo(bounds: GeoBounds?, paddingPx: Int, durationMs: Int = 700) {
    val b = bounds ?: return
    try {
        animate(CameraUpdateFactory.newLatLngBounds(b.toLatLngBounds(), paddingPx), durationMs)
    } catch (e: CancellationException) {
        throw e
    } catch (_: IllegalStateException) {
        move(CameraUpdateFactory.newLatLngZoom(b.center.toLatLng(), 14f))
    }
}

@Composable
private fun PinBubble(fill: Color, icon: ImageVector, size: Int = 34) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Color.White).padding(3.dp).clip(CircleShape).background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size((size * 0.5f).dp))
    }
}

/**
 * v3.4.0 hero live map (Zepto / Swiggy style): a tall rounded map with an Expand / Collapse toggle, a floating
 * ETA pill with a pulsing LIVE dot, the road split at the rider (covered trail dimmed, the road ahead bright),
 * a flat scooter that glides between fixes and turns with the road, radar halos on the drop and the rider, and
 * a camera that follows the ride until the customer drags or zooms (then waits for Recenter).
 */
@Composable
fun GoogleLiveMapCard(api: SandosApi, order: Order, store: Store?, addresses: List<Address>, simulateRider: Boolean = false) {
    val c = colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val branch = remember(store) { storeAnchorPoint(store) }
    val drop = remember(order.id, order.deliveryAddress, addresses, branch) { customerDropPoint(order, addresses, branch) }
    val realPhase = riderMapPhase(order)

    // The road from the kitchen to the door, from the server's cached map proxy; a straight line when it fails.
    val routeKey = routeCacheKey(branch, drop)
    var route by remember(routeKey) { mutableStateOf<MapsRoute?>(null) }
    LaunchedEffect(routeKey) { route = fetchRoute(api, branch, drop) }
    val line = remember(route, branch, drop) { routeLine(route, branch, drop) }

    // Preview (hidden server dialog, default Off): a demo rider rides the fetched road on this phone only.
    val simulating = simulateRider && realPhase != RiderMapPhase.DELIVERED
    var simFix by remember(simulating, line) { mutableStateOf<MapPoint?>(null) }
    if (simulating) {
        LaunchedEffect(line) {
            val started = System.currentTimeMillis()
            while (true) {
                simFix = simulatedRiderPoint(line, System.currentTimeMillis() - started)
                kotlinx.coroutines.delay(SIMULATED_FIX_EVERY_MS)
            }
        }
    }
    val phase = if (simulating) RiderMapPhase.LIVE_GPS else realPhase
    val live = if (simulating) simFix else order.riderLocation?.let { MapPoint(it.lat, it.lng) }
    val riderTarget: MapPoint? = when {
        !phase.showRider -> null
        live != null -> live
        else -> pointAlong(line, riderProgressFraction(order))
    }

    // The scooter: one marker state for the whole ride; each fix glides it along the road over ~1.8 s.
    val riderState = rememberMarkerState(key = "rider-${order.id}", position = (riderTarget ?: branch).toLatLng())
    var shown by remember(order.id) { mutableStateOf(riderTarget) }
    var heading by remember(order.id) { mutableStateOf(riderTarget?.let { roadBearingAt(line, it) } ?: 0.0) }
    LaunchedEffect(riderTarget, line) {
        val target = riderTarget ?: return@LaunchedEffect
        val from = shown
        if (from == null) {
            shown = target
            riderState.position = target.toLatLng()
            roadBearingAt(line, target)?.let { heading = it }
            return@LaunchedEffect
        }
        if (samePlace(from, target)) return@LaunchedEffect
        val path = glidePath(line, from, target)
        val startHeading = heading
        val progress = Animatable(0f)
        progress.animateTo(1f, tween(RIDER_GLIDE_MS, easing = LinearEasing)) {
            val frame = glideFrame(path, easeInOut(value.toDouble())) ?: return@animateTo
            riderState.position = frame.point.toLatLng()
            shown = frame.point
            frame.bearing?.let { heading = lerpBearing(heading, it, 0.25) }
        }
        shown = target
        riderState.position = target.toLatLng()
        if (heading == startHeading) roadBearingAt(line, target)?.let { heading = lerpBearing(heading, it, 1.0) }
    }

    val riderNow = if (phase.showRider) shown ?: riderTarget else null
    val split = remember(line, riderNow) { riderNow?.let { splitRoute(line, it) } }
    val upcomingSlot = if (com.sandos.app.domain.features.isUpcoming(order)) com.sandos.app.domain.features.scheduledSlotLabel(order) else null
    val pill = etaPill(phase, split?.remainingMetres, order.etaMins, upcomingSlot)

    // Camera: follow the ride until the customer moves the map; Recenter hands it back.
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(branch.toLatLng(), 13f) }
    val follow = remember(order.id) { CameraFollow() }
    var following by remember(order.id) { mutableStateOf(true) }
    var loaded by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val padding = with(density) { 56.dp.roundToPx() }
    LaunchedEffect(camera.isMoving) {
        if (camera.isMoving && camera.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE) {
            follow.onUserGesture()
            following = false
        }
    }
    var framedAt by remember(order.id) { mutableStateOf<MapPoint?>(null) }
    var framedStage by remember(order.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(loaded, following, riderTarget, line, expanded, pill.key) {
        if (!loaded || !follow.following) return@LaunchedEffect
        val anchor = riderTarget
        val moved = anchor == null || framedAt == null || metresBetween(anchor, framedAt!!) > REFRAME_AFTER_METRES
        if (!moved && framedStage == pill.key) return@LaunchedEffect
        framedAt = anchor
        framedStage = pill.key
        camera.fitTo(boundsOf(cameraTargets(branch, drop, line, riderTarget)), padding, durationMs = 900)
    }
    val recenter = {
        follow.onRecenter()
        following = true
        framedAt = null
        scope.launch { camera.fitTo(boundsOf(cameraTargets(branch, drop, line, riderTarget)), padding) }
        Unit
    }

    // Radar halos: an expanding emerald ring on the drop, a softer one around the moving rider.
    val pulse = rememberInfiniteTransition(label = "radar")
    val dropRing by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1_800, easing = LinearEasing), RepeatMode.Restart), label = "drop")
    val riderRing by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1_400, easing = LinearEasing), RepeatMode.Restart), label = "rider")

    val screenH = LocalConfiguration.current.screenHeightDp
    val heroHeight by animateDpAsState(if (expanded) (screenH * 0.72f).dp else 320.dp, tween(320), label = "hero")
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier.fillMaxWidth().height(heroHeight).clip(shape).border(1.dp, c.hairline, shape).background(c.cardSunken)
            .testTag("live-hero-map"),
    ) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = camera,
            properties = MapProperties(mapStyleOptions = rememberMapStyle(c.isDark), isBuildingEnabled = false, isIndoorEnabled = false),
            uiSettings = MapUiSettings(
                compassEnabled = false, mapToolbarEnabled = false, myLocationButtonEnabled = false,
                rotationGesturesEnabled = false, tiltGesturesEnabled = false, zoomControlsEnabled = false,
                indoorLevelPickerEnabled = false,
            ),
            onMapLoaded = { loaded = true },
        ) {
            val width = with(density) { 6.dp.toPx() }
            if (split != null) {
                // Behind the rider: a quiet trail. Ahead: the bright road that shrinks as they ride.
                Polyline(
                    points = split.covered.map { it.toLatLng() }, color = c.inkMuted.copy(alpha = 0.45f), width = width * 0.8f,
                    jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap(), zIndex = 1f,
                )
                Polyline(
                    points = split.remaining.map { it.toLatLng() }, color = PIN_EMBER, width = width,
                    jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap(), zIndex = 2f,
                )
            } else {
                // Before dispatch the line is only the planned way; dashed and faint says so.
                Polyline(
                    points = line.map { it.toLatLng() }, color = PIN_EMBER.copy(alpha = 0.45f), width = width * 0.7f,
                    jointType = JointType.ROUND, startCap = RoundCap(), endCap = RoundCap(),
                    pattern = listOf(Dash(with(density) { 10.dp.toPx() }), Gap(with(density) { 6.dp.toPx() })),
                )
            }
            val (dropR, dropA) = radarRing(dropRing.toDouble(), 140.0)
            Circle(center = drop.toLatLng(), radius = dropR, fillColor = PIN_EMERALD.copy(alpha = dropA.toFloat()), strokeColor = PIN_EMERALD.copy(alpha = (dropA * 1.4).toFloat().coerceAtMost(1f)), strokeWidth = 2f, zIndex = 0f)
            MarkerComposable(keys = arrayOf("kitchen"), state = rememberMarkerState(key = "k$branch", position = branch.toLatLng()), title = t("map.kitchen"), anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f)) {
                PinBubble(PIN_EMBER, Icons.Rounded.Restaurant)
            }
            MarkerComposable(keys = arrayOf("drop"), state = rememberMarkerState(key = "d$drop", position = drop.toLatLng()), title = t("map.drop"), anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f), zIndex = 3f) {
                PinBubble(PIN_EMERALD, Icons.Rounded.Home)
            }
            if (riderNow != null) {
                val (haloR, haloA) = radarRing(riderRing.toDouble(), 60.0)
                Circle(center = riderState.position, radius = 18.0 + haloR, fillColor = PIN_EMERALD.copy(alpha = (haloA * 0.6).toFloat()), strokeWidth = 0f, zIndex = 3f)
                // Flat, so it lies on the road and turns with it; the bitmap is drawn once, only rotation moves.
                MarkerComposable(
                    keys = arrayOf("rider"), state = riderState, title = t("map.rider"),
                    anchor = androidx.compose.ui.geometry.Offset(0.5f, 0.5f), flat = true, rotation = heading.toFloat(), zIndex = 4f,
                ) { ScooterBubble() }
            }
        }

        // Live ETA pill, top-left.
        Row(
            Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(50)).background(c.card.copy(alpha = 0.95f))
                .border(1.dp, c.hairline, RoundedCornerShape(50)).padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
                .testTag("live-eta-pill"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pill.live) {
                PulseDot(PIN_EMERALD, 7.dp)
                Text(t("live.badge"), style = MaterialTheme.typography.labelSmall, color = PIN_EMERALD, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(6.dp))
            } else {
                Spacer(Modifier.width(8.dp))
            }
            Text(t(pill.key, *pill.args.toTypedArray()), style = MaterialTheme.typography.labelMedium, color = c.ink, fontWeight = FontWeight.SemiBold)
        }
        if (simulating) {
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) { MicroBadge(t("live.simulated"), c.amber, c.amberTint) }
        }

        // Recenter + Expand, bottom-right.
        Row(Modifier.align(Alignment.BottomEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MapControl(Icons.Rounded.MyLocation, t("map.recenter"), highlighted = !following, tag = "live-recenter", onClick = recenter)
            MapControl(
                if (expanded) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                t(if (expanded) "live.collapse" else "live.expand"), tag = "live-expand",
            ) { expanded = !expanded }
        }
        if (!following) {
            Text(
                t("live.followPaused"), style = MaterialTheme.typography.labelSmall, color = c.inkMuted,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(50))
                    .background(c.card.copy(alpha = 0.9f)).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
    val road = isRoadRoute(route)
    val km = route?.distanceMeters?.takeIf { road && it > 0 }?.let { "%.1f".format(java.util.Locale.ROOT, it / 1000.0) }
    Text(
        if (km != null) t("map.roadRoute", "km" to km) else t("map.straightRoute"),
        style = MaterialTheme.typography.labelSmall,
        color = c.inkMuted,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun MapControl(icon: ImageVector, label: String, highlighted: Boolean = false, tag: String, onClick: () -> Unit) {
    val c = colors
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (highlighted) c.accent else c.card.copy(alpha = 0.95f))
            .border(1.dp, c.hairline, RoundedCornerShape(50)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (highlighted) Color.White else c.accent, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (highlighted) Color.White else c.ink)
    }
}

/** The scooter, drawn nose-up so the marker's rotation is the heading (0° = north). */
@Composable
private fun ScooterBubble() {
    Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Navigation, contentDescription = null, tint = PIN_EMBER, modifier = Modifier.size(16.dp).align(Alignment.TopCenter))
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(Color.White).padding(3.dp).clip(CircleShape).background(Color(0xFF1F2430)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.TwoWheeler, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp).rotate(-90f))
        }
    }
}

/** The server's road route, or null (drawn as a straight line) when it cannot be had. */
suspend fun fetchRoute(api: SandosApi, origin: MapPoint, destination: MapPoint): MapsRoute? {
    val body = routeBody(origin, destination) ?: return null
    return try {
        api.mapsRoute(body)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
