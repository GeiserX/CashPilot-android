package com.cashpilot.android.board

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import com.cashpilot.android.ui.board.ReportDisclosureScreen
import com.cashpilot.android.ui.theme.CashPilotTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A short screen and a long address leave room for both disclosure choices. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h480dp-xhdpi")
class ReportDisclosureLayoutTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun bothChoicesAreOnScreenWithALongAddress() {
        val address = "https://cashpilot-fleet-server.living-room.home.example.lan:8080/some/long/fleet/path"
        rule.setContent {
            CashPilotTheme(darkTheme = true) {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, 1.5f)) {
                    ReportDisclosureScreen(address, {}, {})
                }
            }
        }
        rule.onNodeWithText("Connect and send").assertIsDisplayed()
        rule.onNodeWithText("Not now").assertIsDisplayed()
    }

    @Test
    fun theNeverListExcludesOnlyTheAppsThatAreNotWatched() {
        // The sends list covers each watched app, and the report carries only
        // those (AppDetector.detectAll filters by enabledSlugs). "Other apps"
        // left the reader to guess which apps the never list meant.
        rule.setContent {
            CashPilotTheme(darkTheme = true) { ReportDisclosureScreen("https://cashpilot.home.example", {}, {}) }
        }
        rule.onNodeWithText(
            "Notification text, your contacts, your location, or anything about apps that are not watched. " +
                "Nothing goes to the developer.",
        ).assertExists()
    }
}
