package com.sandos.app.domain.features

import com.sandos.app.BrandConfig
import com.sandos.app.BuildConfig
import com.sandos.app.data.Order
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

// ---------------------------------------------------------------- OpenStreetMap tile policy

/** Keyless OpenStreetMap raster tiles on the single canonical host (no a./b./c. subdomains). */
const val MAP_TILE_TEMPLATE = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"

const val MAP_TILE_HOST = "tile.openstreetmap.org"

/** Where OpenStreetMap's attribution links to. */
const val MAP_ATTRIBUTION_URL = "https://www.openstreetmap.org/copyright"

/**
 * Stable, identifying User-Agent the OSM tile usage policy asks for: app name, version and a way to reach us.
 * Sent on every tile request and redirect, replacing OkHttp's default `okhttp/x.y`.
 */
val MAP_TILE_USER_AGENT: String =
    "${BrandConfig.TILE_USER_AGENT_NAME}/${BuildConfig.VERSION_NAME} (+${BrandConfig.PUBLIC_BACKEND_URL}; contact: ${BrandConfig.SUPPORT_EMAIL})"

/**
 * Bumped whenever the tile source or headers change. v3.2.1 drops anything cached by v3.1.0/v3.2.0,
 * including any "Access blocked" tiles fetched without a compliant User-Agent.
 */
const val MAP_TILE_CACHE_VERSION = "osm-v321"

/** OkHttp HTTP cache and Coil disk cache folders for tiles, versioned with [MAP_TILE_CACHE_VERSION]. */
const val MAP_TILE_HTTP_CACHE_DIR = "osm_http_cache_v32"
const val MAP_TILE_IMAGE_CACHE_DIR = "osm_tiles_v321"
const val MAP_TILE_CACHE_BYTES = 50L * 1024 * 1024

/** At most two tile downloads at once, so a map refresh never bursts the OSM servers. */
const val MAP_TILE_MAX_REQUESTS_PER_HOST = 2

/** OSM raster tiles are 256 × 256 pixels. */
const val OSM_TILE_PX = 256

data class MapTile(val zoom: Int, val x: Int, val y: Int) {
    val url: String get() = MAP_TILE_TEMPLATE.replace("{z}", "$zoom").replace("{x}", "$x").replace("{y}", "$y")
    val cacheKey: String get() = "$MAP_TILE_CACHE_VERSION/$zoom/$x/$y"
}

/** The slippy-map tile holding [lat], [lng] at [zoom]. */
fun mapTileFor(lat: Double, lng: Double, zoom: Int = 14): MapTile {
    val n = 1 shl zoom
    val x = floor(lngToWorld(lng, zoom, 1.0)).toInt().coerceIn(0, n - 1)
    val y = floor(latToWorld(lat, zoom, 1.0)).toInt().coerceIn(0, n - 1)
    return MapTile(zoom, x, y)
}

// ---------------------------------------------------------------- Web-Mercator viewport

private const val MAX_LAT = 85.05112878

/** Longitude to world X at [zoom], in units of one tile of [tileSize] (1.0 gives tile coordinates). */
fun lngToWorld(lng: Double, zoom: Int, tileSize: Double): Double = (lng + 180.0) / 360.0 * (1 shl zoom) * tileSize

/** Latitude to world Y at [zoom], in units of one tile of [tileSize]. */
fun latToWorld(lat: Double, zoom: Int, tileSize: Double): Double {
    val rad = lat.coerceIn(-MAX_LAT, MAX_LAT) * PI / 180.0
    return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * (1 shl zoom) * tileSize
}

/** World Y back to latitude, the inverse of [latToWorld]. */
fun worldToLat(y: Double, zoom: Int, tileSize: Double): Double {
    val n = PI - 2.0 * PI * y / ((1 shl zoom) * tileSize)
    return 180.0 / PI * atan(0.5 * (exp(n) - exp(-n)))
}

/** One tile placed on screen: [left], [top] are pixels from the card's top-left corner. */
data class PlacedTile(val tile: MapTile, val left: Double, val top: Double)

/**
 * A pixel-exact Web-Mercator window of [width] × [height] screen pixels at [zoom], whose top-left corner is
 * world pixel ([originX], [originY]). Tiles are drawn [tileSize] pixels wide, so pins and tiles always agree.
 */
data class MapViewport(
    val zoom: Int,
    val originX: Double,
    val originY: Double,
    val width: Double,
    val height: Double,
    val tileSize: Double,
) {
    /** Screen position of [p] in pixels. */
    fun project(p: MapPoint): Pair<Double, Double> =
        (lngToWorld(p.lng, zoom, tileSize) - originX) to (latToWorld(p.lat, zoom, tileSize) - originY)

    /** Every tile that touches the window, row by row, with its on-screen position. */
    fun tiles(): List<PlacedTile> {
        val n = 1 shl zoom
        val firstX = floor(originX / tileSize).toInt()
        val lastX = floor((originX + width - 1) / tileSize).toInt()
        val firstY = floor(originY / tileSize).toInt().coerceAtLeast(0)
        val lastY = floor((originY + height - 1) / tileSize).toInt().coerceAtMost(n - 1)
        val out = ArrayList<PlacedTile>()
        for (ty in firstY..lastY) {
            for (tx in firstX..lastX) {
                val wrapped = ((tx % n) + n) % n
                out += PlacedTile(MapTile(zoom, wrapped, ty), tx * tileSize - originX, ty * tileSize - originY)
            }
        }
        return out
    }
}

/**
 * The closest zoom (between [minZoom] and [maxZoom]) at which every point fits inside the window with
 * [paddingFraction] of breathing room on each side, centred on the points.
 */
fun fitViewport(
    points: List<MapPoint>,
    width: Double,
    height: Double,
    tileSize: Double = OSM_TILE_PX.toDouble(),
    paddingFraction: Double = 0.18,
    minZoom: Int = 11,
    maxZoom: Int = 16,
): MapViewport {
    require(points.isNotEmpty()) { "at least one point" }
    val usableW = width * (1 - 2 * paddingFraction)
    val usableH = height * (1 - 2 * paddingFraction)
    var zoom = minZoom
    for (z in maxZoom downTo minZoom) {
        val xs = points.map { lngToWorld(it.lng, z, tileSize) }
        val ys = points.map { latToWorld(it.lat, z, tileSize) }
        if (xs.max() - xs.min() <= usableW && ys.max() - ys.min() <= usableH) {
            zoom = z
            break
        }
    }
    val xs = points.map { lngToWorld(it.lng, zoom, tileSize) }
    val ys = points.map { latToWorld(it.lat, zoom, tileSize) }
    val cx = (xs.max() + xs.min()) / 2
    val cy = (ys.max() + ys.min()) / 2
    return MapViewport(zoom, cx - width / 2, cy - height / 2, width, height, tileSize)
}

/**
 * Tile size on screen for a display [density]: OSM tiles have no high-DPI variant, so they are scaled by at
 * most 1.5× (keeping street names legible on 3× screens without visible blur) and never shrunk.
 */
fun tileDisplayPx(density: Float): Double = OSM_TILE_PX * (density / 2.0).coerceIn(1.0, 1.5)

// ---------------------------------------------------------------- Pre-dispatch map state

/** What the Live Rider Map shows for an order: the status pill and whether the rider marker is drawn. */
enum class RiderMapPhase(val labelKey: String, val showRider: Boolean) {
    KITCHEN_PREPPING("map.kitchenPrepping", false),
    AWAITING_RIDER("map.awaitingRider", false),
    ROUTE_ACTIVE("map.estimatedRoute", true),
    LIVE_GPS("map.liveGps", true),
    DELIVERED("map.delivered", false),
}

private val PREP_STATUSES = setOf("NEW", "PLACED", "CONFIRMED", "ACCEPTED", "PREPARING", "SCHEDULED")
private val DONE_STATUSES = setOf("COMPLETED", "DELIVERED", "CANCELLED", "CANCELED", "REJECTED", "REFUNDED")

/**
 * The rider marker only appears once the order is out for delivery (estimated along the road, or live GPS).
 * Before that the map shows the kitchen and the drop pin with a faint planned arc, and the pill says what is
 * really happening: "Kitchen prepping", then "Awaiting rider" once the food is ready or a rider is assigned.
 */
fun riderMapPhase(order: Order): RiderMapPhase {
    val status = order.status.trim().uppercase()
    val dispatched = status == "OUT_FOR_DELIVERY" || status == "PICKED_UP" || status == "ON_THE_WAY"
    return when {
        status in DONE_STATUSES -> RiderMapPhase.DELIVERED
        // v3.4.0: the scooter appears only once the order is out for delivery, even if a fix arrives earlier.
        dispatched && order.riderLocation != null -> RiderMapPhase.LIVE_GPS
        dispatched -> RiderMapPhase.ROUTE_ACTIVE
        status == "READY" || !order.deliveryPartnerName.isNullOrBlank() -> RiderMapPhase.AWAITING_RIDER
        status in PREP_STATUSES -> RiderMapPhase.KITCHEN_PREPPING
        // An unknown in-between status: stay honest and don't draw a rider we can't place.
        else -> RiderMapPhase.AWAITING_RIDER
    }
}
