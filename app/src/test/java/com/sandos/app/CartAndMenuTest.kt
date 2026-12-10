package com.sandos.app

import com.sandos.app.data.Category
import com.sandos.app.data.Order
import com.sandos.app.data.OrderComboItem
import com.sandos.app.data.OrderItem
import com.sandos.app.data.OrderModifiers
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.ComboPart
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.addLine
import com.sandos.app.domain.cartCount
import com.sandos.app.domain.changeQuantity
import com.sandos.app.domain.comboDiscount
import com.sandos.app.domain.comboSlots
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.invalidGroup
import com.sandos.app.domain.matches
import com.sandos.app.domain.normaliseTag
import com.sandos.app.domain.previewTotal
import com.sandos.app.domain.reorder
import com.sandos.app.domain.search
import com.sandos.app.domain.stockCap
import com.sandos.app.domain.toOrderLines
import com.sandos.app.domain.toggleOption
import com.sandos.app.domain.unitPrice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CartAndMenuTest {
    private val line = CartLine(menuItemId = 1, name = "Sando", unitPrice = 120.0, optionIds = listOf(2, 1))

    @Test fun identicalLinesMerge() {
        val lines = addLine(addLine(emptyList(), line), line.copy(optionIds = listOf(1, 2)))
        assertEquals(1, lines.size)
        assertEquals(2, cartCount(lines))
        assertEquals(240.0, previewTotal(lines), 0.0)
    }

    @Test fun tagSeparatesLines() {
        val lines = addLine(addLine(emptyList(), line), line.copy(itemTag = "For Mom"))
        assertEquals(2, lines.size)
        assertEquals("For Mom", toOrderLines(lines)[1].tag)
    }

    @Test fun tagIsTidied() {
        assertEquals("For Mom", normaliseTag("  For   Mom "))
        assertNull(normaliseTag("   "))
        assertEquals(40, normaliseTag("x".repeat(80))!!.length)
    }

    @Test fun stockCapLimitsAcrossLinesAndCombos() {
        val cap = { _: Int -> 3 }
        var lines = addLine(emptyList(), line.copy(quantity = 2), cap)
        lines = addLine(lines, CartLine(name = "Combo", unitPrice = 200.0, quantity = 2, comboItems = listOf(ComboPart(1, "a"), ComboPart(2, "b"))), cap)
        assertEquals(3, cartCount(lines))
        assertEquals(lines, changeQuantity(lines, lines[0].key, 1, cap))
    }

    @Test fun decrementingToZeroRemovesTheLine() {
        val lines = addLine(emptyList(), line)
        assertTrue(changeQuantity(lines, lines[0].key, -1).isEmpty())
    }

    @Test fun stockCapFollowsStockCount() {
        assertEquals(20, stockCap(dish(1)))
        assertEquals(0, stockCap(dish(1, stock = 0)))
        assertEquals(20, stockCap(dish(1, stock = 99)))
    }

    @Test fun comboLinesSerialiseWithoutOptions() {
        val sent = toOrderLines(listOf(CartLine(name = "C", unitPrice = 1.0, comboItems = listOf(ComboPart(1, "a"), ComboPart(2, "b"))))).single()
        assertTrue(sent.isCombo)
        assertNull(sent.menuItemId)
        assertEquals(listOf(1, 2), sent.comboItems!!.map { it.menuItemId })
    }

    @Test fun pricesIncludeDiscountAndAddOns() {
        val item = dish(1, price = 199.0, groups = listOf(addOnGroup)).copy(discountPercent = 10.0)
        assertEquals(179.0, effectivePrice(item), 0.0)
        assertEquals(229.0, unitPrice(item, listOf(21, 22)), 0.0)
    }

    @Test fun requiredGroupMustBeChosen() {
        val item = dish(1, groups = listOf(spiceGroup, addOnGroup))
        assertEquals(spiceGroup, invalidGroup(item, emptyList()))
        assertNull(invalidGroup(item, listOf(11)))
        assertEquals(addOnGroup, invalidGroup(item, listOf(11, 21, 22, 23)))
    }

    @Test fun togglingRespectsGroupLimits() {
        assertEquals(setOf(12), toggleOption(spiceGroup, setOf(11), 12))
        assertEquals(setOf(11), toggleOption(spiceGroup, setOf(11), 11))
        assertEquals(setOf(21, 22), toggleOption(addOnGroup, setOf(21, 22), 23))
        assertEquals(setOf(22), toggleOption(addOnGroup, setOf(21, 22), 21))
    }

    @Test fun filtersCombine() {
        val veg = dish(1, price = 150.0).copy(isBestseller = true, spiceLevel = "SPICY")
        val meat = dish(2, price = 250.0, veg = false)
        assertTrue(matches(veg, MenuFilter.entries.toSet()))
        assertTrue(!matches(meat, setOf(MenuFilter.VEG)))
        assertTrue(!matches(meat, setOf(MenuFilter.UNDER_199)))
        assertTrue(matches(meat, emptySet()))
    }

    @Test fun searchRanksNameMatchesAndReadsTamil() {
        val items = listOf(
            dish(1, name = "Loaded Fries").copy(description = "with chicken"),
            dish(2, name = "Chicken Sando"),
            dish(3, name = "Paneer").copy(nameTa = "பன்னீர்"),
        )
        assertEquals(listOf(2, 1), search(items, "chicken").map { it.id })
        assertEquals(listOf(3), search(items, "பன்னீர்").map { it.id })
        assertEquals(3, search(items, "  ").size)
    }

    @Test fun comboSlotsAndSaving() {
        val slots = comboSlots(listOf(Category(1, "Shakes", 3), Category(2, "Sandos", 1), Category(3, "Fries", 2)))
        assertEquals(listOf("main" to 2, "side" to 3, "beverage" to 1), slots.map { it.key to it.categoryId })
        assertEquals(0, comboDiscount(listOf(dish(1), dish(2))))
        assertEquals(50, comboDiscount(listOf(dish(1, 100.0), dish(2, 50.0), dish(3, 50.0))))
        assertEquals(65, comboDiscount(listOf(dish(1, 300.0), dish(2, 200.0), dish(3, 200.0))))
    }

    @Test fun reorderUsesTodaysPricesAndSkipsGoneDishes() {
        val menu = listOf(dish(1, price = 130.0, groups = listOf(spiceGroup, addOnGroup)), dish(2, available = false))
        val past = Order(
            id = 1,
            items = listOf(
                OrderItem(menuItemId = 1, quantity = 2, modifiers = OrderModifiers("Spicy", listOf("Cheese"))),
                OrderItem(menuItemId = 2),
                OrderItem(menuItemId = 99),
                OrderItem(isCombo = true, comboItems = listOf(OrderComboItem(1, "a"), OrderComboItem(2, "b"))),
            ),
        )
        val result = reorder(past, menu)
        assertEquals(3, result.skipped)
        val rebuilt = result.lines.single()
        assertEquals(setOf(12, 21), rebuilt.optionIds.toSet())
        assertEquals(160.0, rebuilt.unitPrice, 0.0)
        assertEquals(setOf("Spicy", "Cheese"), rebuilt.optionLabels.toSet())
        assertEquals(2, rebuilt.quantity)
    }
}
