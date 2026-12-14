package com.sandos.app.domain

import com.sandos.app.data.Catalog
import com.sandos.app.data.DirectSavings
import com.sandos.app.data.KitchenPulse
import com.sandos.app.data.LiveFrame
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.Quote
import com.sandos.app.data.Store

/*
 * Shared v2.2 domain helpers. Each prefers the v4.3 field and falls back to what a v4.2 backend
 * already sends, so the features degrade instead of disappearing.
 */

const val DELAY_APOLOGY_EVENT = "ORDER_DELAY_APOLOGY"

/** The live kitchen pulse for [store]: `kitchen_pulse` when sent, else built from the v4.2 load fields. */
fun kitchenPulseOf(store: Store?, catalog: Catalog? = null): KitchenPulse? {
    catalog?.kitchenPulse?.takeIf { catalog.store.code == store?.code || store == null }?.let { return it }
    store ?: return null
    store.kitchenPulse?.let { return it }
    val eta = store.livePickupEtaMins ?: store.estimatedDeliveryMins ?: return null
    return KitchenPulse(
        activeOrdersCount = store.activeKitchenOrders,
        estimatedPrepMins = eta,
        loadLevel = when (store.liveKitchenLoad.uppercase()) {
            "HIGH", "BUSY" -> "BUSY"
            "MEDIUM", "MODERATE" -> "MODERATE"
            else -> "LOW"
        },
    )
}

/** The direct-ordering saving on a quote: the v4.3 breakdown, or the v4.2 total alone. */
fun directSavingsOf(quote: Quote?): DirectSavings? {
    quote ?: return null
    quote.directSavings?.takeIf { it.totalSaved > 0 }?.let { return it }
    return if (quote.directSavingsVsAggregator > 0) DirectSavings(totalSaved = quote.directSavingsVsAggregator) else null
}

/** A late-order apology to show on the tracker. */
data class DelayApology(val orderId: Int, val amount: Double, val message: String = "")

/** The apology a `/ws/app` frame carries, if it is one. */
fun delayApologyOf(frame: LiveFrame): DelayApology? {
    if (frame.kind != DELAY_APOLOGY_EVENT && frame.eventName != DELAY_APOLOGY_EVENT) return null
    val id = frame.orderId ?: return null
    return DelayApology(id, frame.amount ?: 0.0, frame.messageText.orEmpty())
}

/** The apology recorded on [order] itself (survives an app restart). */
fun delayApologyOf(order: Order?): DelayApology? =
    order?.takeIf { it.delayApologyAmount > 0 }?.let { DelayApology(it.id, it.delayApologyAmount) }

/** A catalog dish by its catalog id (the sku), only while it can be ordered. */
fun orderableDish(items: List<MenuItem>, id: Int): MenuItem? =
    items.firstOrNull { it.id == id && it.isAvailable && it.stockCount != 0 }
