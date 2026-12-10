package com.sandos.app

import com.sandos.app.data.Quote
import com.sandos.app.data.Store
import com.sandos.app.data.TaxSlab
import com.sandos.app.domain.DeepLink
import com.sandos.app.domain.Schedule
import com.sandos.app.domain.ServerUrl
import com.sandos.app.domain.Validate
import com.sandos.app.domain.afterSnoozeSlot
import com.sandos.app.domain.billRows
import com.sandos.app.domain.clockLabel
import com.sandos.app.domain.countdown
import com.sandos.app.domain.freeDeliveryProgress
import com.sandos.app.domain.normaliseGroupCode
import com.sandos.app.domain.parseDeepLink
import com.sandos.app.domain.parseTime
import com.sandos.app.domain.payable
import com.sandos.app.domain.paymentMethods
import com.sandos.app.domain.rateLabel
import com.sandos.app.domain.rupees
import com.sandos.app.domain.scheduleAllowed
import com.sandos.app.domain.scheduledFor
import com.sandos.app.domain.snoozeOf
import com.sandos.app.domain.taxByRate
import com.sandos.app.domain.timelineIndex
import com.sandos.app.domain.timelineSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CheckoutLogicTest {
    private val now = parseTime("2026-01-10T13:00:00+05:30")!!
    private val paused = Store(id = 1, code = "A", onlineOrdersPausedUntil = "2026-01-10T13:31:00+05:30", onlinePauseReason = "Rush")

    @Test fun rupeesUseIndianGrouping() {
        assertEquals("₹0", rupees(0.0))
        assertEquals("₹999", rupees(999.0))
        assertEquals("₹1,000", rupees(1000.0))
        assertEquals("₹12,34,567.50", rupees(1234567.5))
        assertEquals("-₹65", rupees(-65.0))
    }

    @Test fun countdownFormats() {
        assertEquals("0:00", countdown(-5))
        assertEquals("4:05", countdown(245))
        assertEquals("1:01:01", countdown(3661))
    }

    @Test fun snoozeRunsUntilItsEnd() {
        val snooze = snoozeOf(paused, now)!!
        assertEquals(31 * 60L, snooze.secondsLeft(now))
        assertEquals("Rush", snooze.reason)
        assertNull(snoozeOf(paused, now.plusSeconds(31 * 60L)))
        assertNull(snoozeOf(Store(id = 1, code = "A"), now))
        assertNull(snoozeOf(null, now))
    }

    @Test fun postSnoozeSlotIsAFiveMinuteMarkAfterReopening() {
        val slot = afterSnoozeSlot(snoozeOf(paused, now)!!)
        assertEquals("1:40 PM", clockLabel(slot))
    }

    @Test fun pausedKitchenOnlyAllowsLaterSlots() {
        val snooze = snoozeOf(paused, now)
        assertFalse(scheduleAllowed(Schedule.Asap, snooze, now))
        assertFalse(scheduleAllowed(Schedule.Later(30), snooze, now))
        assertTrue(scheduleAllowed(Schedule.Later(45), snooze, now))
        assertTrue(scheduleAllowed(Schedule.At(afterSnoozeSlot(snooze!!)), snooze, now))
        assertTrue(scheduleAllowed(Schedule.Asap, null, now))
    }

    @Test fun scheduledTimesAreSentInIst() {
        assertNull(scheduledFor(Schedule.Asap, now))
        assertEquals("2026-01-10T13:45:00+05:30", scheduledFor(Schedule.Later(45), now))
        assertEquals("1970-01-01T05:30:00+05:30", scheduledFor(Schedule.At(Instant.EPOCH), now))
    }

    @Test fun billShowsOnlyApplicableRows() {
        val quote = Quote(subtotal = 300.0, offerDiscount = 30.0, deliveryFee = 30.0, cgst = 7.5, sgst = 7.5, grandTotal = 315.0)
        assertEquals(listOf("checkout.itemTotal", "bill.offer", "checkout.deliveryFee", "bill.gst"), billRows(quote).map { it.labelKey })
        assertEquals(-30.0, billRows(quote)[1].amount, 0.0)
        assertEquals(315.0, payable(quote), 0.0)
        assertEquals(15.0, payable(quote.copy(amountPayable = 15.0)), 0.0)
    }

    @Test fun taxSlabsGroupByRate() {
        val grouped = taxByRate(
            listOf(
                TaxSlab("996331", 5.0, 100.0, 2.5, 2.5),
                TaxSlab("996812", 18.0, 40.0, 3.6, 3.6),
                TaxSlab("996333", 5.0, 50.0, 1.25, 1.25),
                TaxSlab("0402", 0.0, 20.0),
            ),
        )
        assertEquals(listOf("0%", "5%", "18%"), grouped.map { rateLabel(it.gstRatePercent) })
        assertEquals(150.0, grouped[1].taxableAmount, 0.0)
        assertEquals("996331, 996333", grouped[1].sacCode)
        assertEquals(3.75, grouped[1].cgst, 0.0)
    }

    @Test fun freeDeliveryProgressIsBounded() {
        assertEquals(0.5f, freeDeliveryProgress(200.0, 400.0), 0f)
        assertEquals(1f, freeDeliveryProgress(500.0, 400.0), 0f)
        assertEquals(1f, freeDeliveryProgress(0.0, 0.0), 0f)
    }

    @Test fun validationMatchesServerRules() {
        assertTrue(Validate.phone("9876543210"))
        assertFalse(Validate.phone("1234567890"))
        assertTrue(Validate.pincode("600097"))
        assertFalse(Validate.pincode("060097"))
        assertTrue(Validate.gstin("33abcde1234f1z5"))
        assertFalse(Validate.gstin("33ABCDE1234F1X5"))
        assertTrue(Validate.table("T-12"))
        assertFalse(Validate.table("table twelve"))
    }

    @Test fun paymentChoicesDependOnFulfilment() {
        assertTrue("COD" in paymentMethods("DELIVERY") && "PAY_AT_PICKUP" !in paymentMethods("DELIVERY"))
        assertTrue("PAY_AT_PICKUP" in paymentMethods("DINE_IN") && "COD" !in paymentMethods("SELF_PICKUP"))
    }

    @Test fun timelineDependsOnFulfilment() {
        assertEquals(5, timelineSteps("DELIVERY").size)
        assertFalse("OUT_FOR_DELIVERY" in timelineSteps("SELF_PICKUP"))
        assertEquals(3, timelineIndex("OUT_FOR_DELIVERY", "DELIVERY"))
        assertEquals(-1, timelineIndex("CANCELLED", "DELIVERY"))
    }

    @Test fun deepLinksRoute() {
        assertEquals(DeepLink.Group("SND-AB12CD"), parseDeepLink("sandos://group/snd-ab12cd"))
        assertEquals(DeepLink.Group("SND-AB12CD"), parseDeepLink("https://sandos.app/group/SND-AB12CD"))
        assertEquals(DeepLink.Referral("SANDOS-XY12"), parseDeepLink("sandos://refer/sandos-xy12"))
        assertEquals(DeepLink.Tracker(42), parseDeepLink("sandos://tracker/42"))
        assertEquals(DeepLink.Track("AbC123_-AbC123_-"), parseDeepLink("https://sandos.app/track/AbC123_-AbC123_-"))
    }

    @Test fun hostileDeepLinksAreRejected() {
        listOf(
            null, "", "sandos://group", "sandos://group/../etc", "https://evil.example/group/SND-AB12CD",
            "sandos://tracker/-1", "sandos://unknown/1", "javascript:alert(1)", "http://sandos.app/tracker/1", "sandos://tracker/ 1",
        ).forEach { assertNull("$it", parseDeepLink(it)) }
    }

    @Test fun groupCodesAreNormalised() {
        assertEquals("SND-AB12CD", normaliseGroupCode(" ab12cd "))
        assertEquals("SND-AB12CD", normaliseGroupCode("snd-ab12cd"))
        assertNull(normaliseGroupCode("??"))
    }

    @Test fun serverUrlsAreValidated() {
        assertEquals("http://192.168.1.6:8000", ServerUrl.normalise(" http://192.168.1.6:8000/ "))
        assertEquals("https://api.example.com/v", ServerUrl.normalise("HTTPS://API.example.com/v/"))
        assertEquals("http://localhost:8000", ServerUrl.normalise("http://localhost:8000"))
        listOf("", "192.168.1.6:8000", "ftp://x.com", "http://999.1.1.1", "http://host:0", "http://a b.com", "http://user@x.com")
            .forEach { assertNull(it, ServerUrl.normalise(it)) }
    }

    @Test fun mediaAndSocketUrlsResolve() {
        assertEquals("ws://10.0.0.1:8000/ws/app", ServerUrl.webSocket("http://10.0.0.1:8000/", "/ws/app"))
        assertEquals("wss://a.com/ws/group/X", ServerUrl.webSocket("https://a.com", "/ws/group/X"))
        assertEquals("http://h:8000/uploads/a.jpg", ServerUrl.media("http://h:8000/", "/uploads/a.jpg"))
        assertEquals("https://cdn/x.png", ServerUrl.media("http://h", "https://cdn/x.png"))
        assertNull(ServerUrl.media("http://h", null))
    }
}
