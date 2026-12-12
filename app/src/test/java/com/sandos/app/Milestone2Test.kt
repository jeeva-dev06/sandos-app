package com.sandos.app

import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.OrderItem
import com.sandos.app.data.YourUsual
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.DeepLink
import com.sandos.app.domain.features.SandosAppFunctionEngine
import com.sandos.app.domain.features.TanglishSearch
import com.sandos.app.domain.features.buildCartLineWithDefaults
import com.sandos.app.domain.features.computeCartNutrition
import com.sandos.app.domain.features.continueOnDeepLink
import com.sandos.app.domain.features.planSmartReorder
import com.sandos.app.domain.features.shortCriticalChipText
import com.sandos.app.domain.parseDeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Milestone2Test {
    @Test fun tanglishAndTypoSearchMatchesChennaiQueries() {
        val parotta = MenuItem(id = 1, name = "Madurai Bun Parotta Chicken", price = 190.0, isVeg = false, spiceLevel = "SPICY")
        val mojito = MenuItem(id = 2, name = "Blue Curacao Mojito", price = 110.0, isVeg = true)
        val paneer = MenuItem(id = 3, name = "Smoked Paneer Sando", price = 180.0, isVeg = true)
        val egg = MenuItem(id = 4, name = "Pepper Egg Toast", price = 140.0, isVeg = false)

        assertTrue(TanglishSearch.matches(parotta, "Parotta", "parota"))
        assertTrue(TanglishSearch.matches(parotta, "Parotta", "kozhi"))
        assertTrue(TanglishSearch.matches(parotta, "Parotta", "kaaram"))
        assertTrue(TanglishSearch.matches(mojito, "Coolers", "mohito"))
        assertTrue(TanglishSearch.matches(paneer, "Sandos", "panir"))
        assertTrue(TanglishSearch.matches(egg, "Sandos", "muttai"))
        // Typo tolerance (distance 1-2)
        assertTrue(TanglishSearch.matches(parotta, "Parotta", "chiken"))
        assertTrue(TanglishSearch.matches(paneer, "Sandos", "panner"))
        assertFalse(TanglishSearch.matches(mojito, "Coolers", "mutton"))
    }

    @Test fun smartReorderSuggestsSameCategoryAndDietSubstituteWithDelta() {
        val soldOut = MenuItem(id = 10, categoryId = 1, name = "Trufle Mushroom Sando", price = 220.0, isVeg = true, isAvailable = false)
        val vegSwap = MenuItem(id = 11, categoryId = 1, name = "Roasted Garlic Paneer Sando", price = 200.0, isVeg = true, isAvailable = true, modifierGroups = listOf(spiceGroup))
        val nonVeg = MenuItem(id = 12, categoryId = 1, name = "Spicy Chicken Sando", price = 215.0, isVeg = false, isAvailable = true)
        val drink = MenuItem(id = 20, categoryId = 2, name = "Filter Coffee", price = 60.0, isVeg = true, isAvailable = true)

        val pastOrder = Order(
            id = 91,
            tokenNumber = "91",
            status = "COMPLETED",
            fulfillmentType = "DELIVERY",
            grandTotal = 280.0,
            items = listOf(
                OrderItem(menuItemId = 10, name = "Trufle Mushroom Sando", quantity = 1, unitPrice = 220.0),
                OrderItem(menuItemId = 20, name = "Filter Coffee", quantity = 1, unitPrice = 60.0),
            ),
        )

        val plan = planSmartReorder(pastOrder, listOf(soldOut, vegSwap, nonVeg, drink))
        assertEquals(1, plan.readyLines.size)
        assertEquals(20, plan.readyLines.first().menuItemId)
        assertEquals(1, plan.substitutions.size)
        assertEquals(11, plan.substitutions.first().replacement.id)
        assertEquals(-20.0, plan.substitutions.first().priceDelta, 0.01)

        val line = buildCartLineWithDefaults(vegSwap, 2)
        assertEquals(listOf(11), line.optionIds)
        assertEquals(2, line.quantity)
    }

    @Test fun cartNutritionTallyComputesKcalAndProtein() {
        val chicken = MenuItem(id = 1, name = "Grilled Chicken Bowl", price = 250.0, isVeg = false, caloriesKcal = 450, proteinG = 34.0)
        val cooler = MenuItem(id = 2, name = "Lime Mint Cooler", price = 80.0, isVeg = true)
        val tally = computeCartNutrition(
            listOf(
                CartLine(menuItemId = 1, name = chicken.name, isVeg = false, unitPrice = 250.0, quantity = 2),
                CartLine(menuItemId = 2, name = cooler.name, isVeg = true, unitPrice = 80.0, quantity = 1),
            ),
            listOf(chicken, cooler),
        )
        assertEquals(3, tally.itemCount)
        assertEquals(450 * 2 + 110, tally.totalKcal)
        assertEquals(71.0, tally.totalProteinG, 0.1)
    }

    @Test fun appFunctionsAndDeepLinksResolveAllM2AndM3Routes() {
        val items = listOf(
            MenuItem(id = 1, name = "Madurai Parotta", price = 180.0, isAvailable = true),
            MenuItem(id = 2, name = "Filter Kaapi", price = 60.0, isAvailable = true),
        )
        val searchRes = SandosAppFunctionEngine.searchMenu("parota", items, "en")
        assertTrue(searchRes.ok)
        assertTrue(searchRes.details.contains("Madurai Parotta"))

        val usualRes = SandosAppFunctionEngine.reorderUsual(YourUsual(orderId = 5, label = "Lunch: 2 × Madurai Parotta", totalPrice = 360.0), "ta")
        assertTrue(usualRes.ok)
        assertTrue(usualRes.headline.contains("Lunch"))

        val activeOrder = Order(id = 42, tokenNumber = "42", status = "OUT_FOR_DELIVERY", fulfillmentType = "DELIVERY", grandTotal = 250.0, etaMins = 8, deliveryPin = "4912")
        val statusRes = SandosAppFunctionEngine.getActiveOrderStatus(activeOrder, "en")
        assertTrue(statusRes.ok)
        assertEquals("sandos://tracker/42", statusRes.deepLink)
        assertEquals("PIN 4912", shortCriticalChipText(activeOrder, "en"))
        assertEquals("12m", shortCriticalChipText(activeOrder.copy(status = "PREPARING", etaMins = 12, deliveryPin = null), "en"))

        assertEquals(DeepLink.Action("usual"), parseDeepLink("sandos://action/usual"))
        assertEquals(DeepLink.AppFunction("searchmenu", "parota"), parseDeepLink("sandos://appfunction/SearchMenu?q=parota"))
        assertEquals(DeepLink.SharedCart("ANNA", "1:2,2:1"), parseDeepLink("sandos://cart?store=ANNA&items=1:2,2:1"))
        assertEquals(DeepLink.TableQr("ANNA", "T4"), parseDeepLink("sandos://table/ANNA/T4"))
        assertEquals("https://sandos.app/tracker/42", continueOnDeepLink("tracker", 42, null))
        assertEquals("https://sandos.app/group/ABC123", continueOnDeepLink("group", null, "ABC123"))
    }
}
