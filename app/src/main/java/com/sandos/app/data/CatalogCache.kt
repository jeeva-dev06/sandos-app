package com.sandos.app.data

import android.content.Context
import com.sandos.app.domain.ServerUrl
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

private const val CACHE_VERSION = 1
private const val STORES_PREFIX = "stores-"
private const val CATALOG_PREFIX = "catalog-"
private const val SUFFIX = ".json"
private const val TEMP_SUFFIX = ".tmp"
private const val STALE_TEMP_MS = 60_000L

/** The branch list last fetched from one server. */
@Serializable
data class CachedStores(
    val serverKey: String,
    val stores: List<Store>,
    val fetchedAtMs: Long,
    val version: Int = CACHE_VERSION,
)

/** One branch's catalog (Today's Offer included) with the `ETag` it was served with. */
@Serializable
data class CachedCatalog(
    val serverKey: String,
    val storeCode: String?,
    val etag: String?,
    val fetchedAtMs: Long,
    val catalog: Catalog,
    val version: Int = CACHE_VERSION,
)

/**
 * On-disk menu cache under [dir], keyed by a hash of the normalised server URL (and the store code
 * for catalogs), so data from one server never answers for another.
 *
 * Writes land in a temp file that is atomically renamed over the entry; a corrupt or partial entry
 * reads as a miss and is deleted. All file access is serialised by one [Mutex]. At most
 * [maxCatalogs] catalogs and [maxServers] branch lists are kept, newest first.
 */
class CatalogCache(
    private val dir: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val maxCatalogs: Int = 6,
    private val maxServers: Int = 3,
) {
    private val lock = Mutex()

    suspend fun readStores(serverKey: String): CachedStores? = access {
        read(storesFile(serverKey), CachedStores.serializer())
            ?.takeIf { it.version == CACHE_VERSION && it.serverKey == serverKey }
    }

    suspend fun writeStores(serverKey: String, stores: List<Store>, fetchedAtMs: Long) = access {
        val file = storesFile(serverKey)
        write(file, CachedStores.serializer(), CachedStores(serverKey, stores, fetchedAtMs))
        trim(STORES_PREFIX, maxServers, keep = file)
    }

    suspend fun readCatalog(serverKey: String, storeCode: String?): CachedCatalog? = access {
        read(catalogFile(serverKey, storeCode), CachedCatalog.serializer())
            ?.takeIf { it.version == CACHE_VERSION && it.serverKey == serverKey && it.storeCode == storeCode }
    }

    suspend fun writeCatalog(entry: CachedCatalog) = access {
        val file = catalogFile(entry.serverKey, entry.storeCode)
        write(file, CachedCatalog.serializer(), entry.copy(version = CACHE_VERSION))
        trim(CATALOG_PREFIX, maxCatalogs, keep = file)
    }

    /** Housekeeping after a server switch: deletes every entry not belonging to [serverKey]. Returns the count. */
    suspend fun dropOtherServers(serverKey: String): Int = access {
        entries().filter { !it.name.startsWith("$STORES_PREFIX$serverKey") && !it.name.startsWith("$CATALOG_PREFIX$serverKey-") }
            .count { it.delete() }
    }

    suspend fun clear() = access {
        dir.listFiles()?.forEach { it.delete() }
        Unit
    }

    private suspend fun <T> access(block: () -> T): T = withContext(io) { lock.withLock { block() } }

    private fun storesFile(serverKey: String) = File(dir, "$STORES_PREFIX$serverKey$SUFFIX")

    private fun catalogFile(serverKey: String, storeCode: String?) =
        File(dir, "$CATALOG_PREFIX$serverKey-${hash(storeCode ?: "")}$SUFFIX")

    private fun entries(): List<File> = dir.listFiles()?.filter { it.isFile } ?: emptyList()

    private fun <T> read(file: File, serializer: KSerializer<T>): T? {
        if (!file.isFile) return null
        return try {
            SandosJson.decodeFromString(serializer, String(Files.readAllBytes(file.toPath()), Charsets.UTF_8))
        } catch (_: Exception) {
            file.delete() // corrupt, partial or from an incompatible build: a miss, never a crash
            null
        }
    }

    private fun <T> write(file: File, serializer: KSerializer<T>, value: T) {
        dir.mkdirs()
        val temp = File.createTempFile(file.nameWithoutExtension, TEMP_SUFFIX, dir)
        try {
            FileOutputStream(temp).use { out ->
                out.write(SandosJson.encodeToString(serializer, value).toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temp.delete()
        }
    }

    /** Keeps the newest [max] entries with [prefix] (always [keep]) and sweeps abandoned temp files. */
    private fun trim(prefix: String, max: Int, keep: File) {
        val all = entries()
        val now = System.currentTimeMillis()
        all.filter { it.name.endsWith(TEMP_SUFFIX) && now - it.lastModified() > STALE_TEMP_MS }.forEach { it.delete() }
        all.filter { it.name.startsWith(prefix) && it.name.endsWith(SUFFIX) && it != keep }
            .sortedByDescending { it.lastModified() }
            .drop((max - 1).coerceAtLeast(0))
            .forEach { it.delete() }
    }

    companion object {
        /** The app's cache in `filesDir/catalog-cache`. */
        fun from(context: Context) = CatalogCache(File(context.filesDir, "catalog-cache"))

        /** A stable file-name-safe key for a server base URL; equivalent spellings share a key. */
        fun serverKey(baseUrl: String): String =
            hash(ServerUrl.normalise(baseUrl) ?: baseUrl.trim().trimEnd('/').lowercase())

        private fun hash(value: String): String =
            MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
                .take(8).joinToString("") { "%02x".format(it) }
    }
}
