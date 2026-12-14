package com.sandos.app.ui

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The overlap / clipping check itself: it must catch what it is meant to catch, and pass clean layouts. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp-xhdpi")
class LayoutCheckSelfTest {
    @get:Rule val rule = createComposeRule()
    private val h = Harness()

    @After fun stop() = h.backend.shutdown()

    @Test fun catchesTwoButtonsStackedOnEachOther() {
        rule.render(h, COMPACT, "en") {
            Box {
                Box(Modifier.size(120.dp, 48.dp).clickable {}.testTag("a")) { Text("Pay") }
                Box(Modifier.offset(30.dp, 10.dp).size(120.dp, 48.dp).clickable {}.testTag("b")) { Text("Cancel") }
            }
        }
        val issues = rule.findUiOverlapsOrClipping(COMPACT)
        assertTrue(issues.toString(), issues.any { it.kind == "overlap" && "#a" in it.detail && "#b" in it.detail })
    }

    @Test fun catchesAButtonPushedOffScreen() {
        rule.render(h, COMPACT, "en") {
            Row {
                Box(Modifier.requiredWidth(330.dp))
                Box(Modifier.requiredSize(80.dp, 48.dp).clickable {}.testTag("late")) { Text("Retry") }
            }
        }
        val issues = rule.findUiOverlapsOrClipping(COMPACT)
        assertTrue(issues.toString(), issues.any { it.kind == "clipped" && "#late" in it.detail })
    }

    @Test fun passesSideBySideButtons() {
        rule.render(h, COMPACT, "en") {
            Row {
                Box(Modifier.size(120.dp, 48.dp).clickable {}) { Text("Pay") }
                Box(Modifier.size(120.dp, 48.dp).clickable {}) { Text("Cancel") }
            }
        }
        rule.assertNoUiOverlapsOrClipping(COMPACT)
    }
}
