package com.sandos.app.domain.features

import com.sandos.app.BrandConfig
import com.sandos.app.data.MenuItem
import com.sandos.app.data.Order
import com.sandos.app.data.OrderItem
import com.sandos.app.data.YourUsual
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.ComboPart
import com.sandos.app.domain.comboDiscount
import com.sandos.app.domain.effectivePrice
import com.sandos.app.domain.invalidGroup
import com.sandos.app.domain.money
import com.sandos.app.domain.optionLabels
import com.sandos.app.domain.unitPrice
import com.sandos.app.i18n.tr
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- #15 Android 16 Promoted Live Update text
fun shortCriticalChipText(order: Order, language: String): String {
    if (order.status == "OUT_FOR_DELIVERY" && !order.deliveryPin.isNullOrBlank()) {
        return "PIN ${order.deliveryPin}"
    }
    val eta = order.etaMins?.takeIf { it > 0 }
    if (eta != null) return "${eta}m"
    return when (order.status) {
        "NEW" -> tr(language, "live.chip.new")
        "PREPARING" -> tr(language, "live.chip.prep")
        "READY" -> tr(language, "live.chip.ready")
        "OUT_FOR_DELIVERY" -> tr(language, "live.chip.out")
        else -> BrandConfig.BRAND_NAME
    }
}

// ---------------------------------------------------------------- #23 Live Cart Calorie & Protein Tally (Gym Mode)
data class CartNutritionTally(
    val totalKcal: Int,
    val totalProteinG: Double,
    val itemCount: Int,
)

fun estimateProteinG(item: MenuItem): Double {
    item.proteinG?.takeIf { it > 0 }?.let { return it }
    val hay = item.name.lowercase()
    return when {
        "chicken" in hay || "mutton" in hay || "tikka" in hay || "kebab" in hay -> 24.0
        "paneer" in hay || "egg" in hay || "cheese" in hay -> 16.0
        "sando" in hay || "parotta" in hay || "wrap" in hay -> 11.0
        else -> 3.0
    }
}

fun estimateCaloriesKcal(item: MenuItem): Int {
    item.caloriesKcal?.takeIf { it > 0 }?.let { return it }
    val hay = item.name.lowercase()
    return when {
        "combo" in hay || "platter" in hay -> 620
        "sando" in hay || "parotta" in hay || "burger" in hay -> 410
        "fries" in hay || "wings" in hay -> 290
        "tea" in hay || "coffee" in hay || "cooler" in hay || "mojito" in hay -> 110
        else -> 260
    }
}

fun computeCartNutrition(lines: List<CartLine>, catalogItems: List<MenuItem>): CartNutritionTally {
    if (lines.isEmpty()) return CartNutritionTally(0, 0.0, 0)
    val byId = catalogItems.associateBy { it.id }
    var kcal = 0
    var protein = 0.0
    var count = 0
    lines.forEach { line ->
        count += line.quantity
        if (line.comboItems.isNotEmpty()) {
            line.comboItems.forEach { part ->
                val item = byId[part.menuItemId]
                if (item != null) {
                    kcal += estimateCaloriesKcal(item) * part.quantity * line.quantity
                    protein += estimateProteinG(item) * part.quantity * line.quantity
                }
            }
        } else {
            val item = line.menuItemId?.let { byId[it] }
            if (item != null) {
                kcal += estimateCaloriesKcal(item) * line.quantity
                protein += estimateProteinG(item) * line.quantity
            } else {
                kcal += 320 * line.quantity
                protein += 10.0 * line.quantity
            }
        }
    }
    return CartNutritionTally(kcal, (protein * 10.0).roundToInt() / 10.0, count)
}

// ---------------------------------------------------------------- #24 Smart Substitution on Reorder
data class SubstitutionCandidate(
    val missingItemName: String,
    val missingOldPrice: Double,
    val quantity: Int,
    val replacement: MenuItem,
    val priceDelta: Double, // replacement effective price - missingOldPrice
)

data class SmartReorderPlan(
    val readyLines: List<CartLine>,
    val substitutions: List<SubstitutionCandidate>,
    val unrecoverableCount: Int,
)

fun planSmartReorder(order: Order, menu: List<MenuItem>): SmartReorderPlan {
    val byId = menu.associateBy { it.id }
    val available = menu.filter { it.isAvailable }
    val ready = mutableListOf<CartLine>()
    val subs = mutableListOf<SubstitutionCandidate>()
    var unrecoverable = 0

    order.items.filterNot { it.isFreebie }.forEach { past ->
        if (past.isCombo) {
            val parts = past.comboItems.map { it to byId[it.id] }
            if (parts.size >= 2 && parts.all { it.second?.isAvailable == true }) {
                val dishes = parts.map { it.second!! }
                ready += CartLine(
                    name = past.name,
                    isVeg = dishes.all { it.isVeg },
                    unitPrice = money(parts.sumOf { effectivePrice(it.second!!) * it.first.quantity } - comboDiscount(dishes)),
                    quantity = past.quantity,
                    itemTag = past.itemTag,
                    comboItems = parts.map { ComboPart(it.first.id, it.second!!.name, it.first.quantity) },
                )
            } else {
                unrecoverable++
            }
        } else {
            val item = past.menuItemId?.let { byId[it] }
            if (item != null && item.isAvailable) {
                val wanted = (past.modifiers.addOns + listOfNotNull(past.modifiers.selectedFlavor)).toSet()
                val picked = item.modifierGroups.flatMap { it.options }.filter { it.name in wanted && it.isAvailable }.map { it.id }
                if (invalidGroup(item, picked) == null) {
                    ready += CartLine(
                        menuItemId = item.id,
                        name = item.name,
                        isVeg = item.isVeg,
                        unitPrice = unitPrice(item, picked),
                        quantity = past.quantity,
                        optionIds = picked,
                        optionLabels = optionLabels(item, picked),
                        itemTag = past.itemTag,
                    )
                } else {
                    val alt = findBestSubstitute(past, item, available)
                    if (alt != null) {
                        val oldUnit = past.unitPrice.takeIf { it > 0 } ?: effectivePrice(item)
                        subs += SubstitutionCandidate(
                            missingItemName = past.name,
                            missingOldPrice = oldUnit,
                            quantity = past.quantity,
                            replacement = alt,
                            priceDelta = money(effectivePrice(alt) - oldUnit),
                        )
                    } else {
                        unrecoverable++
                    }
                }
            } else {
                val alt = findBestSubstitute(past, item, available)
                if (alt != null) {
                    val oldUnit = past.unitPrice.takeIf { it > 0 } ?: effectivePrice(alt)
                    subs += SubstitutionCandidate(
                        missingItemName = past.name,
                        missingOldPrice = oldUnit,
                        quantity = past.quantity,
                        replacement = alt,
                        priceDelta = money(effectivePrice(alt) - oldUnit),
                    )
                } else {
                    unrecoverable++
                }
            }
        }
    }
    return SmartReorderPlan(ready, subs, unrecoverable)
}

private fun findBestSubstitute(past: OrderItem, oldItem: MenuItem?, available: List<MenuItem>): MenuItem? {
    val pool = available.filter { it.id != past.menuItemId }
    if (pool.isEmpty()) return null
    val sameDiet = if (oldItem != null) pool.filter { it.isVeg == oldItem.isVeg } else pool
    val catPool = if (oldItem != null) sameDiet.filter { it.categoryId == oldItem.categoryId } else emptyList()
    val candidates = catPool.ifEmpty { sameDiet }.ifEmpty { pool }
    val targetPrice = past.unitPrice.takeIf { it > 0 } ?: oldItem?.let(::effectivePrice) ?: 180.0
    return candidates.minByOrNull { abs(effectivePrice(it) - targetPrice) }
}

fun buildCartLineWithDefaults(item: MenuItem, quantity: Int): CartLine {
    val requiredIds = item.modifierGroups.filter { it.isRequired && it.maxSelect == 1 }
        .mapNotNull { g -> g.options.firstOrNull { it.isAvailable }?.id }
    return CartLine(
        menuItemId = item.id,
        name = item.name,
        isVeg = item.isVeg,
        unitPrice = unitPrice(item, requiredIds),
        quantity = quantity,
        optionIds = requiredIds,
        optionLabels = optionLabels(item, requiredIds),
    )
}

// ---------------------------------------------------------------- #26 Phonetic Tanglish & Typo-Tolerant Search
object TanglishSearch {
    private val SYNONYMS: Map<String, List<String>> = mapOf(
        "parota" to listOf("parotta", "barotta", "porotta"),
        "parotta" to listOf("parota", "barotta", "porotta"),
        "barotta" to listOf("parotta", "parota"),
        "kaaram" to listOf("spicy", "fiery", "chilli", "pepper"),
        "karam" to listOf("spicy", "fiery", "chilli", "pepper"),
        "spicy" to listOf("kaaram", "karam", "peri", "chilli", "fiery"),
        "kozhi" to listOf("chicken"),
        "chiken" to listOf("chicken"),
        "chicken" to listOf("kozhi", "chiken"),
        "mohito" to listOf("mojito", "cooler"),
        "mojito" to listOf("mohito", "cooler"),
        "panir" to listOf("paneer"),
        "paneer" to listOf("panir"),
        "muttai" to listOf("egg"),
        "mutta" to listOf("egg"),
        "egg" to listOf("muttai", "mutta"),
        "kaapi" to listOf("coffee", "filter"),
        "caapi" to listOf("coffee", "filter"),
        "coffee" to listOf("kaapi", "caapi"),
        "chai" to listOf("tea", "masala"),
        "tea" to listOf("chai"),
        "sando" to listOf("sandos", "sandwich"),
        "sandwich" to listOf("sando", "sandos"),
        "biriyani" to listOf("biryani"),
        "biryani" to listOf("biriyani"),
        "saivam" to listOf("veg"),
    )

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    fun expandToken(token: String): Set<String> {
        val clean = token.lowercase().trim()
        if (clean.isBlank()) return emptySet()
        val out = linkedSetOf(clean)
        SYNONYMS[clean]?.let { out.addAll(it) }
        return out
    }

    fun matches(item: MenuItem, categoryName: String, query: String): Boolean {
        val raw = query.trim().lowercase()
        if (raw.isEmpty()) return true
        val hay = listOfNotNull(
            item.name,
            item.nameTa,
            item.description,
            item.descriptionTa,
            item.spiceLevel,
            categoryName,
            item.dietaryTags.joinToString(" "),
        ).joinToString(" ").lowercase()

        if (raw in hay) return true

        val hayWords = hay.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }
        val tokens = raw.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return true

        return tokens.all { token ->
            val forms = expandToken(token)
            forms.any { form ->
                if (form in hay) return@any true
                val maxDist = when {
                    form.length <= 3 -> 0
                    form.length <= 6 -> 1
                    else -> 2
                }
                if (maxDist == 0) false
                else hayWords.any { w -> abs(w.length - form.length) <= maxDist && levenshtein(w, form) <= maxDist }
            }
        }
    }
}

// ---------------------------------------------------------------- #17 AppFunctions Engine (pure Kotlin)
data class AppFunctionResult(
    val ok: Boolean,
    val headline: String,
    val details: String,
    val deepLink: String,
)

object SandosAppFunctionEngine {
    fun searchMenu(query: String, items: List<MenuItem>, language: String = "en"): AppFunctionResult {
        val hits = items.filter { it.isAvailable && TanglishSearch.matches(it, "", query) }.take(5)
        val names = hits.joinToString(", ") { it.name }
        return if (hits.isEmpty()) {
            AppFunctionResult(
                ok = false,
                headline = tr(language, "appfn.searchEmpty"),
                details = query,
                deepLink = "sandos://action/voice",
            )
        } else {
            AppFunctionResult(
                ok = true,
                headline = tr(language, "appfn.searchHits", "n" to hits.size),
                details = names,
                deepLink = "sandos://action/track",
            )
        }
    }

    fun reorderUsual(usual: YourUsual?, language: String = "en"): AppFunctionResult {
        if (usual == null) {
            return AppFunctionResult(
                ok = false,
                headline = tr(language, "appfn.noUsual"),
                details = "",
                deepLink = "sandos://action/voice",
            )
        }
        return AppFunctionResult(
            ok = true,
            headline = tr(language, "appfn.usualReady", "label" to usual.label),
            details = usual.label,
            deepLink = "sandos://action/usual",
        )
    }

    fun getActiveOrderStatus(order: Order?, language: String = "en"): AppFunctionResult {
        if (order == null) {
            return AppFunctionResult(
                ok = false,
                headline = tr(language, "appfn.noActiveOrder"),
                details = "",
                deepLink = "sandos://action/track",
            )
        }
        val stage = tr(language, "tracker.status.${order.status}")
        val eta = order.etaMins?.let { " · ~$it mins" }.orEmpty()
        return AppFunctionResult(
            ok = true,
            headline = "#${order.tokenNumber.removePrefix("#")} · $stage$eta",
            details = order.items.joinToString { "${it.quantity}× ${it.name}" },
            deepLink = "sandos://tracker/${order.id}",
        )
    }
}

// ---------------------------------------------------------------- #20 Cross-Device Continue On Link
fun continueOnDeepLink(route: String?, activeOrderId: Int?, groupCode: String?): String = when {
    activeOrderId != null -> "https://sandos.app/tracker/$activeOrderId"
    !groupCode.isNullOrBlank() -> "https://sandos.app/group/$groupCode"
    route == "group" -> "sandos://action/group"
    else -> "sandos://action/track"
}
