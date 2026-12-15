package com.sandos.app.ui

import com.sandos.app.BrandConfig
import com.sandos.app.data.MenuItem

private val BRAND_PREFIX = Regex("^${Regex.escape(BrandConfig.BRAND_NAME)}\\b[\\s\\-–—·:|,]*", RegexOption.IGNORE_CASE)

/**
 * "SANDOS Thoraipakkam, Chennai" → "Thoraipakkam": drops the brand prefix and the trailing city,
 * so the branch never truncates on words the customer already knows.
 */
fun shortBranchName(name: String): String {
    val clean = name.trim()
    return clean.replace(BRAND_PREFIX, "").substringBefore(',').trim().ifEmpty { clean }
}

private val FALLBACK_HINTS = listOf("Chicken Loaded Fries", "Parotta Sando", "Cold Coffee")

/** Dish names for the rotating search hint: bestsellers first, then the house favourites. */
fun searchHints(items: List<MenuItem>, limit: Int = 4): List<String> {
    val picks = (items.filter { it.isBestseller && it.isAvailable } + items.filter { it.isAvailable })
        .map { it.name.trim() }.filter { it.isNotEmpty() && it.length <= 26 }.distinct().take(limit)
    return picks.ifEmpty { FALLBACK_HINTS }
}

/** One decimal place, so a 4.0 average never reads as "4.0000001". */
fun ratingLabel(avg: Double): String = String.format(java.util.Locale.ENGLISH, "%.1f", avg)
