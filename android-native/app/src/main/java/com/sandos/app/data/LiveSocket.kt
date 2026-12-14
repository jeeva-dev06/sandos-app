package com.sandos.app.data

import com.sandos.app.domain.ServerUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

fun parseFrame(text: String): LiveFrame? = try {
    SandosJson.decodeFromString(LiveFrame.serializer(), text)
} catch (_: IllegalArgumentException) {
    null
}

fun backoffMillis(attempt: Int): Long = minOf(30_000L, 1_000L shl attempt.coerceIn(0, 5))

/**
 * A reconnecting WebSocket. With a [token] it signs in by header and AUTH frame (`/ws/app`);
 * without one it is anonymous (`/ws/group/{code}`), where close code 1008 means the cart is gone.
 */
class LiveSocket(
    private val client: OkHttpClient,
    private val scope: CoroutineScope,
    private val baseUrl: () -> String,
    private val path: String,
    private val token: (() -> String?)? = null,
    private val onAuthRejected: (String) -> Unit = {},
    private val onConnected: (Boolean) -> Unit = {},
    private val onFrame: (LiveFrame) -> Unit,
) {
    private var socket: WebSocket? = null
    private var retry: Job? = null
    private var attempts = 0
    @Volatile private var stopped = true

    fun start() {
        if (!stopped) return
        stopped = false
        connect()
    }

    fun stop() {
        stopped = true
        retry?.cancel()
        socket?.close(1000, "bye")
        socket = null
        onConnected(false)
    }

    private fun connect() {
        if (stopped) return
        val access = token?.invoke()
        if (token != null && access == null) return scheduleRetry()
        val request = Request.Builder()
            .url(ServerUrl.webSocket(baseUrl(), path))
            .apply { if (access != null) header("Authorization", "Bearer $access") }
            .build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                attempts = 0
                if (access != null) webSocket.send("""{"type":"AUTH","token":"$access"}""")
                onConnected(true)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseFrame(text)?.let(onFrame)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
                lost(code)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = lost(null)

            private fun lost(code: Int?) {
                if (stopped) return
                onConnected(false)
                if (code == 1008) {
                    if (access == null) {
                        stopped = true
                        return
                    }
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) { onAuthRejected(access) }
                }
                scheduleRetry()
            }
        })
    }

    private fun scheduleRetry() {
        if (stopped || retry?.isActive == true) return
        val wait = backoffMillis(attempts++)
        retry = scope.launch {
            delay(wait)
            retry = null
            connect()
        }
    }
}
