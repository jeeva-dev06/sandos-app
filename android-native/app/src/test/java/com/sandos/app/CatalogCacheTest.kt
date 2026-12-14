package com.sandos.app

import com.sandos.app.data.CachedCatalog
import com.sandos.app.data.Catalog
import com.sandos.app.data.CatalogCache
import com.sandos.app.data.CatalogSyncManager
import com.sandos.app.data.Category
import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.Network
import com.sandos.app.data.SandosJson
import com.sandos.app.data.StoresResponse
import com.sandos.app.data.SyncResult
import com.sandos.app.data.isOfflineFallback
import com.sandos.app.data.statusCode
import com.sandos.app.data.userMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.system.measureTimeMillis

class CatalogCacheTest {
    @get:Rule val temp = TemporaryFolder()

    /** One fake backend: serves stores and an ETag-aware catalog, recording every catalog request. */
    private class Backend(var catalog: Catalog, var etag: String) {
        val server = MockWebServer()
        val catalogRequests = CopyOnWriteArrayList<RecordedRequest>()
        var down = false
        var catalogStatus = 200
        var catalogDelayMs = 0L
        var forcedNotModified = 0
        val stores = StoresResponse(listOf(catalog.store))

        fun start() {
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    // Applied per request: DISCONNECT_AT_START is only honoured on a fresh connection, and a reused
                    // keep-alive connection would get an empty 200 instead of a dropped one.
                    if (down) return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                    val path = request.requestUrl!!.encodedPath
                    return when {
                        path.endsWith("/stores") -> MockResponse().setBody(SandosJson.encodeToString(StoresResponse.serializer(), stores))
                        path.endsWith("/catalog") -> {
                            catalogRequests += request
                            when {
                                catalogStatus != 200 -> MockResponse().setResponseCode(catalogStatus).setBody("""{"detail":"busy"}""")
                                forcedNotModified > 0 -> MockResponse().setResponseCode(304).setHeader("ETag", etag).also { forcedNotModified-- }
                                request.getHeader("If-None-Match") == etag -> MockResponse().setResponseCode(304).setHeader("ETag", etag)
                                else -> MockResponse().setHeader("ETag", etag)
                                    .setBody(SandosJson.encodeToString(Catalog.serializer(), catalog))
                            }.setBodyDelay(catalogDelayMs, TimeUnit.MILLISECONDS)
                        }
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            server.start()
        }

        val url: String get() = server.url("/").toString()
    }

    private val base = fixture("catalog.json", Catalog.serializer())
    private val a = Backend(bigCatalog("v1"), "\"a-1\"")
    private val b = Backend(base.copy(items = listOf(dish(900, name = "B only"))), "\"b-1\"")
    private var serverUrl = ""
    private lateinit var dir: File
    private lateinit var network: Network

    @Before fun start() {
        a.start()
        b.start()
        serverUrl = a.url
        dir = temp.newFolder("catalog-cache")
        network = Network(MemoryTokenStore(), { serverUrl })
    }

    @After fun stop() {
        a.server.shutdown()
        b.server.shutdown()
    }

    /** A realistically sized menu: 120 dishes with descriptions and modifiers. */
    private fun bigCatalog(tag: String) = base.copy(
        categories = (1..8).map { Category(it, "Category $it", it) },
        items = (1..120).map { id ->
            dish(id, price = 80.0 + id, name = "Dish $id $tag", groups = listOf(spiceGroup, addOnGroup))
                .copy(categoryId = id % 8 + 1, description = "Slow-cooked house special number $id with a crisp finish and fresh herbs.")
        },
    )

    private fun manager(cache: CatalogCache = CatalogCache(dir)) = CatalogSyncManager(network.api, cache, { serverUrl })

    private fun catalogFiles() = dir.listFiles()!!.filter { it.name.startsWith("catalog-") && it.name.endsWith(".json") }

    private val code = "THORAIPAKKAM"

    @Test fun coldStartHydratesNothingThenFetchesAndCaches() = runBlocking {
        val sync = manager()
        assertNull(sync.hydrate(code))
        val result = sync.revalidate(code, null)
        assertTrue(result is SyncResult.Updated)
        val snapshot = result.snapshot!!
        assertEquals(code, snapshot.storeCode)
        assertEquals(120, snapshot.catalog!!.items.size)
        assertEquals("\"a-1\"", snapshot.etag)
        assertFalse(snapshot.fromCache)
        assertNull(a.catalogRequests.single().getHeader("If-None-Match"))
        assertEquals(1, catalogFiles().size)
        assertNotNull(CatalogCache(dir).readCatalog(CatalogCache.serverKey(serverUrl), code))
    }

    @Test fun warmHydrationIsFast() = runBlocking {
        manager().revalidate(code, null)
        manager(CatalogCache(dir)).hydrate(code) // warm the JIT and file system once, like a second launch
        var snapshot: com.sandos.app.data.MenuSnapshot? = null
        // Each try is a new process (nothing held in memory); best of three, so one GC pause or a busy
        // build machine cannot fail the 100 ms budget.
        val ms = (1..3).minOf {
            val fresh = manager(CatalogCache(dir))
            measureTimeMillis { snapshot = runBlocking { fresh.hydrate(code) } }
        }
        assertTrue("hydrate took $ms ms", ms < 100)
        assertEquals(120, snapshot!!.catalog!!.items.size)
        assertEquals(base.todaysOffer, snapshot!!.catalog!!.todaysOffer)
        assertTrue(snapshot!!.fromCache)
        assertEquals(listOf(code), snapshot!!.stores.map { it.code })
        assertTrue(a.catalogRequests.size == 1) // hydrate never touches the network
    }

    @Test fun notModifiedSendsEtagAndKeepsTheCacheAndInstance() = runBlocking {
        val sync = manager()
        sync.revalidate(code, null)
        val shown = sync.hydrate(code)!!
        val file = catalogFiles().single()
        val bytes = file.readBytes()
        val modified = file.lastModified()
        Thread.sleep(20)

        val result = sync.revalidate(code, shown)
        assertTrue(result is SyncResult.NotModified)
        assertEquals("\"a-1\"", a.catalogRequests.last().getHeader("If-None-Match"))
        assertSame(shown.catalog, result.snapshot!!.catalog)
        assertSame(shown.stores, result.snapshot!!.stores)
        assertTrue(file.readBytes().contentEquals(bytes))
        assertEquals(modified, file.lastModified())
        assertFalse(isOfflineFallback(result))
    }

    @Test fun newEtagReplacesTheCache() = runBlocking {
        val sync = manager()
        val first = sync.revalidate(code, null).snapshot
        a.catalog = bigCatalog("v2")
        a.etag = "\"a-2\""
        val result = sync.revalidate(code, first)
        assertTrue(result is SyncResult.Updated)
        assertEquals("\"a-1\"", a.catalogRequests.last().getHeader("If-None-Match"))
        assertEquals("Dish 1 v2", result.snapshot!!.catalog!!.items.first().name)
        val saved = sync.hydrate(code)!!
        assertEquals("\"a-2\"", saved.etag)
        assertEquals("Dish 1 v2", saved.catalog!!.items.first().name)
        assertEquals(1, catalogFiles().size)
    }

    @Test fun networkFailureFallsBackToTheSavedMenu() = runBlocking {
        val sync = manager()
        sync.revalidate(code, null)
        a.down = true
        val result = sync.revalidate(code, null)
        assertTrue(result is SyncResult.Offline)
        assertTrue(isOfflineFallback(result))
        assertEquals(120, result.snapshot!!.catalog!!.items.size)
        assertTrue(result.snapshot!!.fromCache)
        val unreachable = (result as SyncResult.Offline).error
        assertTrue("expected an IO failure but was $unreachable", unreachable is java.io.IOException)
        assertEquals("Can't reach Sandos. Check your connection.", unreachable.userMessage())

        a.down = false
        a.catalogStatus = 503
        val busy = sync.revalidate(code, null)
        assertTrue(isOfflineFallback(busy))
        assertEquals(503, (busy as SyncResult.Offline).error.statusCode())
        assertEquals("busy", busy.error.userMessage())
        a.catalogStatus = 404
        val missing = sync.revalidate(code, null)
        assertTrue(isOfflineFallback(missing))
        assertEquals(404, (missing as SyncResult.Offline).error.statusCode())
        assertEquals("\"a-1\"", sync.hydrate(code)!!.etag) // errors never touch the saved entry
    }

    @Test fun offlineWithNothingSavedCarriesNoSnapshot() = runBlocking {
        a.down = true
        val result = manager().revalidate(code, null)
        assertTrue(result is SyncResult.Offline)
        assertNull(result.snapshot)
        assertFalse(isOfflineFallback(result))
    }

    @Test fun serversNeverShareEntries() = runBlocking {
        val sync = manager()
        sync.revalidate(code, null)
        serverUrl = b.url
        assertNull(sync.hydrate(code))
        val result = sync.revalidate(code, null)
        assertTrue(result is SyncResult.Updated)
        assertNull(b.catalogRequests.single().getHeader("If-None-Match"))
        assertEquals("B only", result.snapshot!!.catalog!!.items.single().name)

        serverUrl = a.url.trimEnd('/').uppercase().replace("HTTP", "http") // same server, different spelling
        assertEquals(120, sync.hydrate(code)!!.catalog!!.items.size)

        val cache = CatalogCache(dir)
        assertTrue(cache.dropOtherServers(CatalogCache.serverKey(b.url)) >= 2)
        assertNull(cache.readCatalog(CatalogCache.serverKey(a.url), code))
        assertNotNull(cache.readCatalog(CatalogCache.serverKey(b.url), code))
    }

    @Test fun corruptEntriesAreIgnoredAndRemoved() = runBlocking {
        val sync = manager()
        sync.revalidate(code, null)
        val file = catalogFiles().single()
        file.writeText(file.readText().take(500)) // a write cut short
        assertNull(sync.hydrate(code))
        assertFalse(file.exists())

        val result = sync.revalidate(code, null)
        assertTrue(result is SyncResult.Updated)
        assertNull(a.catalogRequests.last().getHeader("If-None-Match"))

        catalogFiles().single().writeText("not json at all")
        dir.listFiles()!!.first { it.name.startsWith("stores-") }.writeBytes(byteArrayOf(0, 1, 2))
        assertNull(sync.hydrate(code))
    }

    @Test fun concurrentRevalidationsShareOneRequest() = runBlocking {
        a.catalogDelayMs = 300
        val sync = manager()
        val results = (1..5).map { async { sync.revalidate(code, null) } }.awaitAll()
        assertEquals(1, a.catalogRequests.size)
        assertTrue(results.all { it is SyncResult.Updated })
        a.catalogDelayMs = 0
        sync.revalidate(code, null)
        assertEquals(2, a.catalogRequests.size) // a finished flight is not reused
    }

    @Test fun notModifiedWithoutASavedBodyRetriesWithoutEtag() = runBlocking {
        val sync = manager()
        a.forcedNotModified = 1 // e.g. the cache was wiped while the server still remembers this client
        val result = sync.revalidate(code, null)
        assertTrue(result is SyncResult.Updated)
        assertEquals(2, a.catalogRequests.size)
        assertTrue(a.catalogRequests.all { it.getHeader("If-None-Match") == null })
        assertEquals("\"a-1\"", sync.hydrate(code)!!.etag)
    }

    @Test fun cacheStaysBounded() = runBlocking {
        val cache = CatalogCache(dir, maxCatalogs = 3)
        val key = CatalogCache.serverKey(serverUrl)
        (1..6).forEach { cache.writeCatalog(CachedCatalog(key, "S$it", "e$it", it.toLong(), base)) }
        assertEquals(3, catalogFiles().size)
        assertNotNull(cache.readCatalog(key, "S6"))
        cache.clear()
        assertTrue(dir.listFiles().isNullOrEmpty())
    }
}
