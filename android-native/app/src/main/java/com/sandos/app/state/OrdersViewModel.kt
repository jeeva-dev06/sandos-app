package com.sandos.app.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sandos.app.data.ArrivalBody
import com.sandos.app.data.CancelBody
import com.sandos.app.data.LiveFrame
import com.sandos.app.data.MessageBody
import com.sandos.app.data.Order
import com.sandos.app.data.OrderMessage
import com.sandos.app.data.PublicTrack
import com.sandos.app.data.ReviewBody
import com.sandos.app.data.SupportBody
import com.sandos.app.data.orThrow
import com.sandos.app.data.userMessage
import com.sandos.app.domain.ACTIVE_STATUSES
import com.sandos.app.domain.DelayApology
import com.sandos.app.domain.delayApologyOf
import com.sandos.app.domain.features.RIDER_POLL_MS
import com.sandos.app.domain.features.riderFixOf
import com.sandos.app.domain.features.withRiderFix
import com.sandos.app.i18n.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class OrdersState(
    val orders: List<Order> = emptyList(),
    val loading: Boolean = false,
    val current: Order? = null,
    val messages: List<OrderMessage> = emptyList(),
    val presets: List<String> = emptyList(),
    val live: Boolean = false,
    val track: PublicTrack? = null,
    /** Late-order apologies received live, by order id (the order's own fields cover restarts). */
    val apologies: Map<Int, DelayApology> = emptyMap(),
    /** Live `/ws/app` transition timestamps per orderId -> (status -> IST/ISO timestamp). */
    val transitions: Map<Int, Map<String, String>> = emptyMap(),
) {
    /** The apology to show for [orderId]: the live frame, else what the order itself records. */
    fun apologyFor(orderId: Int): DelayApology? =
        apologies[orderId] ?: delayApologyOf(current?.takeIf { it.id == orderId } ?: orders.firstOrNull { it.id == orderId })
}

class OrdersViewModel(private val deps: Deps) : ViewModel() {
    private val mutable = MutableStateFlow(OrdersState())
    val state: StateFlow<OrdersState> = mutable
    private var polling: Job? = null

    fun clear() {
        stopTracking()
        mutable.value = OrdersState()
    }

    fun load() {
        if (!deps.signedIn.value) return clear()
        mutable.update { it.copy(loading = true) }
        viewModelScope.safely(deps, onError = { e ->
            mutable.update { it.copy(loading = false) }
            deps.notice.value = e.userMessage(deps.prefs.value.language)
        }) {
            val reply = deps.api.orders()
            mutable.update { it.copy(orders = reply.orders, loading = false) }
        }
    }

    fun setLive(connected: Boolean) = mutable.update { it.copy(live = connected) }

    /** Loads one order and keeps polling it while it is in progress (a fallback for the live socket). */
    fun track(orderId: Int) {
        polling?.cancel()
        if (mutable.value.current?.id != orderId) {
            mutable.update { s -> s.copy(current = s.orders.firstOrNull { it.id == orderId }, messages = emptyList()) }
        }
        polling = viewModelScope.launch {
            var first = true
            while (isActive) {
                refresh(orderId, reportErrors = first)
                first = false
                val status = mutable.value.current?.status
                if (status != null && status !in ACTIVE_STATUSES) break
                val lite = deps.featurePrefs.value.basementLiteOverride == true
                val delayMs = when {
                    // v3.4.0: while the rider is on the way, poll every ~3 s as the socket's fallback.
                    status == "OUT_FOR_DELIVERY" -> if (lite) 10_000L else RIDER_POLL_MS
                    mutable.value.live && lite -> 45_000L
                    mutable.value.live -> 30_000L
                    lite -> 15_000L
                    else -> 8_000L
                }
                delay(delayMs)
            }
        }
    }

    fun stopTracking() {
        polling?.cancel()
        polling = null
    }

    private suspend fun refresh(orderId: Int, reportErrors: Boolean) {
        try {
            apply(deps.api.order(orderId).order)
            val reply = deps.api.messages(orderId)
            mutable.update { it.copy(messages = reply.messages, presets = reply.presets) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (reportErrors || !e.quietOnLoad()) deps.notice.value = e.userMessage(deps.prefs.value.language)
        }
    }

    private fun apply(order: Order) = mutable.update { s ->
        val existing = s.transitions[order.id].orEmpty()
        val stamp = order.updatedAtIst ?: order.packingVerifiedAtIst ?: order.createdAtIst ?: com.sandos.app.domain.toIstIso(java.time.Instant.now())
        val nextTransitions = if (order.status !in existing) existing + (order.status to stamp) else existing
        s.copy(
            current = if (s.current == null || s.current.id == order.id) order.copy(review = order.review ?: s.current?.review) else s.current,
            orders = s.orders.map { if (it.id == order.id) order else it },
            transitions = s.transitions + (order.id to nextTransitions),
        )
    }

    /** Applies one `/ws/app` frame. Returns the apology it carried, if any, so the caller can refresh the wallet. */
    fun onFrame(frame: LiveFrame): DelayApology? {
        delayApologyOf(frame)?.let { apology ->
            mutable.update { s -> s.copy(apologies = s.apologies + (apology.orderId to apology)) }
            return apology
        }
        val order = frame.order
        val message = frame.orderMessage
        if (order == null && frame.kind == "RIDER_LOCATION") {
            applyRiderFix(frame)
            return null
        }
        when {
            order != null && mutable.value.current?.id == order.id -> apply(order)
            order != null -> mutable.update { s -> s.copy(orders = s.orders.map { if (it.id == order.id) order else it }) }
            frame.kind == "ORDER_MESSAGE" && message != null && mutable.value.current?.id == frame.orderId ->
                mutable.update { s -> if (s.messages.any { it.id == message.id }) s else s.copy(messages = s.messages + message) }
        }
        return null
    }

    /** A bare RIDER_LOCATION frame (no order inside): move the rider on the tracked order straight away. */
    private fun applyRiderFix(frame: LiveFrame) {
        val id = frame.orderId ?: return
        val fixed = riderFixOf(frame) ?: return
        mutable.update { s ->
            fun moved(o: Order) = if (o.id == id) withRiderFix(o, fixed, frame.etaMins) else o
            s.copy(current = s.current?.let(::moved), orders = s.orders.map(::moved))
        }
    }

    private fun act(orderId: Int, done: String? = null, block: suspend () -> Unit) {
        viewModelScope.safely(deps) {
            block()
            refresh(orderId, reportErrors = false)
            if (done != null) deps.notice.value = done
        }
    }

    /**
     * Cancels while the kitchen has not started (backend: kds_status NEW, upcoming pre-orders included).
     * A refusal (409: the kitchen already started it) is shown, and the order is reloaded so the screen stops
     * offering a cancel that can no longer work.
     */
    fun cancel(orderId: Int, reason: String? = null) {
        viewModelScope.safely(deps, onError = { e ->
            deps.notice.value = e.userMessage(deps.prefs.value.language)
            viewModelScope.launch { refresh(orderId, reportErrors = false) }
        }) {
            apply(deps.api.cancelOrder(orderId, CancelBody(reason)).order)
            deps.notice.value = tr(deps.prefs.value.language, "tracker.cancelled")
        }
    }
    fun arrival(orderId: Int, signal: String, done: String) = act(orderId, done) { apply(deps.api.arrival(orderId, ArrivalBody(signal)).order) }
    fun send(orderId: Int, text: String) {
        val body = text.trim().take(240)
        if (body.isNotEmpty()) act(orderId) { deps.api.sendMessage(orderId, MessageBody(body)).orThrow() }
    }
    fun support(orderId: Int, body: SupportBody, done: String) = act(orderId, done) { deps.api.support(orderId, body).orThrow() }
    fun review(orderId: Int, body: ReviewBody, done: String) = act(orderId, done) { deps.api.review(orderId, body).orThrow() }

    /** Silent refresh used when returning from an external UPI payment app (#29). */
    fun refreshOnce(orderId: Int) {
        viewModelScope.launch { refresh(orderId, reportErrors = false) }
    }

    fun publicTrack(token: String) {
        mutable.update { it.copy(track = null) }
        viewModelScope.safely(deps) {
            val view = deps.api.publicTrack(token)
            mutable.update { it.copy(track = view) }
        }
    }

    /** Streams the GST invoice into [target]; [onReady] runs once the file is complete. */
    fun invoice(orderId: Int, target: java.io.File, onReady: (java.io.File) -> Unit) {
        viewModelScope.safely(deps) {
            val body = deps.api.invoice(orderId).orThrow().body() ?: return@safely
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                target.parentFile?.mkdirs()
                body.use { source -> target.outputStream().use { source.byteStream().copyTo(it) } }
            }
            onReady(target)
        }
    }

    /**
     * #51 Downloads every non-cancelled invoice PDF in the selected month into one ZIP bundle.
     * Invoices the server refuses are counted and reported, never silently left out.
     */
    fun exportMonthlyGstBundle(
        orders: List<Order>,
        targetZip: java.io.File,
        onReady: (java.io.File, Int) -> Unit,
        onFinished: () -> Unit = {},
        onFailed: (failed: Int, total: Int, message: String) -> Unit = { failed, total, message ->
            deps.notice.value = tr(deps.prefs.value.language, "gstBundle.partial", "failed" to failed, "total" to total, "reason" to message)
        },
    ) {
        if (orders.isEmpty()) {
            onFinished()
            return
        }
        viewModelScope.safely(deps, onError = { e ->
            onFinished()
            deps.notice.value = e.userMessage(deps.prefs.value.language)
        }) {
            var count = 0
            var failed = 0
            var lastError = ""
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                targetZip.parentFile?.mkdirs()
                targetZip.delete()
                // Opened on the first invoice: a ZIP with no entries cannot be closed.
                var zip: java.util.zip.ZipOutputStream? = null
                try {
                    orders.forEach { order ->
                        val body = try {
                            deps.api.invoice(order.id).orThrow().body() ?: throw java.io.IOException("Empty invoice")
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failed++
                            lastError = e.userMessage(deps.prefs.value.language)
                            return@forEach
                        }
                        val out = zip ?: java.util.zip.ZipOutputStream(targetZip.outputStream().buffered()).also { zip = it }
                        val tokenClean = order.tokenNumber.removePrefix("#").replace(Regex("[^A-Za-z0-9_-]"), "")
                        out.putNextEntry(java.util.zip.ZipEntry("sandos-invoice-$tokenClean-${order.id}.pdf"))
                        body.use { src -> src.byteStream().copyTo(out) }
                        out.closeEntry()
                        count++
                    }
                } finally {
                    zip?.close()
                }
            }
            onFinished()
            if (failed > 0) onFailed(failed, orders.size, lastError)
            if (count > 0) onReady(targetZip, count)
        }
    }
}
