package com.sandos.app.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.sandos.app.domain.CartLine
import com.sandos.app.ui.features.CateringSheet
import com.sandos.app.ui.features.LocalMapsApiKey
import com.sandos.app.ui.screens.CheckoutScreen
import com.sandos.app.ui.screens.FavoritesScreen
import com.sandos.app.ui.screens.GroupScreen
import com.sandos.app.ui.screens.HomeScreen
import com.sandos.app.ui.screens.OrdersScreen
import com.sandos.app.ui.screens.ProfileScreen
import com.sandos.app.ui.screens.RewardsScreen
import com.sandos.app.ui.screens.TrackerScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every major screen and fails on overlapping controls, clipped text or a wrapped token.
 * Each subclass is one phone (its Robolectric window and font scale); each runs in English and Tamil.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class LayoutSuite(private val device: Device, private val language: String) {
    @get:Rule val rule = createComposeRule()
    private val h = Harness()

    @After fun stop() = h.backend.shutdown()

    private fun show(screen: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.render(h, device, language) {
            CompositionLocalProvider(LocalMapsApiKey provides "") { content() }
        }
        rule.awaitBoot(h)
        rule.assertNoUiOverlapsOrClipping(device, "on $screen ($language, ${device.name})")
    }

    @Test fun home() = show("Home") { HomeScreen(h.app) }

    @Test fun checkout() {
        h.cart.add(CartLine(menuItemId = 1, name = "Chicken Loaded Fries", isVeg = false, unitPrice = 189.0, quantity = 2)) { 99 }
        h.cart.add(CartLine(menuItemId = 5, name = "Crispy Veg Parotta Sandwich", unitPrice = 149.0)) { 99 }
        show("Checkout") { CheckoutScreen(h.app) }
    }

    @Test fun ordersWithScheduledAndBulk() {
        h.backend.reply(
            "GET /orders",
            BackendPayloads.list(BackendPayloads.scheduledUpcoming(), BackendPayloads.bulkUpcoming(), BackendPayloads.order(id = 5, status = "COMPLETED")),
        )
        show("Orders") { OrdersScreen(h.app) }
        rule.awaitState(what = { "3 orders" }) { h.orders.state.value.orders.size == 3 }
        rule.assertNoUiOverlapsOrClipping(device, "on Orders with #P- tokens ($language)")
        rule.assertSingleLine("order-token-11")
        rule.assertSingleLine("order-token-12")
        rule.onNodeWithTag("order-type-11", useUnmergedTree = true).assertExistsCompat()
        rule.onNodeWithTag("order-type-12", useUnmergedTree = true).assertExistsCompat()
    }

    @Test fun trackerOutForDelivery() {
        val o = BackendPayloads.outForDelivery()
        h.backend.reply("GET /orders/7", BackendPayloads.wrap(o))
        show("Tracker (out for delivery)") { TrackerScreen(h.app, 7) }
        rule.awaitState(what = { "order 7" }) { h.orders.state.value.current?.id == 7 }
        rule.assertNoUiOverlapsOrClipping(device, "on the live tracker ($language)")
    }

    @Test fun trackerScheduledUpcoming() {
        h.backend.reply("GET /orders/11", BackendPayloads.wrap(BackendPayloads.scheduledUpcoming()))
        show("Tracker (scheduled)") { TrackerScreen(h.app, 11) }
        rule.awaitState(what = { "order 11" }) { h.orders.state.value.current?.id == 11 }
        rule.assertNoUiOverlapsOrClipping(device, "on the scheduled tracker ($language)")
        rule.assertSingleLine("tracker-token")
    }

    @Test fun profile() = show("Profile") { ProfileScreen(h.app) }

    @Test fun favorites() = show("Favourites") { FavoritesScreen(h.app) }

    @Test fun rewards() = show("Rewards") { RewardsScreen(h.app, null) }

    @Test fun group() = show("Group order") { GroupScreen(h.app) }

    @Test fun cateringSheet() = show("Bulk catering") { CateringSheet(h.app) {} }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExistsCompat() = assertExists()

/** The tagged text lays out on exactly one line (a "#P-0001" token must never wrap). */
fun ComposeContentTestRule.assertSingleLine(tag: String) {
    val node = onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
    val results = mutableListOf<TextLayoutResult>()
    node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    val r = results.first()
    assertEquals("$tag wraps: ${r.layoutInput.text}", 1, r.lineCount)
    // With softWrap = false Compose reports the paragraph at the constraint width, so hasVisualOverflow is not
    // meaningful: the drawn line must end inside the text's own box, and the box inside the screen.
    val lineEnd = r.getLineRight(0)
    assert(lineEnd <= r.size.width + 0.5f) { "$tag is cut off: line ends at $lineEnd px in a ${r.size.width} px box" }
    val window = onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().first().boundsInRoot
    assert(node.boundsInRoot.right <= window.right + 0.5f) { "$tag runs off screen: ${node.boundsInRoot} in $window" }
}

private object Langs {
    @JvmStatic fun both(): List<Array<Any>> = LANGUAGES.map { arrayOf(it) }
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp-xhdpi")
class CompactPhoneLayoutTest(language: String) : LayoutSuite(COMPACT, language) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun langs() = Langs.both()
    }
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
class CompactPhoneLargeTextLayoutTest(language: String) : LayoutSuite(COMPACT_LARGE_TEXT, language) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun langs() = Langs.both()
    }
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class StandardPhoneLayoutTest(language: String) : LayoutSuite(STANDARD, language) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun langs() = Langs.both()
    }
}
