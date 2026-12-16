package com.sandos.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException

/**
 * The free hosting tier puts the backend to sleep when idle; the first request then times out or gets a
 * 502/503/504 from the proxy while the server boots. Those failures mean "the kitchen server is waking up",
 * not "your phone is offline", so the app waits for `/health/ready` and loads again on its own.
 */
fun Throwable.isServerWaking(): Boolean = when (statusCode()) {
    502, 503, 504 -> true
    null -> this is InterruptedIOException && !isDeviceOffline() && !isConnectTimeout()
    else -> false
}

/**
 * A connection that could not even be opened (OkHttp: "failed to connect to … after 8000ms") means the host is
 * unreachable, not asleep: the free tier's proxy always accepts the connection and only the reply is slow.
 */
private fun Throwable.isConnectTimeout(): Boolean =
    message?.let { it.contains("failed to connect", ignoreCase = true) || it.contains("connect timed out", ignoreCase = true) } == true

/** The phone itself has no route to the internet (no DNS, no connection): reported at once, never retried. */
fun Throwable.isDeviceOffline(): Boolean =
    this is UnknownHostException || this is ConnectException || this is NoRouteToHostException

/** How long and how often to poll `/health/ready` while the server wakes. */
data class WakePolicy(
    val budgetMs: Long = 45_000,
    val firstDelayMs: Long = 1_500,
    val maxDelayMs: Long = 6_000,
) {
    /** The waits between polls: doubling from [firstDelayMs], capped at [maxDelayMs], summing to at most [budgetMs]. */
    fun delays(): List<Long> {
        val out = mutableListOf<Long>()
        var wait = firstDelayMs.coerceAtLeast(1)
        var total = 0L
        while (total + wait <= budgetMs) {
            out += wait
            total += wait
            wait = (wait * 2).coerceAtMost(maxDelayMs.coerceAtLeast(1))
        }
        return out
    }
}

/**
 * Polls `/health/ready` with backoff until the server answers ready, the [policy]'s budget runs out, or the
 * phone turns out to be offline. True means the menu can be loaded again. A server too old to have the
 * readiness route (404) is awake by definition.
 */
suspend fun awaitServerReady(
    api: SandosApi,
    policy: WakePolicy = WakePolicy(),
    sleep: suspend (Long) -> Unit = { delay(it) },
): Boolean {
    for (wait in policy.delays()) {
        sleep(wait)
        val ready = try {
            val response = api.healthReady()
            response.body()?.close()
            response.errorBody()?.close()
            response.isSuccessful || response.code() == 404
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (e.isDeviceOffline()) return false
            false
        }
        if (ready) return true
    }
    return false
}
