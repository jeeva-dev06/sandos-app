package com.sandos.app

import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.OrderItem
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.DeepLink
import com.sandos.app.domain.features.ABANDONED_CART_COOLDOWN_MS
import com.sandos.app.domain.features.QrScanAction
import com.sandos.app.domain.features.RIDER_TIP_PRESETS
import com.sandos.app.domain.features.buildSharedCartLink
import com.sandos.app.domain.features.buildUpiIntentUri
import com.sandos.app.domain.features.careTipKeyForOrder
import com.sandos.app.domain.features.classifyScannedQr
import com.sandos.app.domain.features.computeStampProgress
import com.sandos.app.domain.features.deterministicScratchPerk
import com.sandos.app.domain.features.ecoHeroBadgeUnlocked
import com.sandos.app.domain.features.estimateMicroCredit
import com.sandos.app.domain.features.hardLockedAllergenConflicts
import com.sandos.app.domain.features.isBirthdayWeek
import com.sandos.app.domain.features.isScratchEligible
import com.sandos.app.domain.features.needsUpiPayment
import com.sandos.app.domain.features.nudgeParticipantMessage
import com.sandos.app.domain.features.secretMenuUnlocked
import com.sandos.app.domain.features.settlementKey
import com.sandos.app.domain.features.shouldFireAbandonedCartNudge
import com.sandos.app.domain.features.shouldScheduleAbandonedCartNudge
import com.sandos.app.domain.features.tasteLabTallies
import com.sandos.app.domain.parseDeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class Milestone3Test {

    @Test
    fun `29 upi intent uri encodes parameters and checks pending payment`() {
        val uri = buildUpiIntentUri("sandos@okicici", "Sandos Kitchen", 425.5, "#108")
        assertTrue(uri.startsWith("upi://pay?"))
        assertTrue(uri.contains("pa=sandos%40okicici"))
        assertTrue(uri.contains("am=425.50"))
        assertTrue(uri.contains("cu=INR"))
        assertTrue(uri.contains("tn=Order%20108"))

        val unpaidUpi = Order(id = 1, paymentMethod = "ONLINE_UPI", paymentStatus = "PENDING", status = "NEW")
        val paidUpi = Order(id = 2, paymentMethod = "ONLINE_UPI", paymentStatus = "PAID", status = "NEW")
        val cod = Order(id = 3, paymentMethod = "COD", paymentStatus = "PENDING", status = "NEW")
        assertTrue(needsUpiPayment(unpaidUpi))
        assertFalse(needsUpiPayment(paidUpi))
        assertFalse(needsUpiPayment(cod))
    }

    @Test
    fun `30 scratch card eligibility and 7 day perk persistence`() {
        val eligible = Order(id = 14, grandTotal = 380.0, status = "PREPARING")
        val tooSmall = Order(id = 15, grandTotal = 240.0, status = "COMPLETED")
        val cancelled = Order(id = 16, grandTotal = 500.0, status = "CANCELLED")
        assertTrue(isScratchEligible(eligible, emptySet()))
        assertFalse(isScratchEligible(eligible, setOf(14)))
        assertFalse(isScratchEligible(tooSmall, emptySet()))
        assertFalse(isScratchEligible(cancelled, emptySet()))

        val now = 1_700_000_000_000L
        val perk = deterministicScratchPerk(14, now)
        assertTrue(perk.code.isNotBlank())
        assertTrue(perk.expiresAtEpochMs > now)
    }

    @Test
    fun `31 digital stamp card computes 5 slot cycle accurately`() {
        val p3 = computeStampProgress(completedOrdersCount = 3, localExtraStamps = 0, redeemedCount = 0)
        assertEquals(3, p3.filledSlots)
        assertFalse(p3.readyToClaim)

        val p5 = computeStampProgress(completedOrdersCount = 5, localExtraStamps = 0, redeemedCount = 0)
        assertEquals(5, p5.filledSlots)
        assertTrue(p5.readyToClaim)

        val pAfterClaim = computeStampProgress(completedOrdersCount = 6, localExtraStamps = 0, redeemedCount = 1)
        assertEquals(1, pAfterClaim.filledSlots)
        assertFalse(pAfterClaim.readyToClaim)
    }

    @Test
    fun `32 qr scanner classifies box bonus and table qr codes`() {
        val table = classifyScannedQr("sandos://table/ANNA/T7")
        assertTrue(table is QrScanAction.Table)
        assertEquals("ANNA", (table as QrScanAction.Table).storeCode)
        assertEquals("T7", table.tableNumber)

        val box = classifyScannedQr("sandos-direct-100")
        assertTrue(box is QrScanAction.BoxBonus)
        assertEquals("SANDOS-DIRECT-100", (box as QrScanAction.BoxBonus).code)

        assertEquals(QrScanAction.Invalid, classifyScannedQr("hi"))
        // The server alone decides whether a box code is real: anything code-shaped is passed through uppercased.
        assertEquals(QrScanAction.BoxBonus("SANDOS-DIRECT-75"), classifyScannedQr(" sandos-direct-75 "))
        assertEquals(QrScanAction.BoxBonus("ABCD"), classifyScannedQr("abcd"))
        assertEquals(QrScanAction.Invalid, classifyScannedQr("two words"))
        assertEquals(QrScanAction.Invalid, classifyScannedQr("A".repeat(31)))
    }

    @Test
    fun `33 birthday week spans 3 days before and after birthday including year wrap`() {
        assertTrue(isBirthdayWeek(5, 14, LocalDate.of(2026, 5, 11)))
        assertTrue(isBirthdayWeek(5, 14, LocalDate.of(2026, 5, 17)))
        assertFalse(isBirthdayWeek(5, 14, LocalDate.of(2026, 5, 18)))
        assertTrue(isBirthdayWeek(1, 1, LocalDate.of(2026, 12, 30)))
    }

    @Test
    fun `34 abandoned cart nudge enforces threshold and 7 day cooldown`() {
        assertFalse(shouldScheduleAbandonedCartNudge(250.0))
        assertTrue(shouldScheduleAbandonedCartNudge(320.0))

        val now = 2_000_000_000_000L
        assertTrue(shouldFireAbandonedCartNudge(350.0, now, 0L))
        assertFalse(shouldFireAbandonedCartNudge(350.0, now, now - 100_000L))
        assertTrue(shouldFireAbandonedCartNudge(350.0, now, now - ABANDONED_CART_COOLDOWN_MS - 1))
    }

    @Test
    fun `35 care tip and micro credit estimation match order contents`() {
        val parottaOrder = Order(id = 1, grandTotal = 400.0, items = listOf(OrderItem(name = "Chicken Parotta Sando")))
        assertEquals("care.parotta", careTipKeyForOrder(parottaOrder))
        assertEquals(120.0, estimateMicroCredit("SPILLED", 0.0, 400.0), 0.01)
        assertEquals(150.0, estimateMicroCredit("MISSING", 210.0, 400.0), 0.01)
    }

    @Test
    fun `36 taste lab tallies reflect user vote and secret menu tier`() {
        val tallies = tasteLabTallies("madurai-kari")
        assertEquals(3, tallies.size)
        assertTrue(tallies.values.sum() in 98..101)
        assertFalse(secretMenuUnlocked("BRONZE"))
        assertTrue(secretMenuUnlocked("SILVER"))
        assertTrue(secretMenuUnlocked("GOLD"))
    }

    @Test
    fun `37 eco hero unlocks at 10 zero plastic orders`() {
        assertFalse(ecoHeroBadgeUnlocked(9))
        assertTrue(ecoHeroBadgeUnlocked(10))
    }

    @Test
    fun `38 group settlement key and bilingual nudge message`() {
        assertEquals("group:SND-AB12", settlementKey("SND-AB12", null))
        assertEquals("order:42", settlementKey(null, 42))
        val en = nudgeParticipantMessage("Arjun", 185.0, "upi://pay?pa=x", "en")
        val ta = nudgeParticipantMessage("அர்ஜுன்", 185.0, null, "ta")
        assertTrue(en.contains("Arjun") && en.contains("upi://pay"))
        assertTrue(ta.contains("அர்ஜுன்") && ta.contains("Sandos"))
    }

    @Test
    fun `39 shared cart link round trips through parseDeepLink`() {
        val url = buildSharedCartLink(
            "ANNA",
            listOf(CartLine(menuItemId = 10, name = "Sando", isVeg = true, unitPrice = 199.0, quantity = 2)),
        )
        assertNotNull(url)
        val parsed = parseDeepLink(url) as? DeepLink.SharedCart
        assertNotNull(parsed)
        assertEquals("ANNA", parsed?.storeCode)
        assertEquals("10:2", parsed?.itemsSpec)
    }

    @Test
    fun `40 severe allergen hard lock detects explicit and inferred allergens`() {
        val peanutDish = MenuItem(id = 1, name = "Peanut Satay Sando", price = 220.0, allergens = listOf("Peanuts", "Gluten"))
        assertTrue(hardLockedAllergenConflicts(peanutDish, enabled = false, lockedAllergens = setOf("Nuts")).isEmpty())
        val conflicts = hardLockedAllergenConflicts(peanutDish, enabled = true, lockedAllergens = setOf("Nut", "Egg"))
        assertEquals(listOf("Peanuts"), conflicts)
    }

    @Test
    fun `41 rider tip presets include expected INR denominations`() {
        assertEquals(listOf(10, 20, 30), RIDER_TIP_PRESETS)
    }
}
