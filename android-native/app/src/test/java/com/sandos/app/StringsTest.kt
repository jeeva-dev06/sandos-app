package com.sandos.app

import com.sandos.app.data.ApiException
import com.sandos.app.data.clientMessage
import com.sandos.app.data.userMessage
import com.sandos.app.domain.DELIVERY_PRESETS
import com.sandos.app.domain.DIP_KEYS
import com.sandos.app.domain.DIP_OPTIONS
import com.sandos.app.domain.MenuFilter
import com.sandos.app.domain.paymentMethods
import com.sandos.app.domain.timelineSteps
import com.sandos.app.i18n.Strings
import com.sandos.app.i18n.tr
import com.sandos.app.ui.isEnglish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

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
            listOf("CHECKED_OUT", "EXPIRED").map { "group.status.$it" } +
            DIP_OPTIONS.map { DIP_KEYS[it] ?: "dip for $it" }
        assertEquals(emptyList<String>(), keys.filterNot { it in Strings.table })
    }

    @Test fun tamilCopyHasNoEnglishWordsLeft() {
        // The developer-only server setting shows URL syntax on purpose.
        val leaks = Strings.table.filterKeys { !it.startsWith("server.") }
            .filterValues { (_, ta) -> isEnglish(ta.replace(placeholder, " "), emptyList()) }
            .map { (key, pair) -> "$key: ${pair.second}" }
        assertEquals(emptyList<String>(), leaks)
    }

    @Test fun appErrorFallbacksAreTranslatedAndServerDetailsAreNot() {
        assertEquals("Can't reach Sandos. Check your connection.", IOException("down").userMessage("en"))
        assertEquals(tr("ta", "err.offline"), IOException("down").userMessage("ta"))
        assertEquals(tr("ta", "err.generic"), clientMessage("ta", "Something went wrong"))
        assertEquals(tr("ta", "err.genericCode", "code" to 502), ApiException(502, "Something went wrong (502)").userMessage("ta"))
        assertEquals(tr("ta", "razorpay.unavailable"), clientMessage("ta", "razorpay.unavailable"))
        assertEquals("Store is closed", ApiException(409, "Store is closed").userMessage("ta"))
    }

    @Test fun unknownKeysFallBackAndPlaceholdersAreFilled() {
        assertTrue(tr("en", "menu.onlyLeft", "n" to 3).contains("3"))
        assertTrue(tr("ta", "menu.onlyLeft", "n" to 3).contains("3"))
        assertTrue(tr("ta", "menu.onlyLeft", "n" to 3) != tr("en", "menu.onlyLeft", "n" to 3))
        assertEquals("missing.key", tr("ta", "missing.key"))
    }
}
