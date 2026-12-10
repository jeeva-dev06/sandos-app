package com.sandos.app

import com.sandos.app.data.MenuItem
import com.sandos.app.i18n.Strings
import com.sandos.app.i18n.plural
import com.sandos.app.ui.ratingLabel
import com.sandos.app.ui.searchHints
import com.sandos.app.ui.shortBranchName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiFormatTest {
    @Test fun cartCountUsesSingularForOne() {
        assertEquals("1 item", plural("en", 1, "cart.item", "cart.items"))
        assertEquals("2 items", plural("en", 2, "cart.item", "cart.items"))
        assertEquals("0 items", plural("en", 0, "cart.item", "cart.items"))
        assertTrue(plural("ta", 1, "cart.item", "cart.items").startsWith("1 "))
    }

    @Test fun noEnglishCopyReadsOneWithAPluralNoun() {
        val pairs = listOf(
            "cart.item" to "cart.items",
            "checkout.mealPackLeftOne" to "checkout.mealPackLeft",
            "profile.nextTierOne" to "profile.nextTier",
            "rewards.day" to "rewards.days",
        )
        pairs.forEach { (one, many) ->
            assertTrue(one, one in Strings.table && many in Strings.table)
            val singular = plural("en", 1, one, many)
            assertTrue(singular, !Regex("\\b1 \\w+s\\b").containsMatchIn(singular))
        }
    }

    @Test fun branchNameDropsTheBrandPrefix() {
        assertEquals("Thoraipakkam", shortBranchName("SANDOS Thoraipakkam"))
        assertEquals("Thoraipakkam", shortBranchName("SANDOS Thoraipakkam, Chennai"))
        assertEquals("Thoraipakkam", shortBranchName("Sandos - Thoraipakkam"))
        assertEquals("Velachery", shortBranchName("  sandos · Velachery "))
        assertEquals("Thoraipakkam", shortBranchName("Thoraipakkam"))
        assertEquals("Sandos", shortBranchName("Sandos"))
        assertEquals("Sandoskar Street", shortBranchName("Sandoskar Street"))
    }

    @Test fun searchHintsPreferAvailableBestsellers() {
        val items = listOf(
            MenuItem(id = 1, name = "Plain Toast", price = 50.0),
            MenuItem(id = 2, name = "Parotta Sando", price = 180.0, isBestseller = true),
            MenuItem(id = 3, name = "Sold Out Shake", price = 120.0, isBestseller = true, isAvailable = false),
        )
        val hints = searchHints(items)
        assertEquals("Parotta Sando", hints.first())
        assertTrue("Sold Out Shake" !in hints)
        assertEquals(listOf("Chicken Loaded Fries", "Parotta Sando", "Cold Coffee"), searchHints(emptyList()))
    }

    @Test fun ratingShowsOneDecimal() {
        assertEquals("4.5", ratingLabel(4.5))
        assertEquals("4.0", ratingLabel(4.0))
        assertEquals("3.3", ratingLabel(3.3333))
    }
}
