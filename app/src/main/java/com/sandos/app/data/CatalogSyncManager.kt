package com.sandos.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import retrofit2.HttpException

/**
 * What the menu screen renders: the branch list plus the chosen branch's catalog, tagged with the
 * server it came from. [fromCache] is true when the catalog was read from disk rather than the latest response.
 */
data class MenuSnapshot(
    val serverKey: String,
    val storeCode: String?,
    val stores: List<Store>,
    val catalog: Catalog?,
    val etag: String?,
    val fetchedAtMs: Long,
    val fromCache: Boolean,
)

sealed interface SyncResult {
    val snapshot: MenuSnapshot?

    /** A fresh catalog arrived and is now cached. */
    data class Updated(override val snapshot: MenuSnapshot) : SyncResult

    /** The cached catalog is still current (304); its instance is reused when the caller already holds it. */
    data class NotModified(override val snapshot: MenuSnapshot) : SyncResult

    /** The server could not be used; [snapshot] is the saved menu for this server and branch, if any. */
    data class Offline(override val snapshot: MenuSnapshot?, val error: Throwable) : SyncResult
}

/** True when the screen should show the "Offline · showing saved menu" pill. */
fun isOfflineFallback(result: SyncResult): Boolean = result is SyncResult.Offline && result.snapshot?.catalog != null

/**
 * Stale-while-revalidate menu loading: [hydrate] serves the saved menu instantly, [revalidate] then
 * checks the server with `If-None-Match` and only downloads the catalog when it changed.
 * Concurrent revalidations of the same server and branch share one round trip.
 */
class CatalogSyncManager(
    private val api: SandosApi,
    private val cache: CatalogCache,
    private val serverUrl: () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val inFlight = HashMap<String, Deferred<SyncResult>>()

    /** The key of the server currently configured; results carrying another key are stale. */
    fun currentServerKey(): String = CatalogCache.serverKey(serverUrl())

    /** The saved menu for the current server, without touching the network; null when nothing usable is cached. */
    suspend fun hydrate(preferredStoreCode: String?): MenuSnapshot? = withContext(io) {
        val key = currentServerKey()
        val stores = cache.readStores(key)?.stores.orEmpty()
        val code = pickStore(stores, preferredStoreCode) ?: preferredStoreCode
        snapshotOf(key, stores, cache.readCatalog(key, code))
    }

    /** Refreshes from the server. Never throws except for cancellation of the caller. */
    suspend fun revalidate(preferredStoreCode: String?, current: MenuSnapshot?): SyncResult {
        val key = currentServerKey()
        val flightKey = "$key|${preferredStoreCode.orEmpty()}"
        val flight = synchronized(inFlight) {
            inFlight[flightKey]?.takeIf { it.isActive } ?: scope.async { fetch(key, preferredStoreCode, current) }.also { job ->
                inFlight[flightKey] = job
                job.invokeOnCompletion { synchronized(inFlight) { if (inFlight[flightKey] === job) inFlight.remove(flightKey) } }
            }
        }
        return adopt(flight.await(), current)
    }

    private suspend fun fetch(key: String, preferred: String?, current: MenuSnapshot?): SyncResult {
        val savedStores = cache.readStores(key)?.stores.orEmpty()
        val stores = try {
            api.stores().stores
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No branch list means no catalog either; fail fast instead of waiting out a second timeout.
            val code = pickStore(savedStores, preferred) ?: preferred
            return SyncResult.Offline(fallback(key, savedStores, code, current), e)
        }
        quietly { cache.writeStores(key, stores, clock()) }
        val code = pickStore(stores, preferred)
        val saved = cache.readCatalog(key, code)
        return try {
            var response = api.catalogConditional(code, saved?.etag)
            if (response.code() == 304 && saved != null) {
                return SyncResult.NotModified(saved.snapshot(key, stores))
            }
            if (response.code() == 304) response = api.catalogConditional(code, null) // cache wiped meanwhile
            val catalog = response.body()
            if (!response.isSuccessful || catalog == null) {
                return SyncResult.Offline(fallback(key, stores, code, current), HttpException(response))
            }
            val entry = CachedCatalog(key, code, response.headers()["ETag"], clock(), catalog)
            quietly { cache.writeCatalog(entry) } // a full disk must not hide a fresh menu
            SyncResult.Updated(entry.snapshot(key, stores, fromCache = false))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncResult.Offline(fallback(key, stores, code, current), e)
        }
    }

    /** The saved menu, or what the caller is showing when it belongs to the same server and branch. */
    private suspend fun fallback(key: String, stores: List<Store>, code: String?, current: MenuSnapshot?): MenuSnapshot? =
        snapshotOf(key, stores, cache.readCatalog(key, code))
            ?: current?.takeIf { it.serverKey == key && it.storeCode == code && it.catalog != null }?.copy(fromCache = true)

    /** Hands each caller its own instances back when nothing changed, so the UI sees no update. */
    private fun adopt(result: SyncResult, current: MenuSnapshot?): SyncResult {
        val fresh = result.snapshot ?: return result
        if (current == null || current.serverKey != fresh.serverKey || current.storeCode != fresh.storeCode) return result
        val stores = if (current.stores == fresh.stores) current.stores else fresh.stores
        val sameCatalog = current.catalog != null && current.etag == fresh.etag &&
            (result is SyncResult.NotModified || (result is SyncResult.Offline && current.fetchedAtMs == fresh.fetchedAtMs))
        val catalog = if (sameCatalog) current.catalog else fresh.catalog
        return when (result) {
            is SyncResult.Updated -> result.copy(snapshot = fresh.copy(stores = stores))
            is SyncResult.NotModified -> result.copy(snapshot = fresh.copy(stores = stores, catalog = catalog))
            is SyncResult.Offline -> result.copy(snapshot = fresh.copy(stores = stores, catalog = catalog))
        }
    }

    private fun snapshotOf(key: String, stores: List<Store>, entry: CachedCatalog?): MenuSnapshot? = entry?.snapshot(key, stores)

    private fun CachedCatalog.snapshot(key: String, stores: List<Store>, fromCache: Boolean = true) =
        MenuSnapshot(key, storeCode, stores, catalog, etag, fetchedAtMs, fromCache)

    /** Cache writes are best effort; only cancellation escapes. */
    private suspend fun quietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    companion object {
        /** The same choice the menu has always made: the saved branch when it still exists, else the first. */
        fun pickStore(stores: List<Store>, preferred: String?): String? =
            stores.firstOrNull { it.code == preferred }?.code ?: stores.firstOrNull()?.code
    }
}
