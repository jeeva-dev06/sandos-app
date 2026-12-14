package com.sandos.app

import com.sandos.app.data.VoiceItem
import com.sandos.app.data.VoiceParseResult
import com.sandos.app.data.VoiceSoldOut
import com.sandos.app.domain.MAX_ITEM_QTY
import com.sandos.app.voice.VoicePhase
import com.sandos.app.voice.VoiceOrderUiState
import com.sandos.app.voice.capTranscript
import com.sandos.app.voice.changeQuantity
import com.sandos.app.voice.matchOnDevice
import com.sandos.app.voice.setQuantity
import com.sandos.app.voice.toCartLines
import com.sandos.app.voice.voiceLanguageTag
import com.sandos.app.voice.voiceResultState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceOrderStateTest {
    private val sando = dish(101, price = 180.0, name = "Chicken Parotta Sando", veg = false)
    private val fries = dish(102, price = 150.0, name = "Loaded Fries")
    private val plainFries = dish(103, price = 90.0, name = "Fries")
    private val coffee = dish(104, price = 120.0, name = "Cold Coffee", veg = true)
    private val chicken65 = dish(105, price = 220.0, name = "Chicken 65", veg = false)
    private val soldOutDish = dish(106, price = 99.0, name = "Paneer Wrap", available = false)
    private val catalog = listOf(sando, fries, plainFries, coffee, chicken65, soldOutDish)

    private fun voiceItem(sku: String, qty: Int = 1, spice: String? = null, notes: String = "", price: Double = 10.0) =
        VoiceItem(menuItemId = sku.toIntOrNull() ?: 9000, sku = "SKU-$sku", name = "n$sku", unitPrice = price, quantity = qty, spiceLevel = spice, notes = notes)

    // ------------------------------------------------------------ backend mapping
    @Test fun `database id is the cart id and notes become the kitchen note`() {
        val result = VoiceParseResult(items = listOf(voiceItem("101", qty = 2, spice = "SPICY", notes = "no onion")))
        val state = voiceResultState(result, catalog)
        assertEquals(VoicePhase.Results, state.phase)
        val line = toCartLines(state, catalog).single()
        assertEquals(101, line.menuItemId)
        assertEquals("no onion", line.kitchenNote)
        assertEquals("SPICY", line.spiceLevel)
        assertEquals(2, line.quantity)
    }

    @Test fun `blank notes map to a null kitchen note`() {
        val state = voiceResultState(VoiceParseResult(items = listOf(voiceItem("102", notes = "  "))), catalog)
        assertNull(toCartLines(state, catalog).single().kitchenNote)
        assertNull(toCartLines(state, catalog).single().spiceLevel)
    }

    @Test fun `dish missing from the catalog keeps the voice price`() {
        val state = voiceResultState(VoiceParseResult(items = listOf(voiceItem("", price = 55.0))), catalog)
        val line = toCartLines(state, catalog).single()
        assertEquals(9000, line.menuItemId)
        assertEquals(55.0, line.unitPrice, 0.0)
        assertEquals("n", line.name.take(1))
    }

    @Test fun `cart line uses the catalog price name and veg flag`() {
        val state = voiceResultState(VoiceParseResult(items = listOf(voiceItem("101", price = 1.0))), catalog)
        val line = toCartLines(state, catalog).single()
        assertEquals(180.0, line.unitPrice, 0.0)
        assertEquals("Chicken Parotta Sando", line.name)
        assertEquals(false, line.isVeg)
    }

    @Test fun `catalog discount is honoured`() {
        val discounted = dish(110, price = 200.0).copy(discountPercent = 25.0)
        val state = voiceResultState(VoiceParseResult(items = listOf(voiceItem("110"))), listOf(discounted))
        assertEquals(150.0, state.lines.single().unitPrice, 0.0)
    }

    @Test fun `quantities are clamped on mapping`() {
        val state = voiceResultState(VoiceParseResult(items = listOf(voiceItem("101", qty = 99), voiceItem("102", qty = 0))), catalog)
        assertEquals(listOf(MAX_ITEM_QTY, 1), state.lines.map { it.quantity })
    }

    @Test fun `sold out and unmatched pass through`() {
        val result = VoiceParseResult(
            items = listOf(voiceItem("101")),
            unmatchedPhrases = listOf(" pizza ", ""),
            soldOut = listOf(VoiceSoldOut(menuItemId = 7, name = "Brownie", phrase = "brownie")),
        )
        val state = voiceResultState(result, catalog)
        assertEquals(listOf("pizza"), state.unmatched)
        assertEquals("Brownie", state.soldOut.single().name)
    }

    @Test fun `a dish the catalog marks unavailable moves to sold out`() {
        val state = voiceResultState(VoiceParseResult(items = listOf(voiceItem("106"))), catalog)
        assertTrue(state.lines.isEmpty())
        assertEquals(VoicePhase.Empty, state.phase)
        assertEquals("Paneer Wrap", state.soldOut.single().name)
    }

    @Test fun `no items gives the empty phase`() {
        val state = voiceResultState(VoiceParseResult(unmatchedPhrases = listOf("blah")), catalog, "blah")
        assertEquals(VoicePhase.Empty, state.phase)
        assertEquals("blah", state.transcript)
    }

    // ------------------------------------------------------------ quantity edits
    private fun twoLines() = voiceResultState(
        VoiceParseResult(items = listOf(voiceItem("101", qty = 2), voiceItem("104", qty = 1))), catalog,
    )

    @Test fun `plus and minus adjust and totals follow`() {
        var s = twoLines()
        assertEquals(2 * 180.0 + 120.0, s.total, 0.0)
        s = s.changeQuantity(1, +1)
        assertEquals(2, s.lines[1].quantity)
        s = s.changeQuantity(0, -1)
        assertEquals(1, s.lines[0].quantity)
        assertEquals(180.0 + 2 * 120.0, s.total, 0.0)
    }

    @Test fun `quantity is capped at the maximum`() {
        val s = twoLines().setQuantity(0, 500)
        assertEquals(MAX_ITEM_QTY, s.lines[0].quantity)
        assertEquals(MAX_ITEM_QTY, s.changeQuantity(0, 1).lines[0].quantity)
    }

    @Test fun `zero removes the line and the last removal empties the state`() {
        var s = twoLines().setQuantity(0, 0)
        assertEquals(1, s.lines.size)
        assertEquals("Cold Coffee", s.lines.single().name)
        s = s.changeQuantity(0, -1)
        assertTrue(s.lines.isEmpty())
        assertEquals(VoicePhase.Empty, s.phase)
        assertEquals(0.0, s.total, 0.0)
    }

    @Test fun `out of range index changes nothing`() {
        val s = twoLines()
        assertEquals(s, s.setQuantity(5, 3))
        assertEquals(VoiceOrderUiState(), VoiceOrderUiState().changeQuantity(0, 1))
    }

    // ------------------------------------------------------------ on-device matcher
    @Test fun `rendu chicken parotta sando is two of that dish`() {
        val r = matchOnDevice("rendu chicken parotta sando", catalog)
        val item = r.items.single()
        assertEquals(101, item.dishId)
        assertEquals(2, item.quantity)
        assertNull(item.spiceLevel)
        assertTrue(r.unmatchedPhrases.isEmpty())
    }

    @Test fun `oru loaded fries spicy kammiya is one mild loaded fries`() {
        val item = matchOnDevice("Oru loaded fries spicy kammiya", catalog).items.single()
        assertEquals(102, item.dishId)
        assertEquals(1, item.quantity)
        assertEquals("MILD", item.spiceLevel)
    }

    @Test fun `two segments split on and`() {
        val r = matchOnDevice("2 cold coffee and one fries", catalog)
        assertEquals(listOf(104, 103), r.items.map { it.dishId })
        assertEquals(listOf(2, 1), r.items.map { it.quantity })
    }

    @Test fun `splits on ampersand comma plus and um`() {
        val r = matchOnDevice("cold coffee & loaded fries, chicken parotta sando + fries um 3 cold coffee", catalog)
        assertEquals(listOf(104, 102, 101, 103), r.items.map { it.dishId })
        assertEquals(4, r.items.first().quantity) // the two coffee segments merge
    }

    @Test fun `spice hints`() {
        fun spice(text: String) = matchOnDevice(text, catalog).items.single().spiceLevel
        assertEquals("MILD", spice("less spicy loaded fries"))
        assertEquals("MILD", spice("loaded fries kammi spicy"))
        assertEquals("MILD", spice("mild loaded fries"))
        assertEquals("SPICY", spice("extra spicy loaded fries"))
        assertEquals("SPICY", spice("loaded fries jaasthi spicy"))
        assertEquals("SPICY", spice("romba spicy loaded fries"))
        assertEquals("SPICY", spice("spicy loaded fries"))
        assertEquals("MEDIUM", spice("medium loaded fries"))
        assertNull(spice("loaded fries"))
    }

    @Test fun `number words in Tanglish English digits and Tamil script`() {
        fun qty(text: String) = matchOnDevice(text, catalog).items.single().quantity
        assertEquals(1, qty("onnu cold coffee"))
        assertEquals(1, qty("ore cold coffee"))
        assertEquals(2, qty("irandu cold coffee"))
        assertEquals(3, qty("moonu cold coffee"))
        assertEquals(3, qty("munu cold coffee"))
        assertEquals(4, qty("naalu cold coffee"))
        assertEquals(4, qty("nalu cold coffee"))
        assertEquals(5, qty("anju cold coffee"))
        assertEquals(5, qty("ainthu cold coffee"))
        assertEquals(6, qty("six cold coffee"))
        assertEquals(7, qty("cold coffee x7"))
        assertEquals(2, qty("cold coffee 2x"))
        assertEquals(2, qty("ரெண்டு cold coffee"))
        assertEquals(1, qty("ஒரு cold coffee"))
        assertEquals(3, qty("மூணு cold coffee"))
        assertEquals(5, qty("அஞ்சு cold coffee"))
        assertEquals(1, qty("cold coffee"))
    }

    @Test fun `quantity is clamped to the maximum`() {
        assertEquals(MAX_ITEM_QTY, matchOnDevice("18 cold coffee and 18 cold coffee", catalog).items.single().quantity)
    }

    @Test fun `plurals and small typos match`() {
        assertEquals(101, matchOnDevice("2 chicken parotta sandos", catalog).items.single().dishId)
        assertEquals(104, matchOnDevice("one cold cofee", catalog).items.single().dishId)
        assertEquals(101, matchOnDevice("chiken paroota sando", catalog).items.single().dishId)
        assertEquals(103, matchOnDevice("two fries", catalog).items.single().dishId)
    }

    @Test fun `numbers above the cap stay part of the dish name`() {
        val item = matchOnDevice("2 chicken 65", catalog).items.single()
        assertEquals(105, item.dishId)
        assertEquals(2, item.quantity)
    }

    @Test fun `punctuation and case are ignored`() {
        val item = matchOnDevice("  Rendu, CHICKEN-parotta   sando!!  ", catalog).items.single()
        assertEquals(101, item.dishId)
        assertEquals(2, item.quantity)
    }

    @Test fun `gibberish is unmatched`() {
        val r = matchOnDevice("xyzzy plugh", catalog)
        assertTrue(r.items.isEmpty())
        assertEquals(listOf("xyzzy plugh"), r.unmatchedPhrases)
        assertEquals(VoicePhase.Empty, voiceResultState(r, catalog).phase)
    }

    @Test fun `matched and unmatched segments are separated`() {
        val r = matchOnDevice("one cold coffee and a flying saucer", catalog)
        assertEquals(listOf(104), r.items.map { it.dishId })
        assertEquals(listOf("a flying saucer"), r.unmatchedPhrases)
    }

    @Test fun `a single stray word does not match a longer dish`() {
        val r = matchOnDevice("chicken biryani", catalog)
        assertTrue(r.items.isEmpty())
        assertEquals(listOf("chicken biryani"), r.unmatchedPhrases)
    }

    @Test fun `unavailable dishes are reported sold out`() {
        val r = matchOnDevice("one paneer wrap", catalog)
        assertTrue(r.items.isEmpty())
        assertEquals(106, r.soldOut.single().menuItemId)
    }

    @Test fun `out of stock dishes are reported sold out`() {
        val r = matchOnDevice("one cold coffee", listOf(dish(1, name = "Cold Coffee", stock = 0)))
        assertTrue(r.items.isEmpty())
        assertEquals(1, r.soldOut.size)
    }

    @Test fun `empty and blank input`() {
        assertTrue(matchOnDevice("", catalog).items.isEmpty())
        assertTrue(matchOnDevice("   ,  ", catalog).unmatchedPhrases.isEmpty())
        assertTrue(matchOnDevice("oru", catalog).unmatchedPhrases.isNotEmpty())
    }

    @Test fun `matcher output feeds the cart mapping`() {
        val state = voiceResultState(matchOnDevice("rendu chicken parotta sando and oru loaded fries spicy kammiya", catalog), catalog)
        val lines = toCartLines(state, catalog)
        assertEquals(listOf(101, 102), lines.map { it.menuItemId })
        assertEquals(listOf(2, 1), lines.map { it.quantity })
        assertEquals(listOf(null, "MILD"), lines.map { it.spiceLevel })
        assertEquals(2 * 180.0 + 150.0, state.total, 0.0)
    }

    @Test fun `the matcher is deterministic`() {
        val text = "2 cold coffee and one fries and chicken sando"
        assertEquals(matchOnDevice(text, catalog), matchOnDevice(text, catalog))
    }

    // ------------------------------------------------------------ helpers
    @Test fun `transcript is trimmed and capped at 500 characters`() {
        assertEquals("hi", capTranscript("  hi  "))
        assertEquals(500, capTranscript("a".repeat(900)).length)
    }

    @Test fun `language tag follows the app language`() {
        assertEquals("ta-IN", voiceLanguageTag("ta"))
        assertEquals("en-IN", voiceLanguageTag("en"))
    }

}
