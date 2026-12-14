package com.sandos.app

import com.sandos.app.domain.DELIVERY_PRESETS
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.paymentMethods
import com.sandos.app.domain.timelineSteps
import com.sandos.app.i18n.Strings
import com.sandos.app.i18n.tr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StringsTest {
    private val placeholder = Regex("\\{\\w+\\}")

    @Test fun everyStringHasBothLanguagesWithTheSamePlaceholders() {
        Strings.table.forEach { (key, pair) ->
            assertTrue(key, pair.first.isNotBlank() && pair.second.isNotBlank())
            assertEquals(key, placeholder.findAll(pair.first).map { it.value }.toSet(), placeholder.findAll(pair.second).map { it.value }.toSet())
        }
    }

    @Test fun everyKeyUsedByTheUiExists() {
        val literal = Regex("""\bt\(\s*"([a-zA-Z0-9_.]+)"\s*[,)]""")
        val used = File("src/main/java").walk().filter { it.extension == "kt" }
            .flatMap { file -> literal.findAll(file.readText()).map { it.groupValues[1] } }.toSet()
        assertTrue("source scan found only ${used.size}", used.size > 100)
        assertEquals(emptySet<String>(), used - Strings.table.keys)
    }

    @Test fun keysBuiltAtRuntimeExist() {
        val keys = listOf("DELIVERY", "SELF_PICKUP", "DINE_IN").map { "mode.$it" } +
            listOf("MORNING", "LUNCH", "EVENING", "LATE_NIGHT").map { "home.greeting.$it" } +
            (timelineSteps("DELIVERY") + "CANCELLED").map { "tracker.status.$it" } +
            listOf("LOW", "MODERATE", "BUSY").map { "pulse.$it" } +
            (paymentMethods("DELIVERY") + paymentMethods("DINE_IN")).map { "pay.$it" } +
            DELIVERY_PRESETS.map { "preset.$it" } + MenuFilter.entries.map { it.labelKey } +
            listOf("main", "side", "beverage").map { "combo.$it" } + (1..4).map { "delete.lose$it" } +
            listOf("Home", "Work", "Other").map { "label.$it" } +
            listOf("MISSING", "SPILLED", "WRONG_ITEM", "COLD", "OTHER").map { "issue.$it" } +
            listOf("CHECKED_OUT", "EXPIRED").map { "group.status.$it" }
        assertEquals(emptyList<String>(), keys.filterNot { it in Strings.table })
    }

    @Test fun unknownKeysFallBackAndPlaceholdersAreFilled() {
        assertTrue(tr("en", "menu.onlyLeft", "n" to 3).contains("3"))
        assertTrue(tr("ta", "menu.onlyLeft", "n" to 3).contains("3"))
        assertTrue(tr("ta", "menu.onlyLeft", "n" to 3) != tr("en", "menu.onlyLeft", "n" to 3))
        assertEquals("missing.key", tr("ta", "missing.key"))
    }
}
