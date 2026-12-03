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

/**
 * The plain-http warning must be on screen whenever Connect and send is, so
 * nobody sends the key over plain http without having seen it. A short phone,
 * a large font and a long address push the scrolling body past the fold; the
 * warning must not go with it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h480dp-xhdpi")
class ReportDisclosureLayoutTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theHttpWarningIsOnScreenWheneverConnectIs() {
        val address = "http://cashpilot-fleet-server.living-room.home.example.lan:8080/some/long/fleet/path"
        rule.setContent {
            CashPilotTheme(darkTheme = true) {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, 1.5f)) {
                    ReportDisclosureScreen(address, cleartext = true, {}, {})
                }
            }
        }
        rule.onNodeWithText("Connect and send").assertIsDisplayed()
        rule.onNodeWithText("Plain http:// on your own network", substring = true).assertIsDisplayed()
    }
}
