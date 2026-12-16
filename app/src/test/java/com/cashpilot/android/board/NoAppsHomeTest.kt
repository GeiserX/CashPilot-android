package com.cashpilot.android.board

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.cashpilot.android.ui.board.Board
import com.cashpilot.android.ui.board.BoardActions
import com.cashpilot.android.ui.board.HomeScreen
import com.cashpilot.android.ui.theme.CashPilotTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The home screen with no supported app installed explains that the app works
 * without a server. Once a server is set, that card contradicts the report
 * line under it, so it is shown only while there is no server.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE)
class NoAppsHomeTest {

    @get:Rule
    val rule = createComposeRule()

    private fun draw(b: Board) = rule.setContent {
        CashPilotTheme(darkTheme = true) { HomeScreen(b, BoardActions()) }
    }

    @Test
    fun withoutAServerTheCardSaysTheAppWorksAlone() {
        draw(Situations.empty)
        rule.onAllNodesWithText("Works without a server", substring = true).assertCountEquals(1)
    }

    @Test
    fun withAServerTheWorksWithoutAServerCardIsGone() {
        draw(Situations.emptyPaired)
        rule.onAllNodesWithText("Works without a server", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("Last report", substring = true).assertCountEquals(1)
    }
}
