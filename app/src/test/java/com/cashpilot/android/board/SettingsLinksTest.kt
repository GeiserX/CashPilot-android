package com.cashpilot.android.board

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.cashpilot.android.ui.board.BoardActions
import com.cashpilot.android.ui.board.PRIVACY_URL
import com.cashpilot.android.ui.board.PairResult
import com.cashpilot.android.ui.board.ServerForm
import com.cashpilot.android.ui.board.SettingsActions
import com.cashpilot.android.ui.board.SettingsScreen
import com.cashpilot.android.ui.theme.CashPilotTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The privacy policy is one tap away in the app, and the link points at a page that exists. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE)
class SettingsLinksTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun settingsOpensThePrivacyPolicy() {
        val opened = mutableListOf<String>()
        val b = Situations.healthy
        rule.setContent {
            CashPilotTheme(darkTheme = true) {
                SettingsScreen(
                    b, ServerForm("https://cashpilot.home.example", "", "", PairResult.NONE), "1.0.0", "Google Pixel 8", "",
                    BoardActions(), SettingsActions(openUrl = { opened += it }),
                ) {}
            }
        }
        rule.onNodeWithText("Privacy policy").performScrollTo().performClick()
        assertEquals(listOf(PRIVACY_URL), opened)
    }

    @Test
    fun thePrivacyLinkIsTheSitePageOfDocsPrivacyMd() {
        // zensical publishes docs/<name>.md at <site_url><name>/.
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "zensical.toml").isFile }
        val site = Regex("""(?m)^site_url\s*=\s*"([^"]+)"""").find(File(root, "zensical.toml").readText())!!.groupValues[1]
        assertEquals(site + "privacy/", PRIVACY_URL)
        assertTrue("docs/privacy.md is missing", File(root, "docs/privacy.md").isFile)
    }
}
