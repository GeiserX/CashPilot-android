package com.cashpilot.android.board

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.cashpilot.android.BuildConfig
import com.cashpilot.android.model.KnownApps
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Play's promotion size: 360 x 640 dp at xxhdpi is 1080 x 1920 px, 9:16. */
const val STORE_PHONE = "w360dp-h640dp-xxhdpi"

/**
 * Writes the five store screenshots in fastlane/metadata/android/en-US/images/phoneScreenshots:
 * the same fake-data screens as the goldens (server cashpilot.home.example, no real
 * figure), dark, at 1080 x 1920, as 8-bit RGB PNG with no alpha channel.
 * StoreScreenshotRulesTest checks that format, the count and the sizes.
 *
 * Both stores show the same five, so none may name an app that the Google Play
 * build does not watch, or say how many apps are supported: that number differs
 * between the builds. The second test checks this in every test run.
 *
 * Writing needs STORE_SCREENSHOTS=1, so CI never compares these pixels:
 *
 *   STORE_SCREENSHOTS=1 ./scripts/remote-gradle.sh testSideloadDebugUnitTest --tests com.cashpilot.android.board.StoreScreenshots
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = STORE_PHONE)
class StoreScreenshots {

    @get:Rule
    val rule = createComposeRule()

    /** File number to screen, in the order the listing shows them. */
    private val scenes = listOf(
        1 to "home_healthy_dark", // every app running
        2 to "home_problems_dark", // problems to fix
        3 to "detail_healthy_dark", // one app's detail
        4 to "language_picked_dark", // the languages
        5 to "settings_healthy_dark", // settings
    )

    @Test
    fun writeStoreScreenshots() {
        assumeTrue("set STORE_SCREENSHOTS=1 to write the store screenshots", System.getenv("STORE_SCREENSHOTS") == "1")
        val out = File("../fastlane/metadata/android/en-US/images/phoneScreenshots")
        check(out.isDirectory) { "no folder $out" }
        var shot by mutableStateOf(Screens.all.first { it.name == scenes.first().second })
        rule.setContent { key(shot.name) { Themed(shot) } }
        for ((n, name) in scenes) {
            shot = Screens.all.first { it.name == name }
            rule.waitForIdle()
            val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
            val (w, h) = bitmap.width to bitmap.height
            check(w == 1080 && h == 1920) { "$name rendered at ${w}x$h, not 1080x1920" }
            val argb = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
            // Opaque RGB: anything not fully opaque is laid over black, as a phone shows it.
            val rgb = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            rgb.setRGB(0, 0, w, h, IntArray(argb.size) { overBlack(argb[it]) }, 0, w)
            check(ImageIO.write(rgb, "png", File(out, "$n.png"))) { "no PNG writer" }
        }
    }

    /** The text a scene shows inside the picture. What is scrolled out of it has no height left. */
    private fun visibleText(): List<String> =
        rule.onAllNodes(!isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.boundsInRoot.height > 0 && it.boundsInRoot.width > 0 }
            .flatMap { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                    listOfNotNull(node.config.getOrNull(SemanticsProperties.EditableText)?.text)
            }

    @Test
    fun noSceneNamesAnAppGooglePlayLeavesOutOrCountsTheApps() {
        if (BuildConfig.FLAVOR == "sideload") {
            // A new sideload-only app must join the list, or this test would not look for it.
            assertEquals((KnownApps.all - KnownApps.everywhere.toSet()).map { it.displayName }.toSet(), NOT_ON_PLAY)
        }
        var shot by mutableStateOf(Screens.all.first { it.name == scenes.first().second })
        rule.setContent { key(shot.name) { Themed(shot) } }
        val bad = scenes.flatMap { (n, name) ->
            shot = Screens.all.first { it.name == name }
            rule.waitForIdle()
            val texts = visibleText()
            assertTrue("no text found in $name, so nothing was checked", texts.isNotEmpty())
            texts.filter { t -> (NOT_ON_PLAY + DROPPED).any { t.contains(it, ignoreCase = true) } || COUNT.containsMatchIn(t) }
                .map { "$n.png ($name): $it" }
        }
        assertTrue("The store screenshots also go on Google Play:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    private fun overBlack(c: Int): Int {
        val a = c ushr 24
        if (a == 255) return c and 0xFFFFFF
        fun ch(shift: Int) = ((c shr shift and 0xFF) * a / 255) shl shift
        return ch(16) or ch(8) or ch(0)
    }

    private companion object {
        /** The apps only the sideload build watches. */
        val NOT_ON_PLAY = setOf(
            "Honeygain", "EarnApp", "Earn.fm", "PacketStream", "ByteBenefit",
            "Traffmonetizer", "AntGain", "ProxyBase Markets", "Uprock",
        )

        /** Apps no build watches any more. */
        val DROPPED = setOf("Repocket", "Noderr")

        val COUNT = Regex("""\d+ (other )?supported apps""")
    }
}
