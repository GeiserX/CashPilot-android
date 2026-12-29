package com.cashpilot.android.board

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.cashpilot.android.model.Settings
import com.cashpilot.android.ui.board.BoardActions
import com.cashpilot.android.ui.board.PairResult
import com.cashpilot.android.ui.board.ServerForm
import com.cashpilot.android.ui.board.SettingsActions
import com.cashpilot.android.ui.board.SettingsScreen
import com.cashpilot.android.ui.theme.CashPilotTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings, Battery optimisation: only a server gets reports, so only with one can they arrive late. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE)
class SettingsBatteryRowTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun lateReportsAreMentionedOnlyWithAServer() {
        val apps = Situations.apps(mapOf("grass" to Situations.running("grass", 1, 1)), setOf("grass"))
        val alone = Situations.board(apps, settings = Settings(setupCompleted = true), lastHeartbeat = 0, battery = false)
        var board by mutableStateOf(alone)
        rule.setContent {
            CashPilotTheme(darkTheme = true) {
                SettingsScreen(board, ServerForm("", "", "", PairResult.NONE), "1.0.0", "Google Pixel 8", "", BoardActions(), SettingsActions()) {}
            }
        }
        fun late() = rule.onNodeWithText("reports may arrive late", substring = true)

        late().assertDoesNotExist()
        rule.onNodeWithText("On for CashPilot Club").performScrollTo().assertIsDisplayed()

        board = Situations.board(apps, battery = false)
        rule.waitForIdle()
        late().performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("On for CashPilot Club").assertDoesNotExist()

        board = alone
        rule.waitForIdle()
        late().assertDoesNotExist()
    }
}
