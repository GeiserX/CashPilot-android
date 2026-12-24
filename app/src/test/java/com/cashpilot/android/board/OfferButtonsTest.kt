package com.cashpilot.android.board

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.cashpilot.android.model.InstallSource
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.Settings
import com.cashpilot.android.ui.AppState
import com.cashpilot.android.ui.MainViewModel
import com.cashpilot.android.ui.board.AppRow
import com.cashpilot.android.ui.board.BoardActions
import com.cashpilot.android.ui.board.BoardApp
import com.cashpilot.android.ui.board.Languages
import com.cashpilot.android.ui.board.SmallAction
import com.cashpilot.android.ui.board.SupportedAppsScreen
import com.cashpilot.android.ui.theme.CashPilotTheme
import com.cashpilot.android.util.SettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The two buttons of an app that is not installed: Sign up opens the referral
 * link, the other one opens the app's Google Play listing or the provider's
 * own download, and its label says which. An app nobody can get without signing
 * up has only Sign up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE)
class OfferButtonsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = RuntimeEnvironment.getApplication()

    private fun row(slug: String, referral: String?, download: String?, source: InstallSource = if (download == null) InstallSource.GOOGLE_PLAY else InstallSource.DIRECT_APK) =
        AppRow(slug, slug, "com.example.$slug", AppState.NOT_INSTALLED, null, 0, null, false, referral, download, installSource = source)

    /** The address Android is asked to open when the button described as [description] is tapped. */
    private fun opened(description: String, label: String): String? {
        rule.onNode(hasContentDescription(description) and hasText(label) and hasClickAction()).performScrollTo().performClick()
        rule.waitForIdle()
        val address = shadowOf(app).nextStartedActivity?.dataString
        assertNull("$description opens one thing only", shadowOf(app).nextStartedActivity)
        return address
    }

    @Test
    fun everyButtonOpensItsOwnAddress() {
        // The whole app with nothing installed, so what is read is the intent Android gets.
        runBlocking { SettingsStore.update(app) { Settings(setupCompleted = true) } }
        shadowOf(app).clearNextStartedActivities()
        val vm = MainViewModel(app)
        vm.refreshStatuses()
        rule.setContent { CashPilotTheme(darkTheme = true) { BoardApp(vm) } }
        val list = hasText("See the ${KnownApps.all.size} supported apps")
        rule.waitUntil(10_000) { ShadowLooper.idleMainLooper(); rule.onAllNodes(list).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(list).performScrollTo().performClick()

        for (a in KnownApps.all) {
            val signUp = "Sign up for ${a.displayName} on the provider's website"
            if (a.referralUrl != null) {
                assertEquals(a.slug, a.referralUrl, opened(signUp, "Sign up"))
            } else {
                rule.onAllNodes(hasContentDescription(signUp)).assertCountEquals(0)
            }
            val download = "Download ${a.displayName} from the provider"
            val play = "See ${a.displayName} in the Play Store"
            when (a.installSource) {
                InstallSource.DIRECT_APK -> assertEquals(a.slug, a.downloadUrl, opened(download, "Download"))
                InstallSource.GOOGLE_PLAY -> assertEquals(a.slug, "market://details?id=${a.packageName}", opened(play, "Play Store"))
                InstallSource.PROVIDER_SITE ->
                    rule.onAllNodes(hasContentDescription(download) or hasContentDescription(play)).assertCountEquals(0)
            }
        }
    }

    @Test
    fun theButtonsFollowTheDataOfTheApp() {
        val calls = mutableListOf<String>()
        val board = Situations.empty.copy(
            apps = listOf(
                row("both", "https://ref.example/1", null),
                row("play", null, null),
                row("apk", "https://ref.example/2", "https://apk.example/2"),
                row("apkonly", null, "https://apk.example/3"),
                row("signuponly", "https://ref.example/4", null, InstallSource.PROVIDER_SITE),
            ),
        )
        val actions = BoardActions(signUp = { calls += "signUp ${it.slug}" }, downloadApp = { calls += "store ${it.slug}" })
        rule.setContent { CashPilotTheme(darkTheme = true) { SupportedAppsScreen(board, actions) {} } }

        rule.onAllNodes(hasText("Sign up") and hasClickAction()).assertCountEquals(3)
        rule.onAllNodes(hasText("Play Store") and hasClickAction()).assertCountEquals(2)
        rule.onAllNodes(hasText("Download") and hasClickAction()).assertCountEquals(2)
        for (d in listOf(
            "Sign up for both on the provider's website", "See both in the Play Store", "See play in the Play Store",
            "Sign up for apk on the provider's website", "Download apk from the provider", "Download apkonly from the provider",
            "Sign up for signuponly on the provider's website",
        )) {
            rule.onNodeWithContentDescription(d).performScrollTo().performClick()
        }
        assertEquals(listOf("signUp both", "store both", "store play", "signUp apk", "store apk", "store apkonly", "signUp signuponly"), calls)
    }

    // ---- The labels fit ---------------------------------------------------------

    private fun SemanticsNode.walk(): List<SemanticsNode> = listOf(this) + children.flatMap { it.walk() }

    /** The buttons on screen, without Back, which has no text. */
    private fun buttons(): List<SemanticsNode> =
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.config.contains(SemanticsProperties.Text) }

    /** Labels that are cut or wrapped, and targets under 48 dp. */
    private fun misfits(): List<String> {
        val nodes = rule.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { it.walk() }
        val labels = nodes.mapNotNull { n ->
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: return@mapNotNull null
            val laidOut = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action!!(laidOut)
val r = laidOut.single()
            // Not hasVisualOverflow: the text is laid out as wide as the button allows
            // and then takes only its own width, which that flag counts as overflow.
            val cut = r.lineCount > 1 || r.didOverflowHeight || r.isLineEllipsized(0) || r.getLineRight(0) - r.getLineLeft(0) > n.size.width + 1
            text.takeIf { cut }
        }
        val small = buttons().filter { val min = 48 * it.layoutInfo.density.density - 1; it.size.width < min || it.size.height < min }
        return labels.map { "does not fit: $it" } + small.map { "under 48 dp: ${it.config[SemanticsProperties.Text]}" }
    }

    private val offers = Situations.empty.copy(apps = listOf(row("a", "https://ref.example", null), row("b", "https://ref.example", "https://apk.example")))

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun noLabelIsCutOnASmallPhoneWithLargeTextInAnyLanguage() {
        var tag by mutableStateOf(Languages.all.first().tag)
        rule.setContent {
            key(tag) { Themed(Shot("offers", dark = true, fontScale = 1.3f, locale = tag) { SupportedAppsScreen(offers, BoardActions()) {} }) }
        }
        val problems = mutableListOf<String>()
        val stacked = mutableSetOf<String>()
        for (l in Languages.all) {
            tag = l.tag
            rule.waitForIdle()
            val b = buttons()
            assertEquals(l.tag, 4, b.size)
            misfits().forEach { problems += "${l.tag}: $it" }
            for ((signUp, store) in b.chunked(2)) if (signUp.positionInRoot.y != store.positionInRoot.y) stacked += l.tag
        }
        println("stacked at 320 dp, font scale 1.3: $stacked")
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
        // Both layouts are in use, so neither half of the rule is untested.
        assertTrue("English should fit side by side", "en" !in stacked)
        assertTrue("Polish is too long for one row", "pl" in stacked)
    }

    @Composable
    private fun FixedRow() {
        Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp)) {
            SmallAction("Zarejestruj się", {}, modifier = Modifier.weight(1f))
            SmallAction("Pobierz", {}, modifier = Modifier.weight(1f))
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun aLabelThatDoesNotFitIsCaught() {
        rule.setContent { Themed(Shot("fixed", dark = true, fontScale = 1.3f) { FixedRow() }) }
        assertEquals(listOf("does not fit: Zarejestruj się"), misfits())
    }
}
