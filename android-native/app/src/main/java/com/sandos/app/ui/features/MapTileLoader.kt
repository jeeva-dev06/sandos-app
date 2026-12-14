package com.sandos.app.ui.features

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ImageRequest
import com.sandos.app.data.mapTileHttpClient
import com.sandos.app.domain.features.MAP_TILE_CACHE_BYTES
import com.sandos.app.domain.features.MAP_TILE_HTTP_CACHE_DIR
import com.sandos.app.domain.features.MAP_TILE_IMAGE_CACHE_DIR
import com.sandos.app.domain.features.MAP_TILE_USER_AGENT
import com.sandos.app.domain.features.MapTile
import java.io.File

/**
 * The one image loader for OpenStreetMap tiles, kept apart from dish photos: a policy-compliant OkHttp client
 * (identifying User-Agent, two requests at a time, 50 MB HTTP cache) plus a 50 MB Coil disk cache that honours
 * the tile server's Cache-Control, so a tile seen once is not downloaded again on every order poll.
 */
object MapTileLoader {
    @Volatile private var loader: ImageLoader? = null

    fun get(context: Context): ImageLoader = loader ?: synchronized(this) {
        loader ?: build(context.applicationContext).also { loader = it }
    }

    private fun build(context: Context): ImageLoader {
        val cacheRoot = context.cacheDir
        return ImageLoader.Builder(context)
            .okHttpClient { mapTileHttpClient(File(cacheRoot, MAP_TILE_HTTP_CACHE_DIR)) }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheRoot, MAP_TILE_IMAGE_CACHE_DIR))
                    .maxSizeBytes(MAP_TILE_CACHE_BYTES)
                    .build()
            }
            .memoryCache { MemoryCache.Builder(context).maxSizePercent(0.08).build() }
            .respectCacheHeaders(true)
            .build()
    }

    /** A tile request with a versioned cache key, so tiles cached by older app versions are never reused. */
    fun request(context: Context, tile: MapTile): ImageRequest = ImageRequest.Builder(context)
        .data(tile.url)
        .addHeader("User-Agent", MAP_TILE_USER_AGENT)
        .diskCacheKey(tile.cacheKey)
        .memoryCacheKey(tile.cacheKey)
        .crossfade(160)
        .build()
}
