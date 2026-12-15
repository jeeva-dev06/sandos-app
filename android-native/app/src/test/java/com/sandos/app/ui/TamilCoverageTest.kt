package com.sandos.app.ui

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.sandos.app.data.SandosJson
import com.sandos.app.domain.CartLine
import com.sandos.app.ui.shortBranchName
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.sandos.app.ui.features.CateringSheet
import com.sandos.app.ui.features.LocalMapsApiKey
import com.sandos.app.ui.features.LocalRazorpayOpener
import com.sandos.app.ui.screens.AddressesScreen
import com.sandos.app.ui.screens.AuthScreen
import com.sandos.app.ui.screens.CheckoutScreen
import com.sandos.app.ui.screens.ComboSheet
import com.sandos.app.ui.screens.DeleteAccountScreen
import com.sandos.app.ui.screens.DishSheet
import com.sandos.app.ui.screens.FavoritesScreen
import com.sandos.app.ui.screens.GroupScreen
import com.sandos.app.ui.screens.HomeScreen
import com.sandos.app.ui.screens.LegalScreen
import com.sandos.app.ui.screens.OrdersScreen
import com.sandos.app.ui.screens.plainMarkdown
import com.sandos.app.ui.screens.ProfileScreen
import com.sandos.app.ui.screens.RewardsScreen
import com.sandos.app.ui.screens.TrackerScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tamil coverage: every customer screen, rendered in Tamil against the fake backend, shows no English UI copy —
 * on first paint and after every button, chip, tab and toggle has been pressed (so sheets, dialogs, empty states
 * and snackbar notices are read too). Text and accessibility labels both count. What the server sends (dish
 * names, people, addresses, its error details) is data and stays as written; brand, payment and tax
 * abbreviations stay in Latin script, and dates and times keep their English format.
 *
 * The window is very tall so lazy lists compose every row instead of only the first screenful.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h2600dp-mdpi")
class TamilCoverageTest {
    @get:Rule val rule = createComposeRule()
    private val h = Harness()
    private val tall = Device("tall 412x2600", 412, 2600)

    @After fun stop() = h.backend.shutdown()

    private fun fillCart() {
        h.cart.add(CartLine(menuItemId = 1, name = "Chicken Loaded Fries", isVeg = false, unitPrice = 189.0, quantity = 2)) { 99 }
        h.cart.add(CartLine(menuItemId = 5, name = "Crispy Veg Parotta Sandwich", unitPrice = 149.0)) { 99 }
    }

    /** Renders [content] in Tamil, presses everything on it and fails on any English left on screen. */
    private fun probe(screen: String, content: @Composable () -> Unit) {
        rule.render(h, tall, "ta") {
            CompositionLocalProvider(LocalMapsApiKey provides "", LocalRazorpayOpener provides { _, _, _ -> true }) { content() }
        }
        rule.awaitBoot(h)
        idle()
        val found = sortedSetOf<String>()
        fun read() {
            if (h.prefs.value.language != "ta") {
                // The language switch is on screen too: pressing "English" is not a leak, so switch back first.
                h.language("ta")
                h.deps.notice.value = null
                idle()
                return
            }
            rule.englishOnScreen(data()).forEach { found += it }
            h.deps.notice.value?.let { if (isEnglish(it, data())) found += "notice: $it" }
            h.deps.notice.value = null
        }
        read()
        rule.pressEverything(max = 90) { idle(); read() }
        assertEquals("English left on $screen in Tamil", emptyList<String>(), found.toList())
    }

    private fun idle() = rule.awaitState { true }

    /**
     * Server strings (every JSON string value the fake backend served, and the short branch name the app makes
     * from a store name, and policies as the app prints them) plus the cart lines this test added.
     */
    private fun data(): List<String> {
        val served = h.backend.served.flatMap { body -> runCatching { jsonStrings(SandosJson.parseToJsonElement(body)) }.getOrElse { listOf(body) } }
        return (served + served.map(::shortBranchName) + served.map(::plainMarkdown) + h.cart.state.value.lines.map { it.name } + "Not found")
            .filter { it.length >= 3 }.distinct()
    }

    private fun jsonStrings(e: JsonElement): List<String> = when (e) {
        is JsonPrimitive -> if (e.isString) listOf(e.content) else emptyList()
        is JsonArray -> e.flatMap(::jsonStrings)
        is JsonObject -> e.values.flatMap(::jsonStrings)
    }

    @Test fun home() = probe("Home") { HomeScreen(h.app) }

    @Test fun checkoutPickup() {
        fillCart()
        probe("Checkout (pickup)") { CheckoutScreen(h.app) }
    }

    @Test fun orders() {
        h.backend.reply(
            "GET /orders",
            BackendPayloads.list(BackendPayloads.scheduledUpcoming(), BackendPayloads.bulkUpcoming(), BackendPayloads.order(id = 5, status = "COMPLETED")),
        )
        probe("Orders") { OrdersScreen(h.app) }
    }

    @Test fun trackerOutForDelivery() {
        h.backend.reply("GET /orders/7", BackendPayloads.wrap(BackendPayloads.outForDelivery()))
        probe("Tracker (out for delivery)") { TrackerScreen(h.app, 7) }
    }

    @Test fun trackerScheduled() {
        h.backend.reply("GET /orders/11", BackendPayloads.wrap(BackendPayloads.scheduledUpcoming()))
        probe("Tracker (scheduled)") { TrackerScreen(h.app, 11) }
    }

    @Test fun trackerCompleted() {
        h.backend.reply("GET /orders/5", BackendPayloads.wrap(BackendPayloads.order(id = 5, status = "COMPLETED")))
        probe("Tracker (completed)") { TrackerScreen(h.app, 5) }
    }

    @Test fun trackerCancelled() {
        h.backend.reply("GET /orders/6", BackendPayloads.wrap(BackendPayloads.order(id = 6, token = "#S-006", status = "CANCELLED")))
        probe("Tracker (cancelled)") { TrackerScreen(h.app, 6) }
    }

    @Test fun profile() = probe("Profile") { ProfileScreen(h.app) }

    @Test fun favorites() = probe("Favourites") { FavoritesScreen(h.app) }

    @Test fun rewards() = probe("Rewards") { RewardsScreen(h.app, null) }

    @Test fun group() = probe("Group order") { GroupScreen(h.app) }

    @Test fun catering() = probe("Bulk catering") { CateringSheet(h.app) {} }

    @Test fun addresses() = probe("Addresses") { AddressesScreen(h.app) }

    @Test fun legal() = probe("Legal") { LegalScreen(h.app) }

    @Test fun deleteAccount() = probe("Delete account") { DeleteAccountScreen(h.app) }

    @Test fun signIn() = probe("Sign in") { AuthScreen(h.app) }

    @Test fun dish() = probe("Dish sheet") {
        val item = h.app.items().firstOrNull { it.modifierGroups.isNotEmpty() } ?: h.app.items().firstOrNull()
        if (item != null) DishSheet(h.app, item, onDismiss = {})
    }

    @Test fun combo() = probe("Combo builder") { ComboSheet(h.app) {} }
}

/**
 * Words that stay in Latin script in the Tamil UI: brand, payment rails, tax and unit abbreviations.
 * Anything else made of three or more Latin letters on a Tamil screen is English that was never translated.
 */
private val LATIN_OK = listOf(
    "Sandos", "Sando", "UPI", "GSTIN", "CGST", "SGST", "GST", "FSSAI", "OTP", "KOT", "PIN", "App Store", "Play Store",
    "Razorpay", "WhatsApp", "Google", "Apple", "INR", "COD", "SND", "SAC", "PAN", "PDF", "BBQ", "QR", "Wi-Fi", "GPS",
    "GPay", "PhonePe", "Paytm", "BHIM", "SANDOS", "kcal", "OpenStreetMap", "ZIP", "IST", "BDAYTREAT",
    // A language's own name, and the typed word the server checks to delete an account.
    "English", "Tanglish", "DELETE",
    // Voice-ordering examples are spoken Tanglish on purpose: they show what the microphone understands.
    "Rendu chicken parotta sando", "Oru loaded fries spicy kammiya",
    // Material's own scrim behind every bottom sheet: its TalkBack label comes from the sheet window, which
    // follows the phone's language. (The sheet's drag handle follows the app's language.)
    "Close sheet",
)

/** Dates and times stay in English format on both platforms ("Thu 17 Dec, 12:30 PM"). */
private val DATE_TOKENS = Regex(
    "\\b(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun|Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\\b|\\d{1,2}:\\d{2}\\s?(?:AM|PM|am|pm)|\\b(?:AM|PM)\\b",
)

/** Codes and ids (S-001, #P-0042, SND-7K2QXM, HAPPY15), e-mail addresses and URLs are not prose. */
private val CODES = Regex("https?://\\S+|[\\w.-]+@[\\w.-]+|\\b[A-Z0-9]+(?:[-_/][A-Z0-9]+)+\\b|\\b[A-Z]{2,}\\d+\\b")

/** Whether [text] still holds English once [data], Latin brand words, dates and codes are set aside. */
fun isEnglish(text: String, data: List<String>): Boolean {
    var rest = text.replace(CODES, " ")
    for (k in (data + LATIN_OK).filter { it.isNotBlank() }.distinct().sortedByDescending { it.length }) rest = rest.replace(k, " ")
    rest = rest.replace(DATE_TOKENS, " ")
    return Regex("[A-Za-z]{3,}").containsMatchIn(rest)
}

/** Every text and accessibility label on screen (all windows: sheets and dialogs too), once each. */
fun ComposeContentTestRule.visibleTexts(): Set<String> {
    val out = linkedSetOf<String>()
    onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false).forEach { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text.trim() }
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { out += it.trim() }
        n.config.getOrNull(SemanticsProperties.StateDescription)?.let { out += it.trim() }
    }
    return out.filter { it.isNotBlank() }.toSet()
}

fun ComposeContentTestRule.englishOnScreen(data: List<String>): List<String> = visibleTexts().filter { isEnglish(it, data) }

/**
 * Presses every enabled clickable once, in screen order, re-reading the tree after each press (a press can open
 * a sheet that adds controls). A press that throws (an intent Robolectric cannot start) is skipped.
 */
fun ComposeContentTestRule.pressEverything(max: Int, afterEach: () -> Unit) {
    val total = minOf(onAllNodes(hasClickAction()).fetchSemanticsNodes(atLeastOneRootRequired = false).size, max)
    for (i in 0 until total) {
        val nodes = onAllNodes(hasClickAction()).fetchSemanticsNodes(atLeastOneRootRequired = false)
        val node = nodes.getOrNull(i) ?: continue
        if (node.config.getOrNull(SemanticsProperties.Disabled) != null) continue
        runCatching { onAllNodes(hasClickAction())[i].performSemanticsAction(SemanticsActions.OnClick) }
        afterEach()
    }
}
