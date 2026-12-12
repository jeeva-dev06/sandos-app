package com.sandos.app

import com.sandos.app.data.Order
import com.sandos.app.notifications.LiveOrderModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveOrderNotifierTest {
    private fun order(
        status: String,
        fulfillment: String = "DELIVERY",
        pin: String? = null,
        eta: Int? = null,
        token: String = "#A12",
    ) = Order(id = 5, tokenNumber = token, fulfillmentType = fulfillment, status = status, deliveryPin = pin, etaMins = eta)

    private fun content(o: Order, lang: String = "en") = LiveOrderModel.liveContent(o, lang)!!

    @Test fun deliveryStepsMapInOrder() {
        assertEquals(1, content(order("NEW")).step)
        assertEquals(2, content(order("PREPARING")).step)
        assertEquals(3, content(order("READY")).step)
        assertEquals(4, content(order("OUT_FOR_DELIVERY")).step)
        assertEquals(4, content(order("NEW")).max)
    }

    @Test fun deliveryReadyIsPackingAndPickupReadyIsReadyForPickup() {
        assertTrue(content(order("READY")).title.endsWith("Packing"))
        assertTrue(content(order("READY", "SELF_PICKUP")).title.endsWith("Ready for pickup"))
        assertTrue(content(order("READY", "DINE_IN")).title.endsWith("Ready for pickup"))
        assertEquals(3, content(order("READY", "DINE_IN")).step)
    }

    @Test fun stageNamesAndTokenFormatting() {
        assertEquals("Order #A12 · Confirmed", content(order("NEW")).title)
        assertEquals("Order #A12 · Confirmed", content(order("NEW", token = "A12")).title)
        assertTrue(content(order("PREPARING")).title.endsWith("Grilling"))
        assertTrue(content(order("OUT_FOR_DELIVERY")).title.endsWith("Out for delivery"))
    }

    @Test fun pinShownOnlyWhenOutForDeliveryWithValidPin() {
        val shown = content(order("OUT_FOR_DELIVERY", pin = " 4821 "))
        assertEquals("4821", shown.pin)
        assertTrue(shown.text.contains("Delivery PIN: 4821"))
        assertTrue(shown.bigText.contains("Delivery PIN: 4821"))
        assertTrue(shown.bigText.contains("Share this PIN with the rider"))
        assertEquals("123456", content(order("OUT_FOR_DELIVERY", pin = "123456")).pin)
    }

    @Test fun pinHiddenEverywhereElse() {
        assertNull(content(order("OUT_FOR_DELIVERY")).pin)
        assertNull(content(order("OUT_FOR_DELIVERY", pin = "  ")).pin)
        assertNull(content(order("OUT_FOR_DELIVERY", "SELF_PICKUP", pin = "4821")).pin)
        for (status in listOf("NEW", "PREPARING", "READY")) {
            val c = content(order(status, pin = "4821"))
            assertNull(c.pin)
            assertFalse(c.text.contains("4821"))
            assertFalse(c.bigText.contains("4821"))
        }
    }

    @Test fun malformedPinHidden() {
        for (bad in listOf("12", "123", "1234567", "12a4", "12 34", "abcd")) {
            val c = content(order("OUT_FOR_DELIVERY", pin = bad))
            assertNull(bad, c.pin)
            assertFalse(c.text.contains(bad))
        }
    }

    @Test fun terminalStatesDismiss() {
        assertTrue(content(order("COMPLETED")).isTerminal)
        assertTrue(content(order("CANCELLED")).isTerminal)
        assertFalse(content(order("PREPARING")).isTerminal)
        assertNull(LiveOrderModel.liveContent(order("SOMETHING_NEW"), "en"))
    }

    @Test fun etaLinePresentOrAbsent() {
        assertTrue(content(order("PREPARING", eta = 25)).text.contains("Arriving in ~25 min"))
        assertTrue(content(order("PREPARING", "SELF_PICKUP", eta = 12)).text.contains("Ready in ~12 min"))
        assertEquals("Grilling", content(order("PREPARING")).text)
        assertEquals("Grilling", content(order("PREPARING", eta = 0)).text)
        assertEquals("Grilling", content(order("PREPARING", eta = -3)).text)
    }

    @Test fun tamilStringsUsedForTa() {
        val ta = content(order("PREPARING", eta = 10), "ta")
        assertTrue(ta.title.contains("கிரில் ஆகிறது"))
        assertTrue(ta.text.contains("நிமிடத்தில்"))
        assertNotNull(content(order("OUT_FOR_DELIVERY", pin = "4821"), "ta").bigText.takeIf { it.contains("டெலிவரி PIN: 4821") })
    }

    @Test fun shouldAlertOnFirstPostAndOutForDeliveryOnly() {
        val confirmed = content(order("NEW"))
        val grilling = content(order("PREPARING"))
        val packing = content(order("READY"))
        val out = content(order("OUT_FOR_DELIVERY"))
        assertTrue(LiveOrderModel.shouldAlert(null, confirmed))
        assertTrue(LiveOrderModel.shouldAlert(null, grilling))
        assertFalse(LiveOrderModel.shouldAlert(confirmed, grilling))
        assertFalse(LiveOrderModel.shouldAlert(grilling, packing))
        assertFalse(LiveOrderModel.shouldAlert(grilling, content(order("PREPARING", eta = 5))))
        assertTrue(LiveOrderModel.shouldAlert(packing, out))
        assertFalse(LiveOrderModel.shouldAlert(out, content(order("OUT_FOR_DELIVERY", pin = "4821"))))
        assertFalse(LiveOrderModel.shouldAlert(null, content(order("COMPLETED"))))
    }
}
