package com.sandos.app

import com.sandos.app.data.Catalog
import com.sandos.app.data.Category
import com.sandos.app.data.KitchenPulse
import com.sandos.app.data.MemoryPreferences
import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Network
import com.sandos.app.data.Quote
import com.sandos.app.data.Settings
import com.sandos.app.data.Store
import com.sandos.app.data.TokenPair
import com.sandos.app.data.UsualDish
import com.sandos.app.data.YourUsual
import com.sandos.app.data.features.HappyHourInfo
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.features.CravingMood
import com.sandos.app.domain.features.HomeFilters
import com.sandos.app.domain.features.MAP_TILE_CACHE_VERSION
import com.sandos.app.domain.features.MAP_TILE_TEMPLATE
import com.sandos.app.domain.features.MAP_TILE_USER_AGENT
import com.sandos.app.domain.features.RAIL_FILTERS
import com.sandos.app.domain.features.clearedChips
import com.sandos.app.domain.features.deferUsualFromLead
import com.sandos.app.domain.features.fastFireMinutes
import com.sandos.app.domain.features.filterHomeMenu
import com.sandos.app.domain.features.happyHourCode
import com.sandos.app.domain.features.headerStatus
import com.sandos.app.domain.features.isPromoApplied
import com.sandos.app.domain.features.mapTileFor
import com.sandos.app.domain.features.normalisePromoCode
import com.sandos.app.domain.features.resetAll
import com.sandos.app.domain.features.usualDishIds
import com.sandos.app.domain.features.withoutUsual
import com.sandos.app.i18n.Strings
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import com.sandos.app.state.MenuViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** v3.2.0: unified filter rail + vibes, promo quick-apply, Your Usual de-duplication, honest header and map tiles. */
@OptIn(ExperimentalCoroutinesApi::class)
class V32HomeTest {
    private val sandos = Category(1, "Parotta Sandos")
    private val drinks = Category(2, "Coolers & Drinks")
    private val chickenSando = MenuItem(
        id = 1, name = "Chicken Parotta Sandwich", price = 249.0, isVeg = false, categoryId = 1,
        isBestseller = true, spiceLevel = "SPICY", prepTimeMins = 18,
    )
    private val paneerSando = MenuItem(id = 2, name = "Paneer Tikka Sando", price = 189.0, isVeg = true, categoryId = 1, prepTimeMins = 16)
    private val lime = MenuItem(id = 3, name = "Fresh Lime Soda", price = 79.0, isVeg = true, categoryId = 2, prepTimeMins = 4)
    private val coffee = MenuItem(id = 4, name = "Cold Coffee", price = 149.0, isVeg = true, categoryId = 2, isBestseller = true, prepTimeMins = 6)
    private val soup = MenuItem(id = 5, name = "Pepper Chicken Soup", price = 229.0, isVeg = false, categoryId = 2, prepTimeMins = 14)
    private val items = listOf(chickenSando, paneerSando, lime, coffee, soup)
    private val store = Store(id = 7, code = "THORAIPAKKAM", name = "SANDOS Thoraipakkam")
    private val catalog = Catalog(store = store, categories = listOf(sandos, drinks), items = items)

    private fun ids(list: List<MenuItem>) = list.map { it.id }

    // ---------------------------------------------------------------- unified filters + vibes

    @Test fun railShowsVegBestsellerUnder199AndLeavesSpicyToVibes() {
        assertEquals(listOf(MenuFilter.VEG, MenuFilter.BESTSELLER, MenuFilter.UNDER_199), RAIL_FILTERS)
        assertFalse(MenuFilter.SPICY in RAIL_FILTERS)
    }

    @Test fun noFiltersShowsTheWholeMenu() {
        assertEquals(ids(items), ids(filterHomeMenu(catalog, HomeFilters())))
        assertTrue(filterHomeMenu(null, HomeFilters()).isEmpty())
    }

    @Test fun eachQuickChipFiltersTheRealMenu() {
        assertEquals(listOf(2, 3, 4), ids(filterHomeMenu(catalog, HomeFilters(filters = setOf(MenuFilter.VEG)))))
        assertEquals(listOf(1, 4), ids(filterHomeMenu(catalog, HomeFilters(filters = setOf(MenuFilter.BESTSELLER)))))
        assertEquals(listOf(2, 3, 4), ids(filterHomeMenu(catalog, HomeFilters(filters = setOf(MenuFilter.UNDER_199)))))
        // Express: 12 minutes or less to prepare.
        assertEquals(listOf(3, 4), ids(filterHomeMenu(catalog, HomeFilters(expressOnly = true))))
    }

    @Test fun chipsCombineWithAnd() {
        val f = HomeFilters(filters = setOf(MenuFilter.VEG, MenuFilter.BESTSELLER), expressOnly = true)
        assertEquals(listOf(4), ids(filterHomeMenu(catalog, f)))
    }

    @Test fun everyVibeFiltersTheRealMenu() {
        assertEquals(listOf(1), ids(filterHomeMenu(catalog, HomeFilters(mood = CravingMood.SPICY_FIERY))))
        assertEquals(listOf(1, 2, 5), ids(filterHomeMenu(catalog, HomeFilters(mood = CravingMood.HIGH_PROTEIN))))
        assertEquals(listOf(1, 2, 4, 5), ids(filterHomeMenu(catalog, HomeFilters(mood = CravingMood.RAINY_COMFORT))))
    }

    @Test fun vibeCombinesWithChipsAndCategory() {
        val f = HomeFilters(mood = CravingMood.HIGH_PROTEIN, filters = setOf(MenuFilter.VEG), categoryId = 1)
        assertEquals(listOf(2), ids(filterHomeMenu(catalog, f)))
    }

    @Test fun searchUsesTheSameFilterAndCanBeNarrowedFurther() {
        assertEquals(listOf(1, 2), ids(filterHomeMenu(catalog, HomeFilters(query = "sand"))))
        assertEquals(listOf(2), ids(filterHomeMenu(catalog, HomeFilters(query = "sand", filters = setOf(MenuFilter.VEG)))))
    }

    @Test fun activeCountCountsChipsVibeExpressAndDietOnlyWithPrefs() {
        assertEquals(0, HomeFilters(query = "fries", categoryId = 1).activeCount)
        assertEquals(4, HomeFilters(filters = setOf(MenuFilter.VEG, MenuFilter.UNDER_199), expressOnly = true, mood = CravingMood.RAINY_COMFORT).activeCount)
        assertEquals(0, HomeFilters(dietaryOnly = true).activeCount)
        assertEquals(1, HomeFilters(dietaryOnly = true, dietaryPrefs = listOf("EGGLESS")).activeCount)
    }

    @Test fun narrowedIsTrueForSearchCategoryOrAnyChip() {
        assertFalse(HomeFilters().narrowed)
        assertTrue(HomeFilters(query = "x").narrowed)
        assertTrue(HomeFilters(categoryId = 2).narrowed)
        assertTrue(HomeFilters(mood = CravingMood.SPICY_FIERY).narrowed)
    }

    @Test fun clearKeepsSearchAndCategoryWhileResetRestoresTheFullMenu() {
        val f = HomeFilters(
            query = "sando", categoryId = 1, filters = setOf(MenuFilter.VEG), expressOnly = true,
            mood = CravingMood.SPICY_FIERY, dietaryOnly = true, dietaryPrefs = listOf("JAIN"),
        )
        val cleared = f.clearedChips()
        assertEquals("sando", cleared.query)
        assertEquals(1, cleared.categoryId)
        assertEquals(0, cleared.activeCount)
        val reset = f.resetAll()
        assertFalse(reset.narrowed)
        assertEquals(ids(items), ids(filterHomeMenu(catalog, reset)))
    }

    @Test fun anImpossibleComboIsEmptyAndResetBringsDishesBack() {
        val f = HomeFilters(filters = setOf(MenuFilter.VEG), mood = CravingMood.SPICY_FIERY)
        assertTrue(filterHomeMenu(catalog, f).isEmpty())
        assertTrue(f.narrowed) // the empty state offers "Reset filters"
        assertEquals(5, filterHomeMenu(catalog, f.resetAll()).size)
    }

    // ---------------------------------------------------------------- MenuViewModel wiring

    private lateinit var deps: Deps

    @Before fun start() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        deps = Deps(Network(MemoryTokenStore(TokenPair("a", "r")), { "http://127.0.0.1:9/" }).api, MemoryTokenStore(TokenPair("a", "r")), MemoryPreferences(Settings()))
    }

    @After fun stop() = Dispatchers.resetMain()

    @Test fun menuViewModelClearAndResetDriveTheSameState() {
        val menu = MenuViewModel(deps, "3.2.0")
        menu.setQuery("sando")
        menu.setCategory(1)
        menu.toggleFilter(MenuFilter.VEG)
        menu.toggleExpress()
        menu.setMood(CravingMood.HIGH_PROTEIN)
        assertEquals(3, menu.state.value.homeFilters().activeCount)

        menu.clearFilters()
        val cleared = menu.state.value
        assertTrue(cleared.filters.isEmpty())
        assertFalse(cleared.expressOnly)
        assertNull(cleared.selectedMood)
        assertEquals("sando", cleared.query)
        assertEquals(1, cleared.categoryId)

        menu.setMood(CravingMood.SPICY_FIERY)
        menu.resetFilters()
        val reset = menu.state.value
        assertFalse(reset.homeFilters().narrowed)
        assertEquals("", reset.query)
        assertNull(reset.categoryId)
    }

    @Test fun setMoodNullTurnsTheVibeOff() {
        val menu = MenuViewModel(deps, "3.2.0")
        menu.setMood(CravingMood.RAINY_COMFORT)
        assertEquals(CravingMood.RAINY_COMFORT, menu.state.value.selectedMood)
        menu.setMood(null)
        assertNull(menu.state.value.selectedMood)
    }

    // ---------------------------------------------------------------- promo quick-apply

    @Test fun promoCodesAreNormalised() {
        assertEquals("HAPPY15", normalisePromoCode("  happy15 "))
        assertNull(normalisePromoCode("   "))
        assertNull(normalisePromoCode(null))
    }

    @Test fun happyHourCodeOnlyWhileLive() {
        assertEquals("HAPPY15", happyHourCode(HappyHourInfo(enabled = true, liveNow = true, discountPercent = 15, offerCode = "happy15")))
        assertNull(happyHourCode(HappyHourInfo(enabled = true, liveNow = false, offerCode = "HAPPY15")))
        assertNull(happyHourCode(HappyHourInfo(enabled = false, liveNow = true, offerCode = "HAPPY15")))
        assertNull(happyHourCode(HappyHourInfo(enabled = true, liveNow = true, offerCode = "")))
        assertNull(happyHourCode(null))
    }

    @Test fun promoCountsAsAppliedFromTheCartOrTheServerQuote() {
        assertTrue(isPromoApplied("HAPPY15", null, "happy15"))
        assertTrue(isPromoApplied(null, Quote(appliedOfferCode = "HAPPY15"), "HAPPY15"))
        assertFalse(isPromoApplied("SANDOS20", Quote(appliedOfferCode = "SANDOS20"), "HAPPY15"))
        assertFalse(isPromoApplied(null, null, ""))
    }

    @Test fun applyPromoStoresTheCodeOnTheCartForCheckout() {
        val cart = CartViewModel(deps, quoteDelayMs = 0)
        assertEquals("HAPPY15", cart.applyPromo(" happy15 "))
        assertEquals("HAPPY15", cart.state.value.options.offerCode)
        assertTrue(isPromoApplied(cart.state.value.options.offerCode, cart.state.value.quote, "HAPPY15"))
        // A blank code never wipes the one already chosen.
        assertNull(cart.applyPromo("  "))
        assertEquals("HAPPY15", cart.state.value.options.offerCode)
    }

    @Test fun promoConfirmationCopyExistsInBothLanguages() {
        for (key in listOf("promo.apply", "promo.applied", "promo.appliedCode", "promo.inCart", "promo.dismiss")) {
            val entry = Strings.table[key]
            assertTrue("missing $key", entry != null && entry.first.isNotBlank() && entry.second.isNotBlank())
        }
        assertEquals("HAPPY15 applied · 15% off", com.sandos.app.i18n.tr("en", "promo.applied", "code" to "HAPPY15", "percent" to 15))
    }

    // ---------------------------------------------------------------- Your Usual de-duplication

    private val usual = YourUsual(
        orderId = 9,
        items = listOf(UsualDish(menuItemId = 1, quantity = 2), UsualDish(menuItemId = 4), UsualDish(menuItemId = 99)),
        totalPrice = 647.0,
        orderCount = 3,
    )

    @Test fun usualIdsOnlyIncludeOrderableDishes() {
        assertEquals(setOf(1, 4), usualDishIds(usual, items))
        assertEquals(setOf(4), usualDishIds(usual, items.map { if (it.id == 1) it.copy(isAvailable = false) else it }))
        assertTrue(usualDishIds(null, items).isEmpty())
    }

    @Test fun shelfUnderTheUsualNeverRepeatsItsDishes() {
        val express = listOf(lime, coffee)
        assertEquals(listOf(3), ids(withoutUsual(express, setOf(1, 4))))
        assertEquals(listOf(3, 4), ids(withoutUsual(express, emptySet())))
    }

    @Test fun leadDishesSkipTheUsualButTheMenuKeepsEveryDish() {
        val deduped = deferUsualFromLead(items, setOf(1, 4), lead = 2)
        assertEquals(listOf(2, 3), ids(deduped.take(2)))
        assertEquals(items.map { it.id }.toSet(), deduped.map { it.id }.toSet())
        assertEquals(items.size, deduped.size)
        assertEquals(listOf(2, 3, 1, 4, 5), ids(deduped))
    }

    @Test fun leadDedupeIsANoOpWhenNothingElseIsLeft() {
        assertEquals(listOf(1), ids(deferUsualFromLead(listOf(chickenSando), setOf(1))))
        assertEquals(ids(items), ids(deferUsualFromLead(items, emptySet())))
    }

    // ---------------------------------------------------------------- honest header status

    @Test fun headerEtaFollowsTheModeFromOneSource() {
        val live = store.copy(liveDeliveryEtaMins = 25, livePickupEtaMins = 20, liveKitchenLoad = "LOW")
        val withPulse = catalog.copy(store = live, kitchenPulse = KitchenPulse(activeOrdersCount = 2, estimatedPrepMins = 15, loadLevel = "LOW"))
        assertEquals(25, headerStatus(live, withPulse, "DELIVERY")?.etaMins)
        assertEquals(15, headerStatus(live, withPulse, "SELF_PICKUP")?.etaMins)
        assertEquals(15, headerStatus(live, withPulse, "DINE_IN")?.etaMins)
        assertEquals("LOW", headerStatus(live, withPulse, "DELIVERY")?.load)
        assertNull(headerStatus(null, null, "DELIVERY"))
    }

    @Test fun headerPaceNormalisesServerLoadWords() {
        assertEquals("BUSY", headerStatus(store.copy(liveKitchenLoad = "HIGH", livePickupEtaMins = 30), null, "SELF_PICKUP")?.load)
        assertEquals("MODERATE", headerStatus(store.copy(liveKitchenLoad = "MEDIUM", livePickupEtaMins = 30), null, "SELF_PICKUP")?.load)
        for (load in listOf("LOW", "MODERATE", "BUSY")) assertTrue(Strings.table.containsKey("status.pace.$load"))
    }

    @Test fun fastFireBadgeOnlyForQuickDishes() {
        assertEquals(4, fastFireMinutes(lime))
        assertNull(fastFireMinutes(chickenSando))
        assertNull(fastFireMinutes(lime.copy(isAvailable = false)))
    }

    // ---------------------------------------------------------------- tracker map tiles

    @Test fun mapTilesAreKeylessOpenStreetMap() {
        assertEquals("https://tile.openstreetmap.org/{z}/{x}/{y}.png", MAP_TILE_TEMPLATE)
        val tile = mapTileFor(12.9396, 80.2335, zoom = 14) // Thoraipakkam
        assertEquals("https://tile.openstreetmap.org/14/${tile.x}/${tile.y}.png", tile.url)
        assertEquals(11843, tile.x)
        assertTrue(tile.y in 7500..7700)
        assertFalse(tile.url.contains("cartocdn"))
        assertTrue(tile.url.startsWith("https://tile.openstreetmap.org/"))
        assertFalse(tile.url.contains("api_key") || tile.url.contains("apikey") || tile.url.contains("key="))
    }

    @Test fun mapTilesSendTheAppUserAgentAndAVersionedCacheKey() {
        assertEquals(
            "SandosCustomer/${BuildConfig.VERSION_NAME} (+https://sandos-backend.onrender.com; contact: support@sandos.in)",
            MAP_TILE_USER_AGENT,
        )
        val tile = mapTileFor(13.0, 80.2)
        assertEquals("osm-v321", MAP_TILE_CACHE_VERSION)
        assertEquals("osm-v321/14/${tile.x}/${tile.y}", tile.cacheKey)
        assertFalse(tile.cacheKey == tile.url)
    }

    @Test fun noCartoTileUrlsRemainInTheApp() {
        val root = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
        val offenders = root.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
            .filter { it.readText().contains("cartocdn", ignoreCase = true) || it.readText().contains("basemaps.carto", ignoreCase = true) }
            .map { it.path }
            .toList()
        assertEquals(emptyList<String>(), offenders)
    }
}
