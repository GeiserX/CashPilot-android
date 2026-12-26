package com.cashpilot.android.board

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.cashpilot.android.ui.board.BoardActions
import com.cashpilot.android.ui.board.PairResult
import com.cashpilot.android.ui.board.ServerForm
import com.cashpilot.android.ui.board.SettingsActions
import com.cashpilot.android.ui.board.SettingsScreen
import com.cashpilot.android.ui.theme.CashPilotTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings, Apps to watch: two taps on one spot switch the same app off and on again. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE)
class SettingsAppOrderTest {

    @get:Rule
    val rule = createComposeRule()

    private val slugs = listOf("bytelixir", "grass", "mysterium", "wipter")

    @Test
    fun aSwitchNeverMovesTheRows() {
        var off by mutableStateOf(setOf<String>())
        val tapped = mutableListOf<String>()
        rule.setContent {
            // One app stopped too: the home screen puts it first, this list must not.
            val statuses = slugs.associateWith { if (it == "wipter") Situations.stopped(it, 60_000) else Situations.running(it, 1, 1) }
            val b = Situations.board(Situations.apps(statuses, slugs.toSet(), disabled = off))
            CashPilotTheme(darkTheme = true) {
                SettingsScreen(
                    b, ServerForm("https://cashpilot.home.example", "", "", PairResult.NONE), "1.0.0", "Google Pixel 8", "",
                    BoardActions(toggleApp = { tapped += it; off = if (it in off) off - it else off + it }), SettingsActions(),
                ) {}
            }
        }
        val switches = rule.onAllNodes(isToggleable() and SemanticsMatcher("is a switch") { it.config.getOrNull(SemanticsProperties.Role) == Role.Switch })
        fun order() = switches.fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString("") }
        val before = order()
        assertEquals(before.sortedBy { it.lowercase() }, before)

        repeat(2) {
            switches[0].performScrollTo().performClick()
            rule.waitForIdle()
            assertEquals(before, order())
        }
        assertEquals("the second tap must hit the app the first one did", listOf("bytelixir", "bytelixir"), tapped)
        assertEquals(emptySet<String>(), off)
    }
}
