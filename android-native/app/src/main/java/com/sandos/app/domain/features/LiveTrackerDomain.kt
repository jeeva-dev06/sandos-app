package com.sandos.app.domain.features

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * v3.4.0 live tracker: the maths behind the hero map, kept free of Android types so it is unit-tested and
 * mirrored line for line by the iOS app (`src/domain/liveTracker.ts`).
 *
 * What the backend sends: a `RIDER_LOCATION` frame on `/ws/app` ({orderId, lat, lng, at} and, on the v4.4
 * rider route, `etaMins` and the order) the moment a rider phone reports a fix, and the same fix as
 * `order.riderLocation` {lat, lng, updatedAtIst} on GET /orders/{id}, which the tracker polls every ~3 s while
 * the order is OUT_FOR_DELIVERY. Neither carries a heading, so the scooter's bearing comes from the road
 * (or from the previous fix when the rider is off the road).
 */

/* ── Live fixes ───────────────────────────────────────────────────────────── */

/** While an order is OUT_FOR_DELIVERY the tracker re-reads it this often, as the socket's fallback. */
const val RIDER_POLL_MS = 3_000L

/** The fix a bare RIDER_LOCATION frame carries, when it is a real one ((0, 0) is a phone without a fix). */
fun riderFixOf(frame: com.sandos.app.data.LiveFrame): com.sandos.app.data.RiderLocation? {
    val lat = frame.lat ?: return null
    val lng = frame.lng ?: return null
    if (!isRoutable(MapPoint(lat, lng))) return null
    return com.sandos.app.data.RiderLocation(lat, lng, frame.at)
}

/** [order] with the rider moved to [fix] (and the server's fresh ETA, when it sent one); other orders unchanged. */
fun withRiderFix(order: com.sandos.app.data.Order, fix: com.sandos.app.data.RiderLocation, etaMins: Int?): com.sandos.app.data.Order {
    if (order.status.trim().uppercase() != "OUT_FOR_DELIVERY") return order
    return order.copy(riderLocation = fix, etaMins = etaMins?.takeIf { it >= 0 } ?: order.etaMins)
}

/* ── Bearing ──────────────────────────────────────────────────────────────── */

/** Any angle as 0 ≤ d < 360. */
fun normalizeBearing(degrees: Double): Double {
    val d = degrees % 360.0
    return if (d < 0) d + 360.0 else d
}

/** Initial great-circle bearing from [from] to [to], degrees clockwise from north. */
fun bearingBetween(from: MapPoint, to: MapPoint): Double {
    val lat1 = Math.toRadians(from.lat)
    val lat2 = Math.toRadians(to.lat)
    val dLng = Math.toRadians(to.lng - from.lng)
    val y = sin(dLng) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
    return normalizeBearing(Math.toDegrees(atan2(y, x)))
}

/** The signed turn from [from] to [to] the short way round: −180 < delta ≤ 180 (350° → 10° is +20°). */
fun shortestArcDelta(from: Double, to: Double): Double {
    val d = (normalizeBearing(to) - normalizeBearing(from) + 540.0) % 360.0 - 180.0
    return if (d == -180.0) 180.0 else d
}

/** Rotates [fraction] of the way from [from] to [to] along the shorter arc. */
fun lerpBearing(from: Double, to: Double, fraction: Double): Double =
    normalizeBearing(from + shortestArcDelta(from, to) * fraction.coerceIn(0.0, 1.0))

/* ── Road projection & slicing ────────────────────────────────────────────── */

/** A fix this close to the road is drawn on it; further away the rider has left the route (a shortcut, a detour). */
const val SNAP_TO_ROAD_METRES = 40.0

/** Where a point lands on the road: segment [index] (line[index] → line[index + 1]) at [fraction] along it. */
data class RoadProjection(
    val index: Int,
    val fraction: Double,
    val point: MapPoint,
    /** Metres from the start of the road (the kitchen) to [point]. */
    val alongMetres: Double,
    /** Metres from the raw fix to [point]. */
    val offRouteMetres: Double,
) {
    val onRoad: Boolean get() = offRouteMetres <= SNAP_TO_ROAD_METRES
}

private const val EARTH_METRES = 6_371_000.0

/** Local flat-earth offset of [p] from [origin], in metres (x east, y north): exact enough within a city. */
private fun localXY(origin: MapPoint, p: MapPoint): Pair<Double, Double> {
    val x = Math.toRadians(p.lng - origin.lng) * cos(Math.toRadians((origin.lat + p.lat) / 2)) * EARTH_METRES
    val y = Math.toRadians(p.lat - origin.lat) * EARTH_METRES
    return x to y
}

/** Total length of [line] in metres. */
fun lineLengthMetres(line: List<MapPoint>): Double =
    line.zipWithNext().sumOf { (a, b) -> metresBetween(a, b) }

/** The closest point of [line] to [p]; null for an empty line. */
fun projectOntoRoute(line: List<MapPoint>, p: MapPoint): RoadProjection? {
    if (line.isEmpty()) return null
    if (line.size == 1) return RoadProjection(0, 0.0, line[0], 0.0, metresBetween(line[0], p))
    var best: RoadProjection? = null
    var along = 0.0
    for (i in 0 until line.size - 1) {
        val a = line[i]
        val b = line[i + 1]
        val seg = metresBetween(a, b)
        val (bx, by) = localXY(a, b)
        val (px, py) = localXY(a, p)
        val len2 = bx * bx + by * by
        val f = if (len2 <= 0.0) 0.0 else ((px * bx + py * by) / len2).coerceIn(0.0, 1.0)
        val q = lerpPoint(a, b, f.toFloat())
        val off = metresBetween(q, p)
        if (best == null || off < best.offRouteMetres - 1e-9) {
            best = RoadProjection(i, f, q, along + seg * f, off)
        }
        along += seg
    }
    return best
}

/** The road split at the rider: [covered] kitchen → rider (dimmed trail), [remaining] rider → drop (bright). */
data class RouteSplit(val covered: List<MapPoint>, val remaining: List<MapPoint>, val remainingMetres: Double)

/**
 * Slices the road at the rider. On the road, the split is at the rider's projection so the bright line
 * shrinks as they ride; off the road, the remaining part is the straight hop to the nearest road point plus
 * the rest of the road.
 */
fun splitRoute(line: List<MapPoint>, rider: MapPoint): RouteSplit {
    if (line.size < 2) return RouteSplit(emptyList(), listOf(rider) + line, line.lastOrNull()?.let { metresBetween(rider, it) } ?: 0.0)
    val proj = projectOntoRoute(line, rider) ?: return RouteSplit(emptyList(), line, lineLengthMetres(line))
    val covered = line.subList(0, proj.index + 1) + proj.point
    val ahead = line.subList(proj.index + 1, line.size)
    val roadLeft = metresBetween(proj.point, line[proj.index + 1]) + lineLengthMetres(ahead)
    return if (proj.onRoad) {
        RouteSplit(covered, listOf(proj.point) + ahead, roadLeft)
    } else {
        RouteSplit(covered, listOf(rider, proj.point) + ahead, proj.offRouteMetres + roadLeft)
    }
}

/* ── Gliding between fixes ────────────────────────────────────────────────── */

/** One fix to the next takes this long on screen: the rider glides, never teleports. */
const val RIDER_GLIDE_MS = 1_800

/** A jump this long is a GPS reset, not a ride: it is still animated, but straight. */
const val MAX_ROAD_GLIDE_METRES = 1_500.0

/**
 * The path the marker follows from [from] to [to]: along the road when both fixes are on it and the rider
 * moved forward, else a straight line. The first point is always [from] and the last always [to].
 */
fun glidePath(line: List<MapPoint>, from: MapPoint, to: MapPoint): List<MapPoint> {
    val straight = listOf(from, to)
    if (line.size < 2 || metresBetween(from, to) > MAX_ROAD_GLIDE_METRES) return straight
    val a = projectOntoRoute(line, from) ?: return straight
    val b = projectOntoRoute(line, to) ?: return straight
    if (!a.onRoad || !b.onRoad || b.alongMetres <= a.alongMetres) return straight
    val between = if (a.index == b.index) emptyList() else line.subList(a.index + 1, b.index + 1)
    return listOf(from) + between + to
}

/** A position and heading [fraction] of the way along [path] (by distance). */
data class GlideFrame(val point: MapPoint, val bearing: Double?)

fun glideFrame(path: List<MapPoint>, fraction: Double): GlideFrame? {
    if (path.isEmpty()) return null
    if (path.size == 1) return GlideFrame(path[0], null)
    val legs = path.zipWithNext().map { (a, b) -> metresBetween(a, b) }
    val total = legs.sum()
    if (total <= 0.0) return GlideFrame(path.last(), null)
    var remaining = total * fraction.coerceIn(0.0, 1.0)
    for (i in legs.indices) {
        val leg = legs[i]
        if (remaining <= leg || i == legs.lastIndex) {
            val f = if (leg <= 0.0) 1.0 else (remaining / leg).coerceIn(0.0, 1.0)
            val bearing = if (leg < 0.5) null else bearingBetween(path[i], path[i + 1])
            return GlideFrame(lerpPoint(path[i], path[i + 1], f.toFloat()), bearing)
        }
        remaining -= leg
    }
    return GlideFrame(path.last(), null)
}

/** The road's heading at [p], for the first frame (and for a rider standing still on the road). */
fun roadBearingAt(line: List<MapPoint>, p: MapPoint): Double? {
    val proj = projectOntoRoute(line, p) ?: return null
    if (!proj.onRoad || line.size < 2) return null
    val i = min(proj.index, line.size - 2)
    return bearingBetween(line[i], line[i + 1])
}

/** Ease-in-out for the glide (cubic), so each hop starts and lands softly. */
fun easeInOut(t: Double): Double {
    val x = t.coerceIn(0.0, 1.0)
    return if (x < 0.5) 4 * x * x * x else 1 - (-2 * x + 2).let { it * it * it } / 2
}

/* ── Live ETA pill ────────────────────────────────────────────────────────── */

/** Under this many metres to go: "Arriving soon". */
const val ARRIVING_SOON_METRES = 300.0

/** Under this many metres to go: "Rider at your door". */
const val AT_DOOR_METRES = 60.0

/** City scooter pace used when the server has not sent an ETA: 20 km/h. */
const val RIDER_METRES_PER_MIN = 20_000.0 / 60.0

enum class ArrivalStage { EN_ROUTE, ARRIVING_SOON, AT_DOOR }

fun arrivalStage(remainingMetres: Double): ArrivalStage = when {
    remainingMetres < AT_DOOR_METRES -> ArrivalStage.AT_DOOR
    remainingMetres < ARRIVING_SOON_METRES -> ArrivalStage.ARRIVING_SOON
    else -> ArrivalStage.EN_ROUTE
}

/** Minutes to the door: the server's live figure when it has one, else road metres at scooter pace (≥ 1). */
fun etaMinutes(remainingMetres: Double, serverEtaMins: Int?): Int =
    serverEtaMins?.takeIf { it > 0 } ?: max(1, ceil(remainingMetres / RIDER_METRES_PER_MIN).toInt())

/** "1.2" km to one decimal (Locale-free). */
fun kmLabel(metres: Double): String {
    val tenths = (max(0.0, metres) / 100.0).roundToInt()
    return "${tenths / 10}.${tenths % 10}"
}

/** The pill's copy as a string key and its arguments. */
data class EtaPill(val key: String, val args: List<Pair<String, Any>> = emptyList(), val live: Boolean)

/**
 * Before dispatch: "Kitchen prepping" / "Awaiting rider" (no rider on the map). Out for delivery:
 * "Arriving in X mins · Y.Z km", then "Arriving soon" under 300 m, then "Rider at your door" under 60 m.
 */
fun etaPill(phase: RiderMapPhase, remainingMetres: Double?, serverEtaMins: Int?, upcomingSlot: String? = null): EtaPill = when (phase) {
    // v4.6.1: an order the kitchen holds for a later slot is "Scheduled · 12:30 PM", never "Kitchen prepping".
    RiderMapPhase.KITCHEN_PREPPING -> if (upcomingSlot != null) EtaPill("map.scheduled", listOf("time" to upcomingSlot), live = false)
        else EtaPill(phase.labelKey, live = false)
    RiderMapPhase.AWAITING_RIDER, RiderMapPhase.DELIVERED -> EtaPill(phase.labelKey, live = false)
    RiderMapPhase.ROUTE_ACTIVE, RiderMapPhase.LIVE_GPS -> {
        val left = remainingMetres
        when {
            left == null -> EtaPill(phase.labelKey, live = phase == RiderMapPhase.LIVE_GPS)
            else -> when (arrivalStage(left)) {
                ArrivalStage.AT_DOOR -> EtaPill("live.atDoor", live = true)
                ArrivalStage.ARRIVING_SOON -> EtaPill("live.arrivingSoon", live = true)
                ArrivalStage.EN_ROUTE -> EtaPill("live.arrivingIn", listOf("n" to etaMinutes(left, serverEtaMins), "km" to kmLabel(left)), live = true)
            }
        }
    }
}

/* ── Camera ───────────────────────────────────────────────────────────────── */

/**
 * The camera follows the ride (fit rider + drop, re-framed as they close in) until the customer drags or
 * zooms; then it stays where they put it until they tap Recenter.
 */
class CameraFollow {
    var following: Boolean = true
        private set

    fun onUserGesture() {
        following = false
    }

    fun onRecenter() {
        following = true
    }
}

/** The points the camera frames: rider + drop once the rider is out, else the kitchen, the road and the drop. */
fun cameraTargets(kitchen: MapPoint, drop: MapPoint, line: List<MapPoint>, rider: MapPoint?): List<MapPoint> =
    if (rider != null) listOf(rider, drop) else line + listOf(kitchen, drop)

/** Re-frame only after the rider has moved this far since the last framing (no camera jitter on every fix). */
const val REFRAME_AFTER_METRES = 120.0

/* ── Preview: simulated rider (hidden server dialog, default Off) ─────────── */

/** One simulated ride along the fetched road takes this long, then starts again. */
const val SIMULATED_RIDE_MS = 60_000L

/** Simulated fixes are produced this often (like a real rider phone). */
const val SIMULATED_FIX_EVERY_MS = 3_000L

/** Where the demo rider is [elapsedMs] into the loop: never at the kitchen or the drop exactly. */
fun simulatedRiderPoint(line: List<MapPoint>, elapsedMs: Long, rideMs: Long = SIMULATED_RIDE_MS): MapPoint? {
    if (line.isEmpty() || rideMs <= 0) return null
    val f = 0.05 + 0.93 * ((elapsedMs % rideMs).toDouble() / rideMs)
    return glideFrame(line, f)?.point
}

/* ── Halo ─────────────────────────────────────────────────────────────────── */

/** Radar pulse: radius and alpha [t] (0..1) through one ring. */
fun radarRing(t: Double, maxRadius: Double): Pair<Double, Double> {
    val x = t.coerceIn(0.0, 1.0)
    return maxRadius * x to 0.45 * (1 - x)
}
