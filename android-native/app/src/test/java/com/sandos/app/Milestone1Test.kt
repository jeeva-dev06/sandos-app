package com.sandos.app

import com.sandos.app.data.Address
import com.sandos.app.data.Catalog
import com.sandos.app.data.Category
import com.sandos.app.data.DirectSavings
import com.sandos.app.data.KitchenPulse
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.Quote
import com.sandos.app.data.RewardItem
import com.sandos.app.data.RiderLocation
import com.sandos.app.data.SandosJson
import com.sandos.app.data.Store
import com.sandos.app.data.TodaysOffer
import com.sandos.app.data.features.FeatureSettings
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.features.CravingMood
import com.sandos.app.domain.features.FOR_SOMEONE_ELSE_TAG
import com.sandos.app.domain.features.SEPARATE_VEG_BAG_TAG
import com.sandos.app.domain.features.chennaiSpiceLevel
import com.sandos.app.domain.features.compareDirectVsAggregator
import com.sandos.app.domain.features.computeUpsellGapPlan
import com.sandos.app.domain.features.conflictingAllergens
import com.sandos.app.domain.features.expressDishes
import com.sandos.app.domain.features.expressEtaMinutes
import com.sandos.app.domain.features.formatComparisonShareText
import com.sandos.app.domain.features.freshnessLedger
import com.sandos.app.domain.features.hasMixedDietCart
import com.sandos.app.domain.features.isExpressDish
import com.sandos.app.domain.features.isExpressPulseFriendly
import com.sandos.app.domain.features.matchesDietaryPassport
import com.sandos.app.domain.features.matchesMood
import com.sandos.app.domain.features.mergeDeliveryInstructions
import com.sandos.app.domain.features.preferredSpiceOptionId
import com.sandos.app.domain.features.projectMiniMap
import com.sandos.app.domain.features.shouldShowSurgePromise
import com.sandos.app.domain.features.storeAnchorPoint
import com.sandos.app.domain.features.surgePromiseEtaMins
import com.sandos.app.domain.features.truePriceAmount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Milestone1Test {
    @Test fun expressStripFiltersFastDishesAndComputesEta() {
        val store = Store(1, "ANNA", "Sandos Anna Nagar", liveKitchenLoad = "LOW")
        val fast = MenuItem(id = 1, name = "Crispy Chicken Sando", price = 180.0, prepTimeMins = 10, isBestseller = true)
        val slow = MenuItem(id = 2, name = "Slow Roast Platter", price = 340.0, prepTimeMins = 28)
        val drink = MenuItem(id = 3, name = "Lime Mint Cooler", price = 85.0, categoryId = 2)
        val catalog = Catalog(
            store = store,
            categories = listOf(Category(1, "Sandos"), Category(2, "Beverages")),
            items = listOf(fast, slow, drink),
            kitchenPulse = KitchenPulse(loadLevel = "LOW", estimatedPrepMins = 12),
        )

        assertTrue(isExpressPulseFriendly(store, catalog))
        assertTrue(isExpressDish(fast, "Sandos"))
        assertFalse(isExpressDish(slow, "Sandos"))
        assertTrue(isExpressDish(drink, "Beverages"))

        val express = expressDishes(catalog)
        assertEquals(listOf(1, 3), express.map { it.id })
        assertTrue(expressEtaMinutes(fast, store, catalog) in 6..12)
    }

    @Test fun liveMiniMapProjectsNormalizedCoordinates() {
        val branch = storeAnchorPoint(Store(1, "ANNA", "Anna Nagar", storeLat = 13.085, storeLng = 80.210))
        val customer = storeAnchorPoint(Store(2, "ADYAR", "Adyar", storeLat = 13.001, storeLng = 80.256))
        val order = Order(
            id = 55,
            tokenNumber = "55",
            status = "OUT_FOR_DELIVERY",
            fulfillmentType = "DELIVERY",
            grandTotal = 240.0,
            progressPercent = 70,
            riderLocation = RiderLocation(13.04, 80.23, "2026-12-12T12:15:00+05:30"),
        )
        val frame = projectMiniMap(branch, customer, order)
        assertTrue(frame.liveGpsActive)
        assertTrue(frame.branchX in 0.05f..0.95f && frame.branchY in 0.05f..0.95f)
        assertTrue(frame.customerX in 0.05f..0.95f && frame.customerY in 0.05f..0.95f)
        assertTrue(frame.riderX in 0.05f..0.95f && frame.riderY in 0.05f..0.95f)
    }

    @Test fun moodPickerMatchesAllFourCravingVibes() {
        val fiery = MenuItem(id = 1, name = "Peri Peri Paneer Sando", price = 210.0, isVeg = true, spiceLevel = "SPICY", caloriesKcal = 420)
        val gym = MenuItem(id = 2, name = "Grilled Chicken Protein Bowl", price = 290.0, isVeg = false, proteinG = 32.0, dietaryTags = listOf("HIGH_PROTEIN"))
        val comfort = MenuItem(id = 3, name = "Hot Parotta Pocket", price = 140.0, isVeg = true, caloriesKcal = 390)
        val water = MenuItem(id = 4, name = "Mint Lime Cooler", price = 70.0, isVeg = true, caloriesKcal = 80)

        assertTrue(matchesMood(fiery, CravingMood.SPICY_FIERY))
        assertTrue(matchesMood(gym, CravingMood.HIGH_PROTEIN))
        assertTrue(matchesMood(comfort, CravingMood.RAINY_COMFORT))
        assertTrue(matchesMood(comfort, CravingMood.UNDER_250_FILLING))
        assertFalse(matchesMood(water, CravingMood.UNDER_250_FILLING))
    }

    @Test fun dietaryPassportMatchesConflictsAndPreselectsSpice() {
        val vegSafe = MenuItem(id = 1, name = "Jain Paneer Sando", price = 190.0, isVeg = true, dietaryTags = listOf("JAIN", "NUT_FREE"))
        val nutty = MenuItem(id = 2, name = "Peanut Satay Sando", price = 220.0, isVeg = true, allergens = listOf("Peanuts"))
        assertTrue(matchesDietaryPassport(vegSafe, listOf("VEG_ONLY", "JAIN")))
        assertFalse(matchesDietaryPassport(nutty, listOf("VEG_ONLY", "NUT_FREE")))
        assertEquals(listOf("Peanuts"), conflictingAllergens(nutty, listOf("NUT_FREE")))
        assertEquals(12, preferredSpiceOptionId(spiceGroup, "SPICY"))
        assertEquals(11, preferredSpiceOptionId(spiceGroup, "MILD"))
    }

    @Test fun exactGapUpsellAndDirectVsAggregatorComparator() {
        val chips = dish(10, 45.0, "Peri Fries")
        val cola = dish(11, 60.0, "Iced Tea")
        val sando = dish(12, 180.0, "Classic Sando")
        val plan = computeUpsellGapPlan(
            subtotal = 260.0,
            freeDeliveryAbove = 400.0,
            todaysOffer = TodaysOffer(id = 1, title = "Free Brownie", minOrderAmount = 300.0, rewardItem = RewardItem(id = 99, name = "Free Brownie")),
            items = listOf(chips, cola, sando),
            cartItemIds = setOf(12),
        )
        assertNotNull(plan)
        assertEquals("FREEBIE", plan!!.targetType)
        assertEquals(40.0, plan.gapAmount, 0.01)
        assertEquals(listOf(10, 11), plan.suggestions.map { it.id })

        val quote = Quote(
            subtotal = 300.0,
            grandTotal = 315.0,
            directSavings = DirectSavings(menuMarkupSaved = 66.0, platformFeeSaved = 12.0, deliveryMarkupSaved = 25.0, totalSaved = 103.0),
        )
        val cmp = compareDirectVsAggregator(quote, 300.0)
        assertEquals(103.0, cmp.totalSaved, 0.01)
        assertEquals(418.0, cmp.aggregatorTotal, 0.01)
        assertTrue(formatComparisonShareText("en", cmp).contains("103"))
        assertTrue(formatComparisonShareText("ta", cmp).contains("103"))
    }

    @Test fun truePriceVegBagSpiceMeterLedgerAndSurgePromise() {
        assertEquals(200.0, truePriceAmount(200.0, false), 0.01)
        assertEquals(210.0, truePriceAmount(200.0, true), 0.01)

        val mixed = listOf(
            CartLine(menuItemId = 1, name = "Paneer", isVeg = true, unitPrice = 150.0),
            CartLine(menuItemId = 2, name = "Chicken", isVeg = false, unitPrice = 180.0),
        )
        assertTrue(hasMixedDietCart(mixed))
        val merged = mergeDeliveryInstructions("Ring bell", separateVegBag = true, forSomeoneElse = true)!!
        assertTrue(SEPARATE_VEG_BAG_TAG in merged)
        assertTrue(FOR_SOMEONE_ELSE_TAG in merged)
        assertNull(mergeDeliveryInstructions("   ", separateVegBag = false, forSomeoneElse = false))

        assertEquals(4, chennaiSpiceLevel(MenuItem(id = 1, name = "Guntur Fiery Wings", price = 150.0)).level)
        assertEquals(1, chennaiSpiceLevel(MenuItem(id = 2, name = "Classic Butter Sando", price = 140.0)).level)

        val order = Order(
            id = 7,
            tokenNumber = "07",
            status = "OUT_FOR_DELIVERY",
            fulfillmentType = "DELIVERY",
            grandTotal = 320.0,
            createdAtIst = "2026-12-12T13:00:00+05:30",
            packingVerifiedAtIst = "2026-12-12T13:11:00+05:30",
            sealVerified = true,
            riderLocation = RiderLocation(13.05, 80.24, "2026-12-12T13:15:00+05:30"),
        )
        val ledger = freshnessLedger(order)
        assertEquals(4, ledger.size)
        assertTrue(ledger[0].completed && ledger[1].completed && ledger[2].completed && !ledger[3].completed)
        assertNotNull(ledger[1].timeLabel)

        val busyStore = Store(1, "ANNA", "Anna Nagar", liveKitchenLoad = "BUSY", liveDeliveryEtaMins = 32)
        assertTrue(shouldShowSurgePromise(busyStore, null, rainDemoMode = false))
        assertTrue(shouldShowSurgePromise(Store(2, "OMR", "OMR", liveKitchenLoad = "LOW"), null, rainDemoMode = true))
        assertEquals(40, surgePromiseEtaMins(busyStore, null, "DELIVERY", rainDemoMode = true))
    }

    @Test fun featureSettingsSerializationRoundTrip() {
        val original = FeatureSettings(
            truePriceMode = true,
            localDietaryPrefs = listOf("VEG_ONLY", "NUT_FREE"),
            localDefaultSpice = "MEDIUM",
            rainDemoMode = true,
            excludedUsualOrderIds = setOf(101, 202),
        )
        val json = SandosJson.encodeToString(FeatureSettings.serializer(), original)
        val decoded = SandosJson.decodeFromString(FeatureSettings.serializer(), json)
        assertEquals(original, decoded)
    }

    @Test fun addressAndCustomerPinFieldsSupportDefaults() {
        val addr = Address(id = 1, label = "Home", recipientName = "Jeeva", recipientPhone = "9876543210", addressLine1 = "12 2nd Ave", city = "Chennai", pincode = "600040", lat = 13.08, lng = 80.21)
        assertEquals(13.08, addr.lat!!, 0.001)
    }
}
