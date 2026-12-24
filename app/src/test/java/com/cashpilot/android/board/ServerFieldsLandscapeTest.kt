package com.cashpilot.android.board

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.cashpilot.android.ui.board.OnboardServer
import com.cashpilot.android.ui.board.PairResult
import com.cashpilot.android.ui.theme.CashPilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * On a phone in landscape the keyboard leaves about 150 dp. The field being
 * typed in must be whole inside it, and the buttons still reachable.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w780dp-h360dp-land-xhdpi")
class ServerFieldsLandscapeTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun everyFieldStaysVisibleAboveTheKeyboard() {
        val open = 150.dp
        var height by mutableStateOf(336.dp)
        rule.setContent {
            CashPilotTheme(darkTheme = true) {
                // The theme's surface makes its child fill the window, so the shrinking box sits in another.
                Box {
                    Box(Modifier.fillMaxWidth().height(height)) {
                        OnboardServer("https://a.example", "key", {}, {}, PairResult.NONE, "phone", {}, {}, {})
                    }
                }
            }
        }
        for (label in listOf("Server address", "API key", "Server key")) {
            height = 336.dp
            rule.waitForIdle()
            val field = rule.onNode(hasSetTextAction() and hasText(label, substring = true))
            field.performScrollTo().performClick().assertIsFocused()
            height = open
            rule.waitForIdle()
            field.assertIsFocused()
            val b = field.getUnclippedBoundsInRoot()
            val shown = field.fetchSemanticsNode().boundsInRoot.height / rule.density.density
            assertEquals("$label is cut off: $b", (b.bottom - b.top).value, shown, 1f)
            assertTrue("$label is under the keyboard: $b", b.bottom <= open)
        }
        rule.onNodeWithText("Test connection").performScrollTo()
        assertTrue(rule.onNodeWithText("Test connection").getUnclippedBoundsInRoot().bottom <= open)
    }
}
