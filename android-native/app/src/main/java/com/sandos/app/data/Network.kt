package com.sandos.app.data

import com.sandos.app.domain.ServerUrl
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

private val JSON_TYPE = "application/json".toMediaType()
private const val PLACEHOLDER = "http://sandos.invalid/"

/** Access and refresh tokens. Implementations must persist before returning. */
interface TokenStore {
    fun read(): TokenPair?
    fun write(tokens: TokenPair)
    fun clear()
}

class MemoryTokenStore(private var tokens: TokenPair? = null) : TokenStore {
    @Synchronized override fun read() = tokens
    @Synchronized override fun write(tokens: TokenPair) { this.tokens = tokens }
    @Synchronized override fun clear() { tokens = null }
}

/** Points every request at the currently configured server, so changing it needs no restart. */
class BaseUrlInterceptor(private val baseUrl: () -> String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != "sandos.invalid") return chain.proceed(request)
        val base = (baseUrl().trimEnd('/') + "/").toHttpUrl()
        val url = request.url.newBuilder()
            .scheme(base.scheme)
            .host(base.host)
            .port(base.port)
            .encodedPath(base.encodedPath.trimEnd('/') + request.url.encodedPath)
            .build()
        return chain.proceed(request.newBuilder().url(url).build())
    }
}

/**
 * Requests that carry the customer's access token (and are retried after a refresh on 401): the customer API,
 * and Razorpay checkout, whose create-order and status calls tell the customer's own order from anyone else's
 * by this token alone. Without it the server takes the call for a kiosk's and answers 401 "Not authenticated".
 * The map proxy and the payments config stay anonymous.
 */
internal fun needsAuth(path: String): Boolean = when {
    path.contains("/api/v1/app/") ->
        !path.endsWith("/auth/request-otp") && !path.endsWith("/auth/verify-otp") && !path.endsWith("/auth/refresh")
    path.contains("/api/v1/payments/razorpay/") -> !path.endsWith("/razorpay/webhook")
    else -> false
}

class AuthInterceptor(private val tokens: TokenStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val access = tokens.read()?.accessToken
        if (access == null || !needsAuth(request.url.encodedPath)) return chain.proceed(request)
        return chain.proceed(request.newBuilder().header("Authorization", "Bearer $access").build())
    }
}

/**
 * Renews the session after a 401. The server rotates refresh tokens and revokes the whole family on
 * reuse, so refreshing is single-flight: concurrent 401s wait and then reuse the new access token.
 */
class TokenRefresher(
    private val tokens: TokenStore,
    private val baseUrl: () -> String,
    private val http: OkHttpClient,
    private val onSignedOut: () -> Unit,
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        if (!needsAuth(response.request.url.encodedPath)) return null
        if (response.priorResponse != null) return null // already retried once
        val sent = response.request.header("Authorization")?.removePrefix("Bearer ") ?: return null
        val fresh = refresh(sent) ?: return null
        return response.request.newBuilder().header("Authorization", "Bearer $fresh").build()
    }

    /** Returns a usable access token that differs from [stale], or null when none can be had. */
    @Synchronized
    fun refresh(stale: String): String? {
        val current = tokens.read() ?: return null
        if (current.accessToken != stale) return current.accessToken
        val body = SandosJson.encodeToString(RefreshBody.serializer(), RefreshBody(current.refreshToken))
        val request = Request.Builder()
            .url(baseUrl().trimEnd('/') + "/api/v1/app/auth/refresh")
            .post(body.toRequestBody(JSON_TYPE))
            .build()
        return try {
            http.newCall(request).execute().use { reply ->
                when {
                    reply.isSuccessful -> {
                        val pair = SandosJson.decodeFromString(TokenPair.serializer(), reply.body!!.string())
                        tokens.write(pair)
                        pair.accessToken
                    }
                    reply.code == 401 || reply.code == 403 -> {
                        tokens.clear()
                        onSignedOut()
                        null
                    }
                    else -> null // server trouble: keep the session and try again later
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

class Network(
    private val tokens: TokenStore,
    private val baseUrl: () -> String,
    onSignedOut: () -> Unit = {},
) {
    private val plain = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    val refresher = TokenRefresher(tokens, baseUrl, plain, onSignedOut)

    val client: OkHttpClient = plain.newBuilder()
        .addInterceptor(BaseUrlInterceptor(baseUrl))
        .addInterceptor(AuthInterceptor(tokens))
        .authenticator(refresher)
        .build()

    /** Sockets stay open indefinitely, so they use a client without a read timeout. */
    val socketClient: OkHttpClient = plain.newBuilder().readTimeout(0, TimeUnit.SECONDS).pingInterval(25, TimeUnit.SECONDS).build()

    val api: SandosApi = Retrofit.Builder()
        .baseUrl(PLACEHOLDER)
        .client(client)
        .addConverterFactory(SandosJson.asConverterFactory(JSON_TYPE))
        .build()
        .create(SandosApi::class.java)

    fun mediaUrl(path: String?): String? = ServerUrl.media(baseUrl(), path)
}

class ApiException(val status: Int, message: String) : IOException(message)

/** FastAPI errors carry `detail` as a string or as a list of field problems. */
fun errorDetail(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return try {
        when (val detail = (SandosJson.parseToJsonElement(raw) as? JsonObject)?.get("detail")) {
            is JsonPrimitive -> detail.content
            is JsonArray -> detail.mapNotNull { ((it as? JsonObject)?.get("msg") as? JsonPrimitive)?.content }
                .joinToString("; ").ifBlank { null }
            else -> null
        }
    } catch (_: IllegalArgumentException) {
        null
    }
}

/**
 * The message for an error in the customer's [language]: the server's own `detail` stays as sent, the app's
 * fallbacks (offline, unknown failure) are translated.
 */
fun Throwable.userMessage(language: String): String = clientMessage(language, userMessage())

private val GENERIC_WITH_CODE = Regex("^Something went wrong \\((\\d+)\\)$")

/** Translates the app's own fallback error texts (and string keys) into [language]; anything else is server text. */
fun clientMessage(language: String, text: String): String = when {
    text in com.sandos.app.i18n.Strings.table -> com.sandos.app.i18n.tr(language, text)
    text == "Can't reach Sandos. Check your connection." -> com.sandos.app.i18n.tr(language, "err.offline")
    text == "Something went wrong" -> com.sandos.app.i18n.tr(language, "err.generic")
    else -> GENERIC_WITH_CODE.matchEntire(text)?.let { com.sandos.app.i18n.tr(language, "err.genericCode", "code" to it.groupValues[1]) } ?: text
}

fun Throwable.userMessage(): String = when (this) {
    is ApiException -> message ?: "Something went wrong"
    is HttpException -> errorDetail(response()?.errorBody()?.string()) ?: "Something went wrong (${code()})"
    is IOException -> "Can't reach Sandos. Check your connection."
    else -> "Something went wrong"
}

fun Throwable.statusCode(): Int? = when (this) {
    is ApiException -> status
    is HttpException -> code()
    else -> null
}

/** Turns a non-2xx `Response<ResponseBody>` into an [ApiException]. */
fun <T> retrofit2.Response<T>.orThrow(): retrofit2.Response<T> {
    if (!isSuccessful) throw ApiException(code(), errorDetail(errorBody()?.string()) ?: "Something went wrong (${code()})")
    return this
}
