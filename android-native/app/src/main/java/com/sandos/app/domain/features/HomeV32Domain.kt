package com.sandos.app.domain.features

import com.sandos.app.data.Catalog
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Quote
import com.sandos.app.data.Store
import com.sandos.app.data.YourUsual
import com.sandos.app.data.features.HappyHourInfo
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.kitchenPulseOf
import com.sandos.app.domain.matches
import com.sandos.app.domain.orderableDish

// ---------------------------------------------------------------- Unified smart filter rail

/** The quick chips shown on the Home filter rail, in order. Spicy lives under Vibes ("Spicy & Fiery"). */
val RAIL_FILTERS: List<MenuFilter> = listOf(MenuFilter.VEG, MenuFilter.BESTSELLER, MenuFilter.UNDER_199)

/** Everything that narrows the Home menu, gathered in one place so the screen, the badge and the tests agree. */
data class HomeFilters(
    val query: String = "",
    val categoryId: Int? = null,
    val filters: Set<MenuFilter> = emptySet(),
    val expressOnly: Boolean = false,
    val mood: CravingMood? = null,
    val dietaryOnly: Boolean = false,
    val dietaryPrefs: List<String> = emptyList(),
) {
    /** Chips and vibes switched on (not the search text or category, which have their own controls). */
    val activeCount: Int
        get() = filters.size + (if (expressOnly) 1 else 0) + (if (mood != null) 1 else 0) +
            (if (dietaryOnly && dietaryPrefs.isNotEmpty()) 1 else 0)

    val hasActiveFilters: Boolean get() = activeCount > 0

    /** True when anything at all narrows the list, so the empty state should offer a reset. */
    val narrowed: Boolean get() = hasActiveFilters || query.isNotBlank() || categoryId != null
}

/** One predicate for the Home list: search (Tamil and Tanglish aware), category, chips, Express, vibe and dietary passport. */
fun matchesHomeFilters(item: MenuItem, categoryName: String, f: HomeFilters): Boolean =
    (f.query.isBlank() || TanglishSearch.matches(item, categoryName, f.query)) &&
        (f.categoryId == null || item.categoryId == f.categoryId) &&
        matches(item, f.filters) &&
        (!f.expressOnly || isExpressDish(item, categoryName)) &&
        (f.mood == null || matchesMood(item, f.mood)) &&
        (!f.dietaryOnly || f.dietaryPrefs.isEmpty() || matchesDietaryPassport(item, f.dietaryPrefs))

fun filterHomeMenu(catalog: Catalog?, f: HomeFilters): List<MenuItem> {
    if (catalog == null) return emptyList()
    val names = catalog.categories.associateBy({ it.id }, { it.name })
    return catalog.items.filter { matchesHomeFilters(it, names[it.categoryId].orEmpty(), f) }
}

/** The rail's "Clear" chip: switches every chip and vibe off and keeps search and category. */
fun HomeFilters.clearedChips(): HomeFilters = copy(filters = emptySet(), expressOnly = false, mood = null, dietaryOnly = false)

/** The empty state's "Reset filters": back to the full menu. */
fun HomeFilters.resetAll(): HomeFilters = clearedChips().copy(query = "", categoryId = null)

// ---------------------------------------------------------------- Your Usual de-duplication

/** Menu ids of the dishes in the customer's usual basket that can be ordered right now. */
fun usualDishIds(usual: YourUsual?, items: List<MenuItem>): Set<Int> =
    usual?.items.orEmpty().mapNotNull { orderableDish(items, it.dishId)?.id }.toSet()

/** A shelf shown right under "Your Usual" without repeating the usual's dishes. */
fun withoutUsual(shelf: List<MenuItem>, usualIds: Set<Int>): List<MenuItem> =
    if (usualIds.isEmpty()) shelf else shelf.filterNot { it.id in usualIds }

/**
 * Keeps every dish in the menu but moves the usual's dishes out of the first [lead] places, so the
 * same dish never sits right under the "Your Usual" strip. Order is otherwise kept.
 */
fun deferUsualFromLead(items: List<MenuItem>, usualIds: Set<Int>, lead: Int = 2): List<MenuItem> {
    if (usualIds.isEmpty() || items.isEmpty()) return items
    val others = items.filterNot { it.id in usualIds }
    if (others.isEmpty()) return items
    val head = others.take(lead)
    val headIds = head.map { it.id }.toSet()
    return head + items.filterNot { it.id in headIds }
}

// ---------------------------------------------------------------- Promo quick-apply

/** Normalised coupon code: trimmed and upper-case, or null when blank. */
fun normalisePromoCode(code: String?): String? = code?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }

/** Whether [code] is the coupon in use: [chosenCode] picked in the app, or already accepted by the server's [quote]. */
fun isPromoApplied(chosenCode: String?, quote: Quote?, code: String): Boolean {
    val wanted = normalisePromoCode(code) ?: return false
    return normalisePromoCode(chosenCode) == wanted || normalisePromoCode(quote?.appliedOfferCode) == wanted
}

/** The Happy Hour code the pill can apply right now, or null when there is nothing to apply. */
fun happyHourCode(info: HappyHourInfo?): String? =
    info?.takeIf { it.enabled && it.liveNow }?.let { normalisePromoCode(it.offerCode) }

// ---------------------------------------------------------------- Honest header status

/** The one live status line in the Home header: a mode-aware ETA and the kitchen's pace. */
data class HeaderStatus(val etaMins: Int?, val load: String)

/**
 * Single source of truth for the header ETA. Delivery uses the live delivery ETA; Pickup and Dine-In
 * use the kitchen's prep estimate. The pace comes from the same kitchen pulse, so the two never disagree.
 */
fun headerStatus(store: Store?, catalog: Catalog?, mode: String): HeaderStatus? {
    store ?: return null
    val pulse = kitchenPulseOf(store, catalog)
    val prep = pulse?.estimatedPrepMins?.takeIf { it > 0 }
    val eta = when (mode) {
        "DELIVERY" -> store.liveDeliveryEtaMins ?: store.estimatedDeliveryMins ?: prep
        else -> prep ?: store.livePickupEtaMins
    }
    val load = when ((pulse?.loadLevel ?: store.liveKitchenLoad).uppercase()) {
        "HIGH", "BUSY" -> "BUSY"
        "MEDIUM", "MODERATE" -> "MODERATE"
        else -> "LOW"
    }
    return HeaderStatus(eta?.takeIf { it > 0 }, load)
}

/** "~10m" fast-fire badge for quick dishes, or null for everything else. */
fun fastFireMinutes(item: MenuItem, categoryName: String = ""): Int? {
    if (!isExpressDish(item, categoryName)) return null
    return (item.prepTimeMins ?: 10).coerceIn(1, 12)
}
