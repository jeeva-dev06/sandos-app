package com.sandos.app.data

import com.sandos.app.domain.features.MAP_TILE_CACHE_BYTES
import com.sandos.app.domain.features.MAP_TILE_MAX_REQUESTS_PER_HOST
import com.sandos.app.domain.features.MAP_TILE_USER_AGENT
import okhttp3.Cache
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Makes every tile request follow the OpenStreetMap tile usage policy:
 * - replaces OkHttp's default `okhttp/x.y` User-Agent with the app's stable, identifying one
 *   (installed as a network interceptor, so it also covers redirects and conditional revalidations);
 * - never asks the tile servers to skip their caches (`Cache-Control: no-cache` / `Pragma` are dropped);
 * - marks anything other than a 200 as `no-store`, so a 403/429/5xx is never kept in the HTTP cache.
 */
class MapTilePolicyInterceptor(private val userAgent: String = MAP_TILE_USER_AGENT) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()
            .header("User-Agent", userAgent)
            .removeHeader("Pragma")
        val cacheControl = original.header("Cache-Control")
        if (cacheControl != null && (cacheControl.contains("no-cache", true) || cacheControl.contains("no-store", true))) {
            builder.removeHeader("Cache-Control")
        }
        val response = chain.proceed(builder.build())
        if (response.code == 200 || response.code == 304) return response
        return response.newBuilder()
            .header("Cache-Control", "no-store")
            .removeHeader("Expires")
            .removeHeader("ETag")
            .removeHeader("Last-Modified")
            .build()
    }
}

/**
 * The HTTP client used only for map tiles: its own 50 MB disk cache, at most two parallel requests to the
 * tile host, and the policy interceptor above. [cacheDir] is null in tests that need no cache.
 */
fun mapTileHttpClient(cacheDir: File?, userAgent: String = MAP_TILE_USER_AGENT): OkHttpClient {
    val dispatcher = Dispatcher().apply {
        maxRequestsPerHost = MAP_TILE_MAX_REQUESTS_PER_HOST
        maxRequests = MAP_TILE_MAX_REQUESTS_PER_HOST * 2
    }
    return OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .apply { if (cacheDir != null) cache(Cache(cacheDir, MAP_TILE_CACHE_BYTES)) }
        .addNetworkInterceptor(MapTilePolicyInterceptor(userAgent))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}
