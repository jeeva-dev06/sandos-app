package com.sandos.app.voice

import com.sandos.app.data.MenuItem
import com.sandos.app.data.SandosApi
import com.sandos.app.data.VoiceItem
import com.sandos.app.data.VoiceParseBody
import com.sandos.app.data.VoiceParseResult
import com.sandos.app.data.VoiceSoldOut
import com.sandos.app.domain.CartLine
import com.sandos.app.domain.MAX_ITEM_QTY
import com.sandos.app.domain.effectivePrice
import retrofit2.HttpException
import java.io.IOException

/*
 * Voice ordering state and logic. Pure Kotlin so it runs on the JVM: the recognizer
 * (VoiceInputController) and the sheet only feed text in and render [VoiceOrderUiState].
 */

/** The server rejects transcripts longer than this. */
const val VOICE_MAX_CHARS = 500

enum class VoicePhase { Idle, Listening, Parsing, Results, Empty, Error }

/** One recognised dish. [quantity] is editable; [note] is the KOT note ("" when none). */
data class VoiceLine(
    val dishId: Int,
    val name: String,
    val nameTa: String = "",
    val imageUrl: String? = null,
    val unitPrice: Double,
    val quantity: Int = 1,
    val spiceLevel: String? = null,
    val note: String = "",
    val isVeg: Boolean = true,
)

data class VoiceOrderUiState(
    val phase: VoicePhase = VoicePhase.Idle,
    val transcript: String = "",
    /** Live words while the recognizer is still listening. */
    val partial: String = "",
    val lines: List<VoiceLine> = emptyList(),
    val unmatched: List<String> = emptyList(),
    val soldOut: List<VoiceSoldOut> = emptyList(),
) {
    val total: Double get() = lines.sumOf { it.unitPrice * it.quantity }
}

// ---------------------------------------------------------------- reducers
fun VoiceOrderUiState.listening(): VoiceOrderUiState =
    copy(phase = VoicePhase.Listening, partial = "", lines = emptyList(), unmatched = emptyList(), soldOut = emptyList())

fun VoiceOrderUiState.withPartial(text: String): VoiceOrderUiState = copy(phase = VoicePhase.Listening, partial = text)

fun VoiceOrderUiState.parsing(transcript: String): VoiceOrderUiState =
    copy(phase = VoicePhase.Parsing, transcript = transcript, partial = "", lines = emptyList(), unmatched = emptyList(), soldOut = emptyList())

fun VoiceOrderUiState.failed(): VoiceOrderUiState = copy(phase = VoicePhase.Error, partial = "")

/** Sets one line's quantity: 0 or less removes it, anything above [MAX_ITEM_QTY] is capped. */
fun VoiceOrderUiState.setQuantity(index: Int, quantity: Int): VoiceOrderUiState {
    if (index !in lines.indices) return this
    val next = if (quantity <= 0) {
        lines.filterIndexed { i, _ -> i != index }
    } else {
        lines.mapIndexed { i, line -> if (i == index) line.copy(quantity = quantity.coerceAtMost(MAX_ITEM_QTY)) else line }
    }
    val phase = if (next.isEmpty() && this.phase == VoicePhase.Results) VoicePhase.Empty else this.phase
    return copy(lines = next, phase = phase)
}

fun VoiceOrderUiState.changeQuantity(index: Int, delta: Int): VoiceOrderUiState =
    lines.getOrNull(index)?.let { setQuantity(index, it.quantity + delta) } ?: this

/** The cart lines for the recognised dishes, priced from the catalog when the dish is in it. */
fun toCartLines(state: VoiceOrderUiState, catalogItems: List<MenuItem>): List<CartLine> {
    val byId = catalogItems.associateBy { it.id }
    return state.lines.map { line ->
        val item = byId[line.dishId]
        CartLine(
            menuItemId = line.dishId,
            name = item?.name ?: line.name,
            isVeg = item?.isVeg ?: line.isVeg,
            unitPrice = item?.let { effectivePrice(it) } ?: line.unitPrice,
            quantity = line.quantity.coerceIn(1, MAX_ITEM_QTY),
            spiceLevel = line.spiceLevel,
            kitchenNote = line.note.trim().ifBlank { null },
        )
    }
}

/** "ta-IN" for the Tamil UI, "en-IN" otherwise. */
fun voiceLanguageTag(appLanguage: String): String = if (appLanguage == "ta") "ta-IN" else "en-IN"

/** Trimmed and capped to what the server accepts. */
fun capTranscript(text: String): String = text.trim().take(VOICE_MAX_CHARS).trim()

// ---------------------------------------------------------------- backend result mapping
private fun MenuItem.sellable(): Boolean = isAvailable && stockCount?.let { it > 0 } != false

/**
 * Maps a parse result to the sheet state. Dishes the catalog knows are priced and named from it;
 * ones it marks unavailable move to [VoiceOrderUiState.soldOut].
 */
fun voiceResultState(result: VoiceParseResult, catalogItems: List<MenuItem>, transcript: String = result.rawTranscript): VoiceOrderUiState {
    val byId = catalogItems.associateBy { it.id }
    val soldOut = result.soldOut.toMutableList()
    val lines = ArrayList<VoiceLine>()
    for (v in result.items) {
        val item = byId[v.dishId]
        if (item != null && !item.sellable()) {
            soldOut += VoiceSoldOut(menuItemId = item.id, name = item.name)
            continue
        }
        lines += VoiceLine(
            dishId = v.dishId,
            name = item?.name ?: v.name,
            nameTa = item?.nameTa?.takeIf { it.isNotBlank() } ?: v.nameTa,
            imageUrl = (item?.imageUrl ?: v.imageUrl).takeUnless { it.isNullOrBlank() },
            unitPrice = item?.let { effectivePrice(it) } ?: v.unitPrice,
            quantity = v.quantity.coerceIn(1, MAX_ITEM_QTY),
            spiceLevel = v.spiceLevel?.trim()?.uppercase()?.takeIf { it in SPICE_LEVELS },
            note = v.notes.trim(),
            isVeg = item?.isVeg ?: true,
        )
    }
    val unmatched = result.unmatchedPhrases.map { it.trim() }.filter { it.isNotEmpty() }
    return VoiceOrderUiState(
        phase = if (lines.isEmpty()) VoicePhase.Empty else VoicePhase.Results,
        transcript = transcript,
        lines = lines,
        unmatched = unmatched,
        soldOut = soldOut.distinctBy { it.menuItemId to it.name },
    )
}

/**
 * Parses with the backend; a v4.2 server (404/405/501) or a network failure falls back to
 * [matchOnDevice] so voice ordering works either way. Other HTTP errors propagate.
 */
suspend fun parseVoice(api: SandosApi, text: String, storeCode: String?, catalogItems: List<MenuItem>): VoiceParseResult {
    val transcript = capTranscript(text)
    return try {
        api.voiceParse(VoiceParseBody(transcript, storeCode))
    } catch (e: HttpException) {
        if (e.code() in FALLBACK_CODES) matchOnDevice(transcript, catalogItems) else throw e
    } catch (_: IOException) {
        matchOnDevice(transcript, catalogItems)
    }
}

private val FALLBACK_CODES = setOf(404, 405, 501)
private val SPICE_LEVELS = setOf("MILD", "MEDIUM", "SPICY")

// ---------------------------------------------------------------- on-device matcher
private val NUMBER_WORDS: Map<String, Int> = mapOf(
    "oru" to 1, "onnu" to 1, "ore" to 1, "one" to 1, "ஒரு" to 1, "ஒன்னு" to 1, "ஒன்று" to 1,
    "rendu" to 2, "irandu" to 2, "two" to 2, "ரெண்டு" to 2, "இரண்டு" to 2,
    "moonu" to 3, "munu" to 3, "mooney" to 3, "three" to 3, "மூணு" to 3, "மூன்று" to 3,
    "naalu" to 4, "nalu" to 4, "naangu" to 4, "four" to 4, "நாலு" to 4, "நான்கு" to 4,
    "anju" to 5, "ainthu" to 5, "five" to 5, "அஞ்சு" to 5, "ஐந்து" to 5,
    "aaru" to 6, "six" to 6, "ஆறு" to 6,
    "ezhu" to 7, "yezhu" to 7, "seven" to 7, "ஏழு" to 7,
    "ettu" to 8, "eight" to 8, "எட்டு" to 8,
    "onbathu" to 9, "onbadhu" to 9, "nine" to 9, "ஒன்பது" to 9,
    "pathu" to 10, "padhu" to 10, "ten" to 10, "பத்து" to 10,
)

private val MILD_WORDS = setOf("mild", "kammiya", "kammi", "kami", "kammiyaa", "less")
private val HOT_WORDS = setOf("spicy", "jaasthi", "jasthi", "jaadhi", "romba")
private val MEDIUM_WORDS = setOf("medium")
private val SPLIT_WORDS = setOf("and", "um", "|", "உம்", "மற்றும்")
private val FILLER_WORDS = setOf(
    "please", "pls", "plz", "venum", "vendum", "kudunga", "kodunga", "thara", "tharuga", "with", "a", "an", "the", "of",
    "get", "me", "i", "want", "need", "order", "add", "to", "cart", "pannunga", "plate", "plates", "piece", "pieces",
    "pc", "pcs", "no", "nos", "also", "then", "ok", "okay", "extra",
)

private fun isWordChar(ch: Char): Boolean = Character.isLetterOrDigit(ch) ||
    Character.getType(ch).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }

/** Lower-cases, turns "&", "+" and "," into a split marker and replaces other punctuation with spaces. */
private fun tokenise(text: String): List<String> = buildString {
    for (ch in text.lowercase()) {
        append(
            when {
                ch == '&' || ch == '+' || ch == ',' -> " | "
                isWordChar(ch) -> ch
                else -> ' '
            },
        )
    }
}.split(' ').filter { it.isNotEmpty() }

private fun quantityOf(token: String): Int? =
    NUMBER_WORDS[token] ?: token.removeSuffix("x").removePrefix("x").toIntOrNull()?.takeIf { it in 1..MAX_ITEM_QTY }

/** Plurals: "fries" -> "fry", "wraps" -> "wrap". */
private fun stem(token: String): String = when {
    token.length > 4 && token.endsWith("ies") -> token.dropLast(3) + "y"
    token.length > 3 && token.endsWith("s") && !token.endsWith("ss") -> token.dropLast(1)
    else -> token
}

private fun distance(a: String, b: String): Int {
    var prev = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val cur = IntArray(b.length + 1)
        cur[0] = i
        for (j in 1..b.length) {
            cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        }
        prev = cur
    }
    return prev[b.length]
}

/** Equal after de-pluralising, or within one typo (two for long words); short words must match exactly. */
private fun tokensMatch(query: String, dish: String): Boolean {
    val q = stem(query)
    val d = stem(dish)
    if (q == d) return true
    val shortest = minOf(q.length, d.length)
    val allowed = when {
        shortest >= 9 -> 2
        shortest >= 5 -> 1
        else -> 0
    }
    return allowed > 0 && distance(q, d) <= allowed
}

private class Candidate(val item: MenuItem, val matched: Int, val coverage: Double, val dishTokens: Int)

private fun bestMatch(content: List<String>, catalog: List<MenuItem>): Pair<MenuItem, Double>? {
    var best: Candidate? = null
    for (item in catalog) {
        val names = listOfNotNull(item.name, item.nameTa?.takeIf { it.isNotBlank() })
        for (name in names) {
            val dishTokens = tokenise(name).filter { it != "|" }
            if (dishTokens.isEmpty()) continue
            val matched = content.count { q -> dishTokens.any { tokensMatch(q, it) } }
            if (matched == 0 || matched * 2 <= content.size) continue
            val c = Candidate(item, matched, matched.toDouble() / dishTokens.size, dishTokens.size)
            val current = best
            if (current == null || better(c, current)) best = c
        }
    }
    return best?.let { it.item to it.matched.toDouble() / content.size }
}

private fun better(a: Candidate, b: Candidate): Boolean = when {
    a.matched != b.matched -> a.matched > b.matched
    a.coverage != b.coverage -> a.coverage > b.coverage
    a.dishTokens != b.dishTokens -> a.dishTokens < b.dishTokens
    else -> a.item.id < b.item.id
}

private fun spiceOf(tokens: List<String>): String? = when {
    tokens.any { it in MILD_WORDS } -> "MILD"
    tokens.any { it in MEDIUM_WORDS } -> "MEDIUM"
    tokens.any { it in HOT_WORDS } -> "SPICY"
    else -> null
}

private fun splitSegments(tokens: List<String>): List<List<String>> {
    val out = ArrayList<List<String>>()
    var current = ArrayList<String>()
    for (t in tokens) {
        if (t in SPLIT_WORDS) {
            // A lone quantity ("rendu, chicken sando") belongs to the dish that follows it.
            if (current.isNotEmpty() && !current.all { quantityOf(it) != null }) {
                out += current
                current = ArrayList()
            }
        } else {
            current += t
        }
    }
    if (current.isNotEmpty()) out += current
    return out
}

/**
 * Deterministic fallback for a backend without `/voice-parse`: splits the text into one segment per
 * dish, reads quantity (Tamil, Tanglish, English words or digits) and spice hints, then fuzzy-matches
 * the remaining words against dish names. Segments that match nothing are returned as unmatched.
 */
fun matchOnDevice(text: String, catalogItems: List<MenuItem>): VoiceParseResult {
    val transcript = capTranscript(text)
    val items = ArrayList<VoiceItem>()
    val unmatched = ArrayList<String>()
    val soldOut = ArrayList<VoiceSoldOut>()
    for (segment in splitSegments(tokenise(transcript))) {
        var quantity: Int? = null
        val content = ArrayList<String>()
        var hasOther = false
        for (token in segment) {
            val n = quantityOf(token)
            when {
                n != null -> if (quantity == null) quantity = n
                token in MILD_WORDS || token in HOT_WORDS || token in MEDIUM_WORDS -> hasOther = true
                token in FILLER_WORDS -> Unit
                else -> content += token
            }
        }
        val phrase = segment.joinToString(" ")
        if (content.isEmpty()) {
            if (hasOther || quantity != null) unmatched += phrase
            continue
        }
        val match = bestMatch(content, catalogItems)
        if (match == null) {
            unmatched += phrase
            continue
        }
        val (item, confidence) = match
        if (!item.sellable()) {
            soldOut += VoiceSoldOut(menuItemId = item.id, name = item.name, phrase = phrase)
            continue
        }
        val spice = spiceOf(segment)
        val qty = (quantity ?: 1).coerceIn(1, MAX_ITEM_QTY)
        val at = items.indexOfFirst { it.dishId == item.id && it.spiceLevel == spice }
        if (at >= 0) {
            val existing = items[at]
            items[at] = existing.copy(quantity = (existing.quantity + qty).coerceAtMost(MAX_ITEM_QTY))
        } else {
            items += VoiceItem(
                menuItemId = item.id,
                sku = item.id.toString(),
                name = item.name,
                nameTa = item.nameTa.orEmpty(),
                imageUrl = item.imageUrl.orEmpty(),
                unitPrice = effectivePrice(item),
                quantity = qty,
                spiceLevel = spice,
                notes = "",
                confidence = confidence,
            )
        }
    }
    return VoiceParseResult(items = items, unmatchedPhrases = unmatched, soldOut = soldOut, rawTranscript = transcript)
}
