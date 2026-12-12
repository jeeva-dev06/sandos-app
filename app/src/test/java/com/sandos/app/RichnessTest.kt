package com.sandos.app

import com.sandos.app.data.DirectSavings
import com.sandos.app.data.KitchenPulse
import com.sandos.app.data.Pairing
import com.sandos.app.data.UsualDish
import com.sandos.app.data.YourUsual
import com.sandos.app.domain.DelayApology
import com.sandos.app.domain.MAX_ITEM_QTY
import com.sandos.app.domain.delayHeadline
import com.sandos.app.domain.kitchenLoad
import com.sandos.app.domain.kitchenPulseLabel
import com.sandos.app.domain.lifetimeSavingsLabel
import com.sandos.app.domain.pairingCartLine
import com.sandos.app.domain.savingsExpandable
import com.sandos.app.domain.savingsRows
import com.sandos.app.domain.usualCartLines
import com.sandos.app.domain.usualSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichnessTest {
    private val catalog = listOf(
        dish(101, price = 120.0, name = "Parotta Sando", veg = false),
        dish(102, price = 80.0, name = "Loaded Fries"),
        dish(103, price = 60.0, name = "Sold Out Shake", available = false),
        dish(104, price = 50.0, name = "Zero Stock", stock = 0),
    )

    private fun usualDish(id: Int, qty: Int, sku: String = "", name: String = "x", price: Double = 1.0) =
        UsualDish(menuItemId = id, sku = sku, name = name, unitPrice = price, quantity = qty)

    @Test fun usualUsesDatabaseIdAndCatalogPrice() {
        val usual = YourUsual(items = listOf(usualDish(101, 2, price = 99.0), usualDish(102, 1)))
        val result = usualCartLines(usual, catalog)
        assertEquals(0, result.skipped)
        assertEquals(listOf(101, 102), result.lines.map { it.menuItemId })
        assertEquals(120.0, result.lines[0].unitPrice, 0.0)
        assertEquals(2, result.lines[0].quantity)
        assertEquals("Parotta Sando", result.lines[0].name)
    }

    @Test fun usualFallsBackToNumericSkuWhenIdMissing() {
        val usual = YourUsual(items = listOf(usualDish(0, 1, sku = "102")))
        assertEquals(listOf(102), usualCartLines(usual, catalog).lines.map { it.menuItemId })
    }

    @Test fun usualSkipsUnavailableAndCounts() {
        val usual = YourUsual(items = listOf(usualDish(101, 1), usualDish(103, 1), usualDish(104, 1), usualDish(999, 1)))
        val result = usualCartLines(usual, catalog)
        assertEquals(1, result.lines.size)
        assertEquals(3, result.skipped)
    }

    @Test fun usualClampsQuantities() {
        val usual = YourUsual(items = listOf(usualDish(101, 0), usualDish(102, 99)))
        val lines = usualCartLines(usual, catalog).lines
        assertEquals(1, lines[0].quantity)
        assertEquals(MAX_ITEM_QTY, lines[1].quantity)
    }

    @Test fun usualSummaryPrefixesQuantityAndLocalises() {
        val usual = YourUsual(items = listOf(
            UsualDish(menuItemId = 101, sku = "999", name = "Parotta Sando", nameTa = "பரோட்டா", quantity = 2),
            UsualDish(menuItemId = 102, name = "Loaded Fries", quantity = 1),
        ))
        assertEquals("2× Parotta Sando, Loaded Fries", usualSummary(usual, "en"))
        assertEquals("2× பரோட்டா, Loaded Fries", usualSummary(usual, "ta"))
    }

    @Test fun pulsePrefersServerLabel() {
        val pulse = KitchenPulse(3, 18, "BUSY", "3 on the grill", "கிரில்லில் 3")
        assertEquals("3 on the grill", kitchenPulseLabel(pulse, "en"))
        assertEquals("கிரில்லில் 3", kitchenPulseLabel(pulse, "ta"))
    }

    @Test fun pulseTamilFallsBackToEnglishServerLabel() {
        val pulse = KitchenPulse(3, 18, "BUSY", "3 on the grill", "")
        assertEquals("3 on the grill", kitchenPulseLabel(pulse, "ta"))
    }

    @Test fun pulseBuildsFallbackLabels() {
        assertEquals("Grill's ready · ~6 min", kitchenPulseLabel(KitchenPulse(0, 6), "en"))
        assertEquals("1 order on the grill · ~9 min", kitchenPulseLabel(KitchenPulse(1, 9), "en"))
        assertEquals("4 orders on the grill · ~18 min", kitchenPulseLabel(KitchenPulse(4, 18), "en"))
        assertTrue(kitchenPulseLabel(KitchenPulse(4, 18), "ta").contains("18"))
    }

    @Test fun pulseLoadNormalises() {
        assertEquals("BUSY", kitchenLoad(KitchenPulse(loadLevel = "busy")))
        assertEquals("MODERATE", kitchenLoad(KitchenPulse(loadLevel = "MODERATE")))
        assertEquals("LOW", kitchenLoad(KitchenPulse(loadLevel = "weird")))
    }

    @Test fun pairingBecomesCatalogLine() {
        val line = pairingCartLine(Pairing(menuItemId = 102, sku = "ignored", unitPrice = 1.0), catalog)!!
        assertEquals(102, line.menuItemId)
        assertEquals(80.0, line.unitPrice, 0.0)
        assertEquals(1, line.quantity)
    }

    @Test fun pairingNullWhenUnorderable() {
        assertNull(pairingCartLine(Pairing(menuItemId = 103, sku = "ignored"), catalog))
        assertNull(pairingCartLine(Pairing(menuItemId = 104, sku = "ignored"), catalog))
        assertNull(pairingCartLine(Pairing(menuItemId = 555, sku = "ignored"), catalog))
    }

    @Test fun savingsRowsDropZeros() {
        val s = DirectSavings(platformFeeSaved = 29.0, menuMarkupSaved = 0.0, deliveryMarkupSaved = 40.0, totalSaved = 69.0)
        assertEquals(listOf("savings.platformFee", "savings.deliveryMarkup"), savingsRows(s).map { it.labelKey })
        assertTrue(savingsExpandable(s))
    }

    @Test fun savingsTotalOnlyIsNotExpandable() {
        val s = DirectSavings(totalSaved = 118.0)
        assertTrue(savingsRows(s).isEmpty())
        assertFalse(savingsExpandable(s))
    }

    @Test fun lifetimeUsesIndianGrouping() {
        assertEquals("₹1,420 saved ordering direct", lifetimeSavingsLabel(1420.0, "en"))
        assertEquals("₹1,25,000 saved ordering direct", lifetimeSavingsLabel(125000.0, "en"))
        assertNull(lifetimeSavingsLabel(0.0, "en"))
        assertNull(lifetimeSavingsLabel(-5.0, "en"))
    }

    @Test fun delayHeadlineChoosesCopy() {
        assertEquals("Running a bit behind — ₹30 added to your Sandos Wallet", delayHeadline(DelayApology(1, 30.0), "en"))
        assertEquals("Custom note", delayHeadline(DelayApology(1, 30.0, "Custom note"), "en"))
        assertTrue(delayHeadline(DelayApology(1, 30.0, "Custom note"), "ta").contains("₹30"))
        assertEquals("Running a bit behind — sorry! The kitchen is on it.", delayHeadline(DelayApology(1, 0.0), "en"))
    }
}
