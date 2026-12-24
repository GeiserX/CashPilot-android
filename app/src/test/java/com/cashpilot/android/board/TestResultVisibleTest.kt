package com.cashpilot.android.board

import android.content.Context
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.cashpilot.android.R
import com.cashpilot.android.ui.board.BoardActions
import com.cashpilot.android.ui.board.OnboardServer
import com.cashpilot.android.ui.board.PairResult
import com.cashpilot.android.ui.board.ServerForm
import com.cashpilot.android.ui.board.SettingsActions
import com.cashpilot.android.ui.board.SettingsScreen
import com.cashpilot.android.ui.board.Strings
import com.cashpilot.android.ui.board.pairMessage
import com.cashpilot.android.ui.board.strings
import com.cashpilot.android.ui.theme.CashPilotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The answer to Test connection must be on screen, whole, without scrolling:
 * on small phones, upright and on their side, at font scale 1.3 in French,
 * which has the longest texts. TalkBack must say it, and an edit, which
 * clears it, must not move the field being typed in.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h900dp-xhdpi")
class TestResultVisibleTest {

    @get:Rule
    val rule = createComposeRule()

    /** What the bars leave of a [w] x [h] screen, and the height Android reports for it. */
    private class Case(val settings: Boolean, w: Int, h: Int, barsReported: Boolean, val fontScale: Float) {
        val width = if (w > h) w - 48 else w
        val height = if (w > h) h - 24 else h - 72
        val reported = if (barsReported) h else height
        override fun toString() = "${if (settings) "settings" else "setup"} ${width}x$height (reported $reported) font $fontScale"
    }

    private val cases = listOf(false, true).flatMap { settings ->
        listOf(320 to 480, 480 to 320, 360 to 640, 640 to 360, 411 to 891, 891 to 411).flatMap { (w, h) ->
            // Android 15 counts the bars in the reported height; older versions do not.
            listOf(true, false).flatMap { bars -> listOf(1f, 1.3f).map { Case(settings, w, h, bars, it) } }
        }
    }

    private var case by mutableStateOf(cases[0])
    private var height by mutableStateOf(0.dp)
    private var form by mutableStateOf(EMPTY)
    private lateinit var words: Strings
    private val accessibility =
        ApplicationProvider.getApplicationContext<Context>().getSystemService(AccessibilityManager::class.java)

    @Before
    fun setUp() {
        shadowOf(accessibility).setEnabled(true)
    }

    @Composable
    private fun Screen() {
        val base = LocalConfiguration.current
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalConfiguration provides Configuration(base).apply { screenHeightDp = case.reported },
            LocalDensity provides Density(density.density, case.fontScale),
        ) {
            InLocale("fr") {
                CashPilotTheme(darkTheme = true) {
                    words = strings()
                    Box {
                        Box(Modifier.requiredSize(case.width.dp, height)) {
                            key(case) {
                                val test = { form = form.copy(result = next) }
                                val onUrl = { v: String -> form = form.copy(url = v, result = PairResult.NONE) }
                                val onKey = { v: String -> form = form.copy(key = v, result = PairResult.NONE) }
                                if (case.settings) {
                                    SettingsScreen(
                                        Situations.healthy, form, "1.0.0", PHONE_NAME, "", BoardActions(),
                                        SettingsActions(onUrl = onUrl, onKey = onKey, testConnection = test),
                                    ) {}
                                } else {
                                    OnboardServer(form.url, form.key, onUrl, onKey, form.result, PHONE_NAME, test, {}, {})
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private var next = PairResult.TESTING

    private fun open(c: Case) {
        case = c
        height = c.height.dp
        form = EMPTY
        next = PairResult.TESTING
        rule.waitForIdle()
    }

    private fun tapTest() {
        rule.onNode(hasText(words.get(R.string.action_test_connection)) and hasClickAction()).let {
            // In setup the button is outside the scrolling part unless the screen is small.
            runCatching { it.performScrollTo() }
            it.performClick()
        }
        rule.waitForIdle()
    }

    /** Null when the whole notice shows, else what is wrong. */
    private fun problem(result: PairResult): String? {
        val m = pairMessage(words, result, "a.example", PHONE_NAME)!!
        val nodes = rule.onAllNodes(hasText(m.title) and hasText(m.body)).fetchSemanticsNodes()
        val node = nodes.singleOrNull() ?: return "$case $result: ${nodes.size} notices"
        val shown = node.boundsInRoot.height
        return if (shown < node.size.height - 1) "$case $result: $shown of ${node.size.height} px show" else null
    }

    @Test
    fun everyResultShowsWhole() {
        rule.setContent { Screen() }
        val wrong = mutableListOf<String>()
        for (c in cases) {
            for (result in PairResult.entries - PairResult.NONE - PairResult.TESTING) {
                open(c)
                tapTest()
                problem(PairResult.TESTING)?.let(wrong::add)
                form = form.copy(result = result)
                rule.waitForIdle()
                problem(result)?.let(wrong::add)
            }
        }
        assertEquals("${wrong.size} results cut off:\n${wrong.joinToString("\n")}", 0, wrong.size)
    }

    @Test
    fun theSameResultTwiceShowsAgain() {
        rule.setContent { Screen() }
        for (c in cases) {
            open(c)
            next = PairResult.URL_REFUSED
            tapTest()
            field(R.string.server_address).performScrollTo()
            tapTest()
            assertEquals(null, problem(PairResult.URL_REFUSED))
        }
    }

    @Test
    fun aTestClosesTheKeyboard() {
        rule.setContent { Screen() }
        for (c in cases) {
            open(c)
            field(R.string.api_key).performScrollTo().performClick()
            tapTest()
            field(R.string.api_key).assertIsNotFocused()
        }
    }

    @Test
    fun typingAfterAResultDoesNotMoveTheField() {
        rule.setContent { Screen() }
        for (c in cases) for (label in listOf(R.string.server_address, R.string.api_key)) {
            open(c)
            tapTest()
            form = form.copy(result = PairResult.NOT_CASHPILOT)
            rule.waitForIdle()
            field(label).performScrollTo().performClick()
            // The keyboard.
            height = maxOf(150, c.height - 260).dp
            rule.waitForIdle()
            val before = top(label)
            field(label).performTextInput("x")
            rule.waitForIdle()
            assertEquals(PairResult.NONE, form.result)
            assertEquals("$c: the field moved", before.value, top(label).value, 1f)
        }
    }

    @Test
    fun talkBackSaysEveryResult() {
        rule.setContent { Screen() }
        for (settings in listOf(false, true)) {
            open(cases.first { it.settings == settings })
            tapTest()
            assertSaid(PairResult.TESTING)
            for (result in PairResult.entries - PairResult.NONE - PairResult.TESTING) {
                form = form.copy(result = result)
                rule.waitForIdle()
                assertSaid(result)
            }
        }
    }

    private fun assertSaid(result: PairResult) {
        val m = pairMessage(words, result, "a.example", PHONE_NAME)!!
        val said = shadowOf(accessibility).sentAccessibilityEvents
            .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }.map { it.text.joinToString() }
        assertTrue("$case $result, said: $said", said.lastOrNull().orEmpty().let { m.title in it && m.body in it })
    }

    private fun field(label: Int) = rule.onNode(hasSetTextAction() and hasText(words.get(label), substring = true))

    private fun top(label: Int): Dp = field(label).getUnclippedBoundsInRoot().top

    private companion object {
        const val PHONE_NAME = "Google Pixel 8 (a1b2c3d4)"
        val EMPTY = ServerForm(url = "https://a.example", key = "made-up", savedKey = "", result = PairResult.NONE)
    }
}
