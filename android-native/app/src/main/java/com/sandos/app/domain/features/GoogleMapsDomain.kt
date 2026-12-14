package com.sandos.app.domain.features

import com.sandos.app.data.features.MapsPlace
import com.sandos.app.data.features.MapsPoint
import com.sandos.app.data.features.MapsRoute
import com.sandos.app.data.features.RouteBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

// ---------------------------------------------------------------- which map

/**
 * The native Google map is used only when the build carries a Maps key (from the gitignored local.properties)
 * and the customer has not asked for a light, low-data experience; otherwise the OpenStreetMap preview stays.
 */
fun useGoogleMap(apiKey: String, lowBandwidth: Boolean): Boolean = apiKey.isNotBlank() && !lowBandwidth

enum class MapsEngine { GOOGLE, OSM }

/** The map the tracker draws: the native Google map whenever a key is built in and low-data mode is off. */
fun mapsEngineFor(apiKey: String?, lowBandwidth: Boolean): MapsEngine =
    if (useGoogleMap(apiKey.orEmpty().trim(), lowBandwidth)) MapsEngine.GOOGLE else MapsEngine.OSM

/** At most this many trailing characters of the Maps key are ever shown, and never more than half a short one. */
const val MAPS_KEY_VISIBLE_CHARS = 4

fun maskedKeyTail(apiKey: String?): String {
    val key = apiKey.orEmpty().trim()
    return key.takeLast(minOf(MAPS_KEY_VISIBLE_CHARS, key.length / 2))
}

/** The read-only diagnostic line in the hidden server dialog. Engine choice ignores low-data mode here on purpose. */
fun mapsEngineLabel(apiKey: String?): String =
    if (apiKey.isNullOrBlank()) "Maps engine: OpenStreetMap fallback (no local key)"
    else "Maps engine: Google Maps SDK (key ...${maskedKeyTail(apiKey)})"

// ---------------------------------------------------------------- routes

/** The server refuses (0, 0) and out-of-range points; so do we, before spending a request on them. */
fun isRoutable(p: MapPoint): Boolean =
    p.lat in -90.0..90.0 && p.lng in -180.0..180.0 && !(p.lat == 0.0 && p.lng == 0.0) && !p.lat.isNaN() && !p.lng.isNaN()

fun MapPoint.toMapsPoint() = MapsPoint(lat, lng)

/** The route request, or null when either end cannot be routed. */
fun routeBody(origin: MapPoint, destination: MapPoint): RouteBody? =
    if (isRoutable(origin) && isRoutable(destination)) RouteBody(origin.toMapsPoint(), destination.toMapsPoint()) else null

/**
 * Google's encoded polyline (precision 5, the format all three server providers answer with).
 * A malformed string gives an empty list rather than a crash.
 */
fun decodePolyline(encoded: String): List<MapPoint> {
    val out = ArrayList<MapPoint>()
    var index = 0
    var lat = 0
    var lng = 0
    try {
        while (index < encoded.length) {
            val values = IntArray(2)
            for (k in 0..1) {
                var shift = 0
                var result = 0
                var b: Int
                do {
                    if (index >= encoded.length) return emptyList()
                    b = encoded[index++].code - 63
                    if (b < 0 || b > 63) return emptyList()
                    result = result or ((b and 0x1F) shl shift)
                    shift += 5
                } while (b >= 0x20 && shift < 35)
                values[k] = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            }
            lat += values[0]
            lng += values[1]
            out += MapPoint(lat / 1e5, lng / 1e5)
        }
    } catch (_: IndexOutOfBoundsException) {
        return emptyList()
    }
    return out
}

/**
 * The line to draw from [origin] to [destination]: the server's road polyline when it decodes to a usable
 * line, otherwise a straight two-point line so the map never shows the pins unconnected.
 */
fun routeLine(route: MapsRoute?, origin: MapPoint, destination: MapPoint): List<MapPoint> {
    val road = route?.encodedPolyline?.takeIf { it.isNotBlank() }?.let(::decodePolyline).orEmpty()
    return if (road.size >= 2 && road.all(::isRoutable)) road else listOf(origin, destination)
}

/** True when the line drawn is a real road (Google or OSRM), not the straight-line fallback. */
fun isRoadRoute(route: MapsRoute?): Boolean =
    route != null && route.provider in setOf("google", "osrm") && decodePolyline(route.encodedPolyline).size >= 2

/** Rounded the way the server keys its route cache, so a jittery GPS fix does not refetch the same route. */
fun routeCacheKey(origin: MapPoint, destination: MapPoint): String =
    "%.4f,%.4f:%.4f,%.4f".format(java.util.Locale.ROOT, origin.lat, origin.lng, destination.lat, destination.lng)

/** South-west and north-east corners around every point, for an auto-fit camera. */
data class GeoBounds(val south: Double, val west: Double, val north: Double, val east: Double) {
    val center: MapPoint get() = MapPoint((south + north) / 2, (west + east) / 2)
}

fun boundsOf(points: List<MapPoint>, minSpanDegrees: Double = 0.004): GeoBounds? {
    val usable = points.filter(::isRoutable)
    if (usable.isEmpty()) return null
    var s = usable.minOf { it.lat }
    var n = usable.maxOf { it.lat }
    var w = usable.minOf { it.lng }
    var e = usable.maxOf { it.lng }
    // A single point (or two on top of each other) still gets a street-level frame, never a zoom-21 blur.
    if (n - s < minSpanDegrees) { val mid = (n + s) / 2; s = mid - minSpanDegrees / 2; n = mid + minSpanDegrees / 2 }
    if (e - w < minSpanDegrees) { val mid = (e + w) / 2; w = mid - minSpanDegrees / 2; e = mid + minSpanDegrees / 2 }
    return GeoBounds(max(-90.0, s), max(-180.0, w), min(90.0, n), min(180.0, e))
}

/** Linear interpolation for the rider marker's glide between two GPS fixes. */
fun lerpPoint(from: MapPoint, to: MapPoint, fraction: Float): MapPoint {
    val f = fraction.coerceIn(0f, 1f).toDouble()
    return MapPoint(from.lat + (to.lat - from.lat) * f, from.lng + (to.lng - from.lng) * f)
}

/** Rough ground distance in metres (equirectangular), plenty for "did the pin really move". */
fun metresBetween(a: MapPoint, b: MapPoint): Double {
    val k = 111_320.0
    val dLat = (a.lat - b.lat) * k
    val dLng = (a.lng - b.lng) * k * cos(Math.toRadians((a.lat + b.lat) / 2))
    return kotlin.math.sqrt(dLat * dLat + dLng * dLng)
}

// ---------------------------------------------------------------- Places search session

/** Server pattern for a session token: `^[A-Za-z0-9_-]{1,64}$`. */
private val SESSION_TOKEN = Regex("^[A-Za-z0-9_-]{1,64}$")

fun isValidSessionToken(token: String): Boolean = SESSION_TOKEN.matches(token)

/**
 * One Places search session: every autocomplete call while the customer types shares one token, and the
 * place-details call that ends the session uses it too. The next search starts with a fresh token, as
 * Google bills a session as one unit.
 */
class PlacesSession(private val newToken: () -> String = { UUID.randomUUID().toString() }) {
    private var current: String? = null

    /** The token for the next autocomplete call, starting a session when none is open. */
    fun tokenForQuery(): String = current ?: newToken().also { require(isValidSessionToken(it)); current = it }

    /** The token for the place-details call that ends this session; the next query opens a new one. */
    fun finish(): String? = current.also { current = null }

    /** Drop the session without a details call (search closed or cleared). */
    fun reset() {
        current = null
    }

    val isOpen: Boolean get() = current != null
}

/** Autocomplete is worth calling for two or more characters, which keeps keystrokes from each costing a call. */
fun shouldAutocomplete(input: String): Boolean = input.trim().length >= 2

/** Geocoding the typed text needs 3 to 300 characters, as the server checks. */
fun canGeocode(input: String): Boolean = input.trim().length in 3..300

// ---------------------------------------------------------------- pin-drop reverse geocode

const val REVERSE_GEOCODE_DEBOUNCE_MS = 600L

/** A pin nudged by less than this is the same address: no new look-up. */
const val PIN_MOVE_THRESHOLD_METRES = 8.0

/**
 * Pin-drop look-ups: each camera stop restarts a [delayMs] wait, so only the place the customer settles on
 * is looked up, and a pin that has not really moved is not looked up again.
 */
class ReverseGeocodeDebouncer<T>(
    private val scope: CoroutineScope,
    private val lookup: suspend (MapPoint) -> T,
    private val onResult: (MapPoint, T) -> Unit,
    private val onError: (MapPoint, Throwable) -> Unit = { _, _ -> },
    private val delayMs: Long = REVERSE_GEOCODE_DEBOUNCE_MS,
) {
    private var pending: Job? = null
    private var lastLooked: MapPoint? = null

    /** Called from `onCameraIdle` with the pin's position. True when a look-up was scheduled. */
    fun submit(point: MapPoint): Boolean {
        if (!isRoutable(point)) return false
        pending?.cancel()
        val last = lastLooked
        if (last != null && metresBetween(last, point) < PIN_MOVE_THRESHOLD_METRES) return false
        pending = scope.launch {
            delay(delayMs)
            try {
                val result = lookup(point)
                lastLooked = point
                onResult(point, result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(point, e)
            }
        }
        return true
    }

    /** A place picked from search already has its address: remember it so the camera move does not look it up. */
    fun markKnown(point: MapPoint) {
        pending?.cancel()
        lastLooked = point
    }

    fun cancel() {
        pending?.cancel()
    }
}

// ---------------------------------------------------------------- picked address → form fields

/** The address form fields a picked place fills in. */
data class PickedAddress(
    val line1: String,
    val line2: String?,
    val city: String,
    val pincode: String,
    val lat: Double,
    val lng: Double,
    val formatted: String,
)

private fun MapsPlace.component(vararg types: String): String? = types.firstNotNullOfOrNull { type ->
    addressComponents.firstOrNull { type in it.types.orEmpty() }?.longName?.takeIf { it.isNotBlank() }
}

fun pickedAddress(place: MapsPlace): PickedAddress {
    val pincode = place.component("postal_code")?.filter(Char::isDigit)?.take(6).orEmpty()
    val city = place.component("locality", "administrative_area_level_3", "administrative_area_level_2").orEmpty()
    val street = listOfNotNull(
        place.component("premise", "subpremise"),
        listOfNotNull(place.component("street_number"), place.component("route")).joinToString(" ").ifBlank { null },
    ).distinct().joinToString(", ")
    val area = listOfNotNull(
        place.component("sublocality_level_2", "neighborhood"),
        place.component("sublocality_level_1", "sublocality"),
    ).distinct().joinToString(", ").ifBlank { null }
    // Without street-level parts, the formatted address up to the city is the clearest first line.
    val fallback = place.formattedAddress.split(",").map { it.trim() }
        .takeWhile { it.isNotEmpty() && !it.equals(city, ignoreCase = true) && !it.contains(pincode.ifEmpty { "\u0000" }) }
        .take(2).joinToString(", ")
    val line1 = street.ifBlank { area ?: fallback }.ifBlank { place.formattedAddress }.take(200)
    val line2 = area?.takeIf { street.isNotBlank() && !line1.contains(it) }?.take(200)
    return PickedAddress(line1, line2, city.take(80), pincode, place.lat, place.lng, place.formattedAddress)
}

/** Near-equality for camera targets, so a programmatic move to a picked place is not treated as a drag. */
fun samePlace(a: MapPoint?, b: MapPoint?, toleranceDegrees: Double = 1e-5): Boolean =
    a != null && b != null && abs(a.lat - b.lat) < toleranceDegrees && abs(a.lng - b.lng) < toleranceDegrees

/** The point [fraction] of the way along [line] by distance: where an estimated rider sits on the road. */
fun pointAlong(line: List<MapPoint>, fraction: Float): MapPoint? {
    if (line.isEmpty()) return null
    if (line.size == 1) return line.first()
    val legs = line.zipWithNext { a, b -> metresBetween(a, b) }
    val total = legs.sum()
    if (total <= 0.0) return line.first()
    var remaining = total * fraction.coerceIn(0f, 1f)
    for ((i, leg) in legs.withIndex()) {
        if (remaining <= leg || i == legs.lastIndex) {
            return lerpPoint(line[i], line[i + 1], if (leg <= 0.0) 1f else (remaining / leg).toFloat())
        }
        remaining -= leg
    }
    return line.last()
}
