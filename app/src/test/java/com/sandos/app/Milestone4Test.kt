package com.sandos.app

import com.sandos.app.data.MenuItem
import com.sandos.app.data.Offer
import com.sandos.app.data.Order
import com.sandos.app.data.Store
import com.sandos.app.data.features.GiftVoucherRecord
import com.sandos.app.data.features.LunchScheduleConfig
import com.sandos.app.domain.IST
import com.sandos.app.domain.features.ChennaiWeatherMood
import com.sandos.app.domain.features.appendCurbsideNote
import com.sandos.app.domain.features.availableInvoiceMonths
import com.sandos.app.domain.features.buildKitchenHygieneProof
import com.sandos.app.domain.features.bulkCateringDiscountPercent
import com.sandos.app.domain.features.bulkCateringEstimatedSaving
import com.sandos.app.domain.features.canModifyLunchDrop
import com.sandos.app.domain.features.canUseDineInRunningTab
import com.sandos.app.domain.features.formatCurbsideTag
import com.sandos.app.domain.features.formatGiftVoucherShareText
import com.sandos.app.domain.features.generateGiftVoucherCode
import com.sandos.app.domain.features.generateMealPlannerSlots
import com.sandos.app.domain.features.gstZipFilename
import com.sandos.app.domain.features.happyHourDiscountPercent
import com.sandos.app.domain.features.isBasementLiteActive
import com.sandos.app.domain.features.isBulkCateringEligible
import com.sandos.app.domain.features.isHappyHourWindow
import com.sandos.app.domain.features.isLunchDropSkipped
import com.sandos.app.domain.features.isNightOwlWindow
import com.sandos.app.domain.features.nextLunchDropDate
import com.sandos.app.domain.features.nightOwlBoxPrice
import com.sandos.app.domain.features.nightOwlCandidates
import com.sandos.app.domain.features.ordersInMonth
import com.sandos.app.domain.features.redeemVoucherInList
import com.sandos.app.domain.features.resolveWeatherMood
import com.sandos.app.domain.features.runningTabEstimatedTax
import com.sandos.app.domain.features.sourcingForDish
import com.sandos.app.domain.features.weatherShelfDishes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime

class Milestone4Test {

    @Test
    fun `42 office lunch schedules weekdays and enforces 11 am ist cutoff`() {
        val fridayMorning = ZonedDateTime.of(2026, 12, 11, 10, 15, 0, 0, IST)
        val fridayDrop = nextLunchDropDate(fridayMorning)
        assertEquals(LocalDate.of(2026, 12, 11), fridayDrop)
        assertTrue(canModifyLunchDrop(fridayDrop, fridayMorning))

        val fridayAfternoon = ZonedDateTime.of(2026, 12, 11, 11, 30, 0, 0, IST)
        val mondayDrop = nextLunchDropDate(fridayAfternoon)
        assertEquals(DayOfWeek.MONDAY, mondayDrop.dayOfWeek)
        assertFalse(canModifyLunchDrop(LocalDate.of(2026, 12, 11), fridayAfternoon))
        assertTrue(canModifyLunchDrop(mondayDrop, fridayAfternoon))

        val cfg = LunchScheduleConfig(enabled = true, skippedIsoDate = mondayDrop.toString())
        assertTrue(isLunchDropSkipped(cfg, mondayDrop))
    }

    @Test
    fun `43 corporate bulk catering unlocks 10 and 15 percent tiers`() {
        assertFalse(isBulkCateringEligible(9))
        assertEquals(0, bulkCateringDiscountPercent(9))

        assertTrue(isBulkCateringEligible(10))
        assertEquals(10, bulkCateringDiscountPercent(10))
        assertEquals(200.0, bulkCateringEstimatedSaving(2000.0, 10), 0.01)

        assertEquals(15, bulkCateringDiscountPercent(25))
        assertEquals(750.0, bulkCateringEstimatedSaving(5000.0, 25), 0.01)
    }

    @Test
    fun `44 happy hour triggers during 230 to 530 pm ist or matching offer`() {
        val hhTime = ZonedDateTime.of(2026, 12, 12, 15, 0, 0, 0, IST)
        val peakDinner = ZonedDateTime.of(2026, 12, 12, 20, 0, 0, 0, IST)
        assertTrue(isHappyHourWindow(hhTime, "MODERATE"))
        assertFalse(isHappyHourWindow(peakDinner, "LOW"))
        val offer = Offer(id = 1, code = "HH20", isActive = true, happyHourStart = 19, happyHourEnd = 21)
        assertTrue(isHappyHourWindow(peakDinner, "BUSY", listOf(offer)))

        val item = MenuItem(id = 1, name = "Crispy Chicken Sando", price = 220.0)
        assertEquals(15, happyHourDiscountPercent(item))
    }

    @Test
    fun `45 meal planner builds today and tomorrow 30-min grid slots`() {
        val morning = ZonedDateTime.of(2026, 12, 12, 10, 0, 0, 0, IST)
        val slots = generateMealPlannerSlots(morning)
        assertTrue(slots.any { !it.isTomorrow })
        assertTrue(slots.any { it.isTomorrow })
        assertTrue(slots.all { it.instant.isAfter(morning.toInstant()) })
    }

    @Test
    fun `46 curbside tag formats only for self pickup`() {
        assertEquals("[Curbside: TN 09 Black Creta]", formatCurbsideTag("TN 09 Black Creta"))
        assertEquals(
            "Gate 2 · [Curbside: Blue Activa]",
            appendCurbsideNote("Gate 2", "SELF_PICKUP", "Blue Activa"),
        )
        assertEquals("Gate 2", appendCurbsideNote("Gate 2", "DELIVERY", "Blue Activa"))
    }

    @Test
    fun `47 weather shelf selects hot coolers vs rainy comfort`() {
        val afternoon = ZonedDateTime.of(2026, 12, 12, 13, 0, 0, 0, IST)
        assertEquals(ChennaiWeatherMood.HOT, resolveWeatherMood(afternoon, null, false))
        assertEquals(ChennaiWeatherMood.RAINY, resolveWeatherMood(afternoon, "RAINY", false))

        val items = listOf(
            MenuItem(id = 1, name = "Mango Cooler", price = 110.0),
            MenuItem(id = 2, name = "Hot Flaky Parotta Sando", price = 190.0),
        )
        assertEquals(listOf(1), weatherShelfDishes(items, ChennaiWeatherMood.HOT).map { it.id })
        assertEquals(listOf(2), weatherShelfDishes(items, ChennaiWeatherMood.RAINY).map { it.id })
    }

    @Test
    fun `48 dine in open running tab eligibility and gst estimate`() {
        val dineIn = Order(id = 10, fulfillmentType = "DINE_IN", status = "PREPARING", subtotal = 1000.0)
        val delivery = Order(id = 11, fulfillmentType = "DELIVERY", status = "PREPARING", subtotal = 1000.0)
        assertTrue(canUseDineInRunningTab(dineIn))
        assertFalse(canUseDineInRunningTab(delivery))
        assertEquals(50.0, runningTabEstimatedTax(1000.0), 0.01)
    }

    @Test
    fun `49 night owl zero waste box activates in final 45 mins or demo mode`() {
        val before = ZonedDateTime.of(2026, 12, 12, 22, 10, 0, 0, IST)
        val active = ZonedDateTime.of(2026, 12, 12, 22, 20, 0, 0, IST)
        assertFalse(isNightOwlWindow(23, before, false))
        assertTrue(isNightOwlWindow(23, active, false))
        assertTrue(isNightOwlWindow(23, before, true))
        assertEquals(130.0, nightOwlBoxPrice(200.0), 0.01)

        val candidates = nightOwlCandidates(
            listOf(
                MenuItem(id = 1, name = "Mini Dip", price = 40.0),
                MenuItem(id = 2, name = "Smoked Chicken Sando", price = 240.0, isBestseller = true),
            ),
        )
        assertEquals(listOf(2), candidates.map { it.id })
    }

    @Test
    fun `50 basement lite activates on manual override or sub-450kbps network`() {
        assertTrue(isBasementLiteActive(override = true, downlinkKbps = 50_000, isMetered = false))
        assertFalse(isBasementLiteActive(override = false, downlinkKbps = 120, isMetered = true))
        assertTrue(isBasementLiteActive(override = null, downlinkKbps = 320, isMetered = false))
        assertFalse(isBasementLiteActive(override = null, downlinkKbps = 12_000, isMetered = false))
    }

    @Test
    fun `51 monthly corporate gst bundle filters non-cancelled month orders`() {
        val orders = listOf(
            Order(id = 1, status = "COMPLETED", createdAtIst = "2026-12-04T12:30:00+05:30"),
            Order(id = 2, status = "CANCELLED", createdAtIst = "2026-12-05T12:30:00+05:30"),
            Order(id = 3, status = "COMPLETED", createdAtIst = "2026-11-19T12:30:00+05:30"),
        )
        val dec = YearMonth.of(2026, 12)
        assertEquals(listOf(1), ordersInMonth(orders, dec).map { it.id })
        assertEquals("sandos-gst-2026-12.zip", gstZipFilename(dec))
        val months = availableInvoiceMonths(orders, ZonedDateTime.of(2026, 12, 12, 10, 0, 0, 0, IST))
        assertTrue(dec in months && YearMonth.of(2026, 11) in months)
    }

    @Test
    fun `52 kitchen hygiene proof uses branch fssai and shift chef`() {
        val store = Store(id = 2, code = "ANNA", name = "Sandos Anna Nagar", fssaiLicense = "12424001122334")
        val nowIst = ZonedDateTime.of(2026, 12, 12, 14, 42, 0, 0, IST)
        val proof = buildKitchenHygieneProof(store, null, nowIst)
        assertEquals("12424001122334", proof.fssai)
        assertTrue(proof.sanitizedLabel.contains("2:30 PM"))
        assertTrue(proof.shiftChef.startsWith("Chef "))
        assertEquals(99, proof.scorePercent)
    }

    @Test
    fun `53 gift voucher code generation sharing and redemption`() {
        val code = generateGiftVoucherCode(1_765_432_100_000L)
        assertTrue(code.startsWith("SND-GIFT-"))
        val voucher = GiftVoucherRecord(code, 500.0, "Priya", "Enjoy!", 1_765_432_100_000L)
        assertTrue(formatGiftVoucherShareText(voucher).contains(code))

        val (claimed, updated) = redeemVoucherInList(listOf(voucher), code)
        assertNotNull(claimed)
        assertTrue(claimed!!.redeemed)
        assertTrue(updated.first().redeemed)

        val (doubleClaim, _) = redeemVoucherInList(updated, code)
        assertNull(doubleClaim)
    }

    @Test
    fun `54 real ingredients drawer lists tamil nadu provenance for veg and non-veg`() {
        val veg = MenuItem(id = 1, name = "Malai Paneer Parotta Sando", isVeg = true, price = 190.0)
        val nonVeg = MenuItem(id = 2, name = "Crispy Chicken Sando", isVeg = false, price = 220.0)
        assertTrue(sourcingForDish(veg).any { it.ingredientEn.contains("Parotta") })
        assertTrue(sourcingForDish(veg).any { it.ingredientEn.contains("Paneer") })
        assertTrue(sourcingForDish(nonVeg).any { it.ingredientEn.contains("Chicken") })
    }
}
