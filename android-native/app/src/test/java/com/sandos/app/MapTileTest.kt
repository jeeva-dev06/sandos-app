package com.sandos.app

import com.sandos.app.data.MapTilePolicyInterceptor
import com.sandos.app.data.Order
import com.sandos.app.data.RiderLocation
import com.sandos.app.data.mapTileHttpClient
import com.sandos.app.domain.features.MAP_TILE_HOST
import com.sandos.app.domain.features.MAP_TILE_MAX_REQUESTS_PER_HOST
import com.sandos.app.domain.features.MAP_TILE_USER_AGENT
import com.sandos.app.domain.features.MapPoint
import com.sandos.app.domain.features.OSM_TILE_PX
import com.sandos.app.domain.features.RiderMapPhase
import com.sandos.app.domain.features.fitViewport
import com.sandos.app.domain.features.latToWorld
import com.sandos.app.domain.features.lngToWorld
import com.sandos.app.domain.features.mapTileFor
import com.sandos.app.domain.features.riderMapPhase
import com.sandos.app.domain.features.tileDisplayPx
import com.sandos.app.domain.features.worldToLat
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.math.abs

/** OpenStreetMap tile policy: User-Agent, caching, rate cap, pixel-exact grid and the pre-dispatch map state. */
class MapTileTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()

    @Before fun start() = server.start()

    @After fun stop() = server.shutdown()

    private fun OkHttpClient.get(path: String, vararg headers: Pair<String, String>) =
        newCall(Request.Builder().url(server.url(path)).apply { headers.forEach { (k, v) -> header(k, v) } }.build()).execute()

    private fun png(maxAge: Int = 3600) = MockResponse().setResponseCode(200).setHeader("Content-Type", "image/png")
        .setHeader("Cache-Control", "max-age=$maxAge").setBody("PNG")

    // ---------------------------------------------------------------- User-Agent

    @Test fun userAgentNamesTheAppVersionAndContactNeverOkhttp() {
        assertTrue(MAP_TILE_USER_AGENT.startsWith("SandosCustomer/${BuildConfig.VERSION_NAME} "))
        assertTrue(MAP_TILE_USER_AGENT.contains("+https://sandos-backend.onrender.com"))
        assertTrue(MAP_TILE_USER_AGENT.contains("contact: support@sandos.in"))
        assertFalse(MAP_TILE_USER_AGENT.contains("okhttp", ignoreCase = true))
        assertFalse(MAP_TILE_USER_AGENT.contains("Mozilla", ignoreCase = true))
    }

    @Test fun everyTileRequestCarriesExactlyTheAppUserAgent() {
        server.enqueue(png())
        mapTileHttpClient(null).get("/15/23688/15206.png").close()
        val sent = server.takeRequest()
        assertEquals(MAP_TILE_USER_AGENT, sent.getHeader("User-Agent"))
        assertEquals(1, sent.headers.values("User-Agent").size)
    }

    @Test fun aCallerSuppliedOrBrowserUserAgentIsReplaced() {
        server.enqueue(png())
        mapTileHttpClient(null).get("/1/0/0.png", "User-Agent" to "Mozilla/5.0 (Linux; Android 14) Chrome/120").close()
        assertEquals(MAP_TILE_USER_AGENT, server.takeRequest().getHeader("User-Agent"))
    }

    @Test fun redirectsKeepTheAppUserAgent() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/moved/1/0/0.png")))
        server.enqueue(png())
        mapTileHttpClient(null).get("/1/0/0.png").use { assertEquals(200, it.code) }
        assertEquals(MAP_TILE_USER_AGENT, server.takeRequest().getHeader("User-Agent"))
        val followUp = server.takeRequest()
        assertEquals("/moved/1/0/0.png", followUp.path)
        assertEquals(MAP_TILE_USER_AGENT, followUp.getHeader("User-Agent"))
    }

    @Test fun noCacheBustingHeadersReachTheTileServer() {
        server.enqueue(png())
        mapTileHttpClient(null).get("/2/1/1.png", "Cache-Control" to "no-cache", "Pragma" to "no-cache").close()
        val sent = server.takeRequest()
        assertNull(sent.getHeader("Pragma"))
        assertFalse(sent.getHeader("Cache-Control").orEmpty().contains("no-cache"))
    }

    // ---------------------------------------------------------------- caching

    @Test fun aTileSeenOnceIsServedFromTheLocalCache() {
        server.enqueue(png(maxAge = 86_400))
        val client = mapTileHttpClient(tmp.newFolder("osm"))
        client.get("/14/1/1.png").use { assertEquals("PNG", it.body!!.string()) }
        client.get("/14/1/1.png").use {
            assertEquals("PNG", it.body!!.string())
            assertTrue("second read should come from cache", it.cacheResponse != null && it.networkResponse == null)
        }
        assertEquals(1, server.requestCount)
    }

    @Test fun blockedOrThrottledTilesAreNeverCached() {
        for (code in listOf(403, 429, 404)) {
            server.enqueue(MockResponse().setResponseCode(code).setHeader("Cache-Control", "max-age=86400").setBody("Access blocked"))
        }
        server.enqueue(png())
        val client = mapTileHttpClient(tmp.newFolder("osm-err"))
        client.get("/14/2/2.png").use { assertEquals(403, it.code); assertEquals("no-store", it.header("Cache-Control")) }
        client.get("/14/2/3.png").use { assertEquals(429, it.code) }
        client.get("/14/2/4.png").use { assertEquals(404, it.code) }
        // The 403 path is fetched again, not replayed from the cache.
        client.get("/14/2/2.png").use { assertEquals(200, it.code) }
        assertEquals(4, server.requestCount)
    }

    @Test fun tileDownloadsAreCappedPerHost() {
        val client = mapTileHttpClient(null)
        assertEquals(2, MAP_TILE_MAX_REQUESTS_PER_HOST)
        assertEquals(MAP_TILE_MAX_REQUESTS_PER_HOST, client.dispatcher.maxRequestsPerHost)
        assertTrue(client.networkInterceptors.any { it is MapTilePolicyInterceptor })
        assertTrue(client.interceptors.none { it is MapTilePolicyInterceptor })
    }

    // ---------------------------------------------------------------- canonical URL + pixel-exact grid

    @Test fun tilesUseTheSingleCanonicalHost() {
        val url = mapTileFor(12.94, 80.23, 15).url
        assertEquals(MAP_TILE_HOST, java.net.URI(url).host)
        assertFalse(Regex("https://[abc]\\.tile").containsMatchIn(url))
    }

    @Test fun mercatorRoundTripsAndMatchesTheTileIndex() {
        val lat = 12.9396
        val y = latToWorld(lat, 15, 1.0)
        assertTrue(abs(worldToLat(y, 15, 1.0) - lat) < 1e-9)
        assertEquals(mapTileFor(lat, 80.2335, 15).x, lngToWorld(80.2335, 15, 1.0).toInt())
    }

    private val kitchen = MapPoint(12.9396, 80.2335)
    private val home = MapPoint(12.9510, 80.2440)

    @Test fun viewportFitsBothPinsWithPaddingAtTheClosestZoom() {
        val vp = fitViewport(listOf(kitchen, home), 990.0, 517.0, tileSize = 384.0)
        for (p in listOf(kitchen, home)) {
            val (x, y) = vp.project(p)
            assertTrue("x=$x", x in 0.18 * 990 - 1..0.82 * 990 + 1)
            assertTrue("y=$y", y in 0.18 * 517 - 1..0.82 * 517 + 1)
        }
        // One zoom closer would no longer fit.
        val closer = vp.zoom + 1
        val dx = abs(lngToWorld(kitchen.lng, closer, 384.0) - lngToWorld(home.lng, closer, 384.0))
        val dy = abs(latToWorld(kitchen.lat, closer, 384.0) - latToWorld(home.lat, closer, 384.0))
        assertTrue(dx > 990 * 0.64 || dy > 517 * 0.64 || closer > 16)
    }

    @Test fun viewportTilesCoverTheCardEdgeToEdgeWithoutGapsOrOverlap() {
        val vp = fitViewport(listOf(kitchen, home), 990.0, 517.0, tileSize = 384.0)
        val tiles = vp.tiles()
        assertTrue(tiles.size in 4..12)
        assertTrue(tiles.minOf { it.left } <= 0.0 && tiles.minOf { it.top } <= 0.0)
        assertTrue(tiles.maxOf { it.left } + 384 >= 990 && tiles.maxOf { it.top } + 384 >= 517)
        val lefts = tiles.map { it.left }.distinct().sorted()
        lefts.zipWithNext { a, b -> assertEquals(384.0, b - a, 1e-6) }
        assertEquals(tiles.size, tiles.map { it.tile }.distinct().size)
        assertTrue(tiles.all { it.tile.zoom == vp.zoom })
    }

    @Test fun tilesAreDrawnAtNativeSizeOnLowDensityAndAtMostOneAndAHalfTimes() {
        assertEquals(OSM_TILE_PX.toDouble(), tileDisplayPx(1f), 0.0)
        assertEquals(OSM_TILE_PX.toDouble(), tileDisplayPx(2f), 0.0)
        assertEquals(OSM_TILE_PX * 1.375, tileDisplayPx(2.75f), 1e-9)
        assertEquals(OSM_TILE_PX * 1.5, tileDisplayPx(4f), 0.0)
    }

    // ---------------------------------------------------------------- pre-dispatch state

    @Test fun noRiderMarkerBeforeDispatch() {
        for (status in listOf("NEW", "PLACED", "CONFIRMED", "PREPARING")) {
            val phase = riderMapPhase(Order(id = 1, status = status))
            assertEquals(status, RiderMapPhase.KITCHEN_PREPPING, phase)
            assertFalse(phase.showRider)
            assertEquals("map.kitchenPrepping", phase.labelKey)
        }
    }

    @Test fun readyOrAssignedWaitsForTheRiderWithoutDrawingOne() {
        assertEquals(RiderMapPhase.AWAITING_RIDER, riderMapPhase(Order(id = 1, status = "READY")))
        val assigned = riderMapPhase(Order(id = 1, status = "PREPARING", deliveryPartnerName = "Karthik"))
        assertEquals(RiderMapPhase.AWAITING_RIDER, assigned)
        assertFalse(assigned.showRider)
    }

    @Test fun routeActiveAndRiderOnlyOnceOutForDelivery() {
        val out = riderMapPhase(Order(id = 1, status = "OUT_FOR_DELIVERY", deliveryPartnerName = "Karthik"))
        assertEquals(RiderMapPhase.ROUTE_ACTIVE, out)
        assertEquals("map.estimatedRoute", out.labelKey)
        assertTrue(out.showRider)
        val gps = riderMapPhase(Order(id = 1, status = "OUT_FOR_DELIVERY", riderLocation = RiderLocation(12.95, 80.24)))
        assertEquals(RiderMapPhase.LIVE_GPS, gps)
        assertTrue(gps.showRider)
    }

    @Test fun finishedOrdersHideTheRider() {
        for (status in listOf("COMPLETED", "CANCELLED")) assertFalse(riderMapPhase(Order(id = 1, status = status)).showRider)
    }

    @Test fun everyMapPillHasBothLanguages() {
        for (phase in RiderMapPhase.entries) {
            val entry = com.sandos.app.i18n.Strings.table[phase.labelKey]
            assertTrue(phase.labelKey, entry != null && entry.first.isNotBlank() && entry.second.isNotBlank())
        }
        assertEquals("Kitchen prepping", com.sandos.app.i18n.tr("en", "map.kitchenPrepping"))
        assertEquals("Awaiting rider", com.sandos.app.i18n.tr("en", "map.awaitingRider"))
        assertEquals("© OpenStreetMap", com.sandos.app.i18n.tr("en", "map.attribution"))
    }
}
