package com.sandos.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sandos.app.data.MemoryPreferences
import com.sandos.app.data.MemoryTokenStore
import com.sandos.app.data.Network
import com.sandos.app.data.Settings
import com.sandos.app.data.TokenPair
import com.sandos.app.fixtureText
import com.sandos.app.state.AccountViewModel
import com.sandos.app.state.CartViewModel
import com.sandos.app.state.Deps
import com.sandos.app.state.GroupViewModel
import com.sandos.app.state.MenuViewModel
import com.sandos.app.state.OrdersViewModel
import com.sandos.app.state.PersonalViewModel
import com.sandos.app.state.RewardsViewModel
import com.sandos.app.state.V45ViewModel
import com.sandos.app.ui.theme.SandosTheme
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.max
import kotlin.math.min

/** A phone the layout suite renders on: its size in dp and the user's font scale. */
data class Device(val name: String, val widthDp: Int, val heightDp: Int, val fontScale: Float = 1f)

val COMPACT = Device("compact 360x640", 360, 640)
val COMPACT_LARGE_TEXT = Device("compact 360x640 @1.3x", 360, 640, 1.3f)
val STANDARD = Device("standard 412x915", 412, 915)
val DEVICES = listOf(COMPACT, COMPACT_LARGE_TEXT, STANDARD)
val LANGUAGES = listOf("en", "ta")

/**
 * A fake sandos-backend on MockWebServer: every request is recorded, replies are keyed "METHOD /path"
 * (path without the /api/v1/app prefix) and fall back to 404, exactly what the app sees from a missing route.
 */
class FakeBackend {
    val server = MockWebServer()
    val requests = CopyOnWriteArrayList<Pair<String, String>>()
    /** Every reply body this backend was given: what the server says is data, never UI copy. */
    val served = CopyOnWriteArrayList<String>()
    private val replies = ConcurrentHashMap<String, MutableList<MockResponse>>()

    /** Runs on the server thread for each request (before its reply is picked): lets a test change replies on cue. */
    @Volatile var onRequest: ((String) -> Unit)? = null

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath.removePrefix("/api/v1/app").removePrefix("/api/v1")
                val key = request.method + " " + path
                requests += key to request.body.readUtf8()
                onRequest?.invoke(key)
                val queue = replies[key] ?: return MockResponse().setResponseCode(404).setBody("""{"detail":"Not found"}""")
                synchronized(queue) {
                    return (if (queue.size > 1) queue.removeAt(0) else queue[0]).clone()
                }
            }
        }
        server.start()
        reply("GET /catalog", fixtureText("catalog.json"))
        reply("GET /config", fixtureText("config.json"))
        reply("GET /stores", fixtureText("stores.json"))
        reply("GET /me", fixtureText("me.json"))
        reply("POST /quote", fixtureText("quote.json"))
        reply("GET /orders", """{"orders":[],"total":0}""")
        reply("GET /addresses", """{"addresses":[]}""")
        reply("GET /favorites", """{"favorites":[]}""")
    }

    /** Sets the reply for [key]; several bodies are served in order, the last one repeating. */
    fun reply(key: String, vararg bodies: String, code: Int = 200) {
        served += bodies
        replies[key] = bodies.map { MockResponse().setResponseCode(code).setBody(it) }.toMutableList()
    }

    /** Several replies with their own status codes, served in order (the last repeats): a failure, then success. */
    fun replySequence(key: String, vararg replies: Pair<Int, String>) {
        served += replies.map { it.second }
        this.replies[key] = replies.map { (code, body) -> MockResponse().setResponseCode(code).setBody(body) }.toMutableList()
    }

    fun replyError(key: String, code: Int, detail: String) {
        served += detail
        replies[key] = mutableListOf(MockResponse().setResponseCode(code).setBody("""{"detail":"$detail"}"""))
    }

    fun bodiesOf(key: String): List<String> = requests.filter { it.first == key }.map { it.second }

    fun shutdown() = server.shutdown()
}

/** The real view models behind a fake backend, with navigation recorded instead of performed. */
class Harness(val backend: FakeBackend = FakeBackend(), settings: Settings = Settings(storeCode = "THORAIPAKKAM", mode = "SELF_PICKUP")) {
    val prefs = MemoryPreferences(settings)
    val tokens = MemoryTokenStore(TokenPair("a", "r"))
    val deps = Deps(Network(tokens, { backend.server.url("/").toString() }).api, tokens, prefs)
    val routes = CopyOnWriteArrayList<String>()
    val menu = MenuViewModel(deps, "3.4.0")
    val cart = CartViewModel(deps, quoteDelayMs = 0)
    val account = AccountViewModel(deps)
    val orders = OrdersViewModel(deps)
    val app = AppModel(
        deps, menu, cart, account, orders, GroupViewModel(deps), RewardsViewModel(deps), PersonalViewModel(deps),
        V45ViewModel(deps),
        mediaUrl = { it }, appVersion = "3.4.0",
        go = { routes += it }, back = { routes += "back" }, setServerUrl = {},
    )

    fun language(code: String) = prefs.update { it.copy(language = code) }

    /** What SandosRoot does on launch: config, menu and the signed-in account. */
    fun boot() {
        menu.checkConfig()
        menu.refresh()
        account.load()
    }
}

/**
 * Waits for [condition] while draining Robolectric's paused main looper: network replies resume view-model
 * coroutines on the main thread, which Compose's own waitUntil (frame clock only) never runs.
 */
fun ComposeContentTestRule.awaitState(timeoutMs: Long = 15_000, what: () -> String = { "condition" }, condition: () -> Boolean) {
    val end = System.currentTimeMillis() + timeoutMs
    val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
    while (!condition()) {
        looper.idle()
        mainClock.advanceTimeByFrame()
        if (condition()) break
        if (System.currentTimeMillis() > end) throw AssertionError("timed out waiting for ${what()}")
        Thread.sleep(5)
    }
    looper.idle()
}

/** Boots the harness and waits until the menu is on screen. */
fun ComposeContentTestRule.awaitBoot(h: Harness) {
    h.boot()
    awaitState(30_000, {
        val st = h.menu.state.value
        "the menu: error=${st.error} loading=${st.loading} requests=${h.backend.requests.map { it.first }}"
    }) { h.menu.state.value.catalog != null }
}

/** Renders [content] in the app theme on [device], in [language]. */
fun ComposeContentTestRule.render(harness: Harness, device: Device, language: String, content: @Composable () -> Unit) {
    harness.language(language)
    setContent {
        // The Robolectric window is the phone (@Config qualifiers + fontScale on each suite).
        check(LocalDensity.current.fontScale == device.fontScale) { "suite font scale ${LocalDensity.current.fontScale} != ${device.fontScale}" }
        SandosTheme("light", language) {
            Box(Modifier.fillMaxSize().testTag(DEVICE_FRAME)) { content() }
        }
    }
}

const val DEVICE_FRAME = "device-frame"

/** Robolectric window for every layout test: big enough for the largest device frame. */
const val WINDOW_QUALIFIERS = "w412dp-h915dp-mdpi"

/** One problem the layout check found. */
data class LayoutIssue(val kind: String, val detail: String)

private fun SemanticsNode.label(): String {
    val tag = config.getOrNull(SemanticsProperties.TestTag)
    val text = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
        ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
        ?: children.firstNotNullOfOrNull { c -> c.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } }
    return listOfNotNull(tag?.let { "#$it" }, text?.take(40)?.let { "\"$it\"" }).joinToString(" ").ifEmpty { "node ${id}" }
}

private fun SemanticsNode.isInteractive(): Boolean =
    config.contains(SemanticsActions.OnClick) || config.contains(SemanticsActions.SetText) ||
        config.contains(SemanticsProperties.ToggleableState)

private fun SemanticsNode.allNodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.allNodes() }

/** The node's bounds clipped by every scrolling or clipping ancestor: what the user can actually see. */
private fun SemanticsNode.visibleBounds(): Rect = boundsInRoot

private fun overlapArea(a: Rect, b: Rect): Float {
    val w = min(a.right, b.right) - max(a.left, b.left)
    val h = min(a.bottom, b.bottom) - max(a.top, b.top)
    return if (w > 0 && h > 0) w * h else 0f
}

private fun SemanticsNode.isAncestorOf(other: SemanticsNode): Boolean {
    var p = other.parent
    while (p != null) {
        if (p.id == id) return true
        p = p.parent
    }
    return false
}

/** Ancestors that scroll: a control under a scroll container may legitimately sit outside the viewport. */
private fun SemanticsNode.insideScroller(): Boolean {
    var p = parent
    while (p != null) {
        if (p.config.contains(SemanticsProperties.VerticalScrollAxisRange) ||
            p.config.contains(SemanticsProperties.HorizontalScrollAxisRange)) return true
        p = p.parent
    }
    return false
}

/**
 * Inspects every visible interactive control and text node on screen and reports:
 *  - two interactive controls (neither inside the other) whose bounds overlap by more than [tolerancePx]² area
 *    and 25% of the smaller one: a tap would land on the wrong control;
 *  - an interactive control or text that is not inside a scroller and pokes out of the window horizontally
 *    (clipped off-screen), or is squeezed to zero width/height while carrying text.
 */
fun ComposeContentTestRule.findUiOverlapsOrClipping(device: Device, tolerancePx: Float = 4f): List<LayoutIssue> {
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    mainClock.advanceTimeBy(1_000)
    // Sheets and dialogs are windows of their own: each root is checked against its own bounds.
    return onAllNodes(isRoot()).fetchSemanticsNodes().flatMap { root -> issuesIn(root, device, tolerancePx) }.distinct()
}

private fun issuesIn(root: SemanticsNode, device: Device, tolerancePx: Float): List<LayoutIssue> {
    val window = root.boundsInRoot
    val nodes = root.allNodes().drop(1).filter { it.config.getOrNull(SemanticsProperties.TestTag) != DEVICE_FRAME }
    val issues = mutableListOf<LayoutIssue>()
    // A scrim / backdrop (a sheet's "Close sheet" layer) spans the window behind the content: not a control.
    val windowArea = window.width * window.height
    val interactive = nodes.filter {
        it.isInteractive() && !it.visibleBounds().isEmpty && it.visibleBounds().let { r -> r.width * r.height } < windowArea * 0.85f
    }

    for (i in interactive.indices) for (j in i + 1 until interactive.size) {
        val a = interactive[i]
        val b = interactive[j]
        if (a.isAncestorOf(b) || b.isAncestorOf(a)) continue
        val ra = a.visibleBounds()
        val rb = b.visibleBounds()
        val area = overlapArea(ra, rb)
        val smaller = min(ra.width * ra.height, rb.width * rb.height)
        if (area > tolerancePx * tolerancePx && smaller > 0 && area / smaller > 0.25f) {
            issues += LayoutIssue("overlap", "${a.label()} overlaps ${b.label()} on ${device.name}")
        }
    }
    // A control whose own label is cut short ("Place ord…", a Tamil tab squeezed to "பிடி…") is a defect.
    val roles = setOf(androidx.compose.ui.semantics.Role.Button, androidx.compose.ui.semantics.Role.Tab,
        androidx.compose.ui.semantics.Role.Checkbox, androidx.compose.ui.semantics.Role.Switch, androidx.compose.ui.semantics.Role.RadioButton)
    for (n in interactive) {
        if (n.config.getOrNull(SemanticsProperties.Role) !in roles) continue
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        runCatching { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts) }
        val cut = layouts.any { lr -> (0 until lr.lineCount).any { lr.isLineEllipsized(it) } || lr.didOverflowHeight }
        if (cut) issues += LayoutIssue("truncated", "${n.label()} label is cut short on ${device.name}")
    }
    for (n in nodes) {
        // boundsInRoot is clipped by every ancestor, which hides exactly the overflow we look for: use the
        // node's own laid-out rectangle.
        val r = Rect(n.positionInRoot, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat()))
        val hasText = n.config.contains(SemanticsProperties.Text)
        if (!(n.isInteractive() || hasText)) continue
        if (n.insideScroller()) continue
        if (r.isEmpty && hasText && (r.width <= 0f || r.height <= 0f) && r.left in window.left..window.right &&
            r.top in window.top..window.bottom) {
            // squeezed to nothing inside the window (zero size, not merely scrolled away)
            if (r.width == 0f && r.height > 0f) issues += LayoutIssue("squeezed", "${n.label()} has no width on ${device.name}")
            continue
        }
        if (r.left < window.left - 1f || r.right > window.right + 1f || (r.top < window.bottom && r.bottom > window.bottom + 1f && !n.insideScroller() && r.top > window.top)) {
            issues += LayoutIssue("clipped", "${n.label()} spans ${r.left.toInt()}..${r.right.toInt()} outside 0..${window.right.toInt()} on ${device.name}")
        }
    }
    return issues.distinct()
}

/** Fails with every overlap and clipping problem on screen. */
fun ComposeContentTestRule.assertNoUiOverlapsOrClipping(device: Device, context: String = "") {
    val issues = findUiOverlapsOrClipping(device)
    if (issues.isNotEmpty()) {
        throw AssertionError("Layout problems $context:\n" + issues.joinToString("\n") { " - [${it.kind}] ${it.detail}" })
    }
}
