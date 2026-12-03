package com.cashpilot.android.board

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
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
 * figure), dark, at 1080 x 1920, as RGB PNG with no alpha channel, which is what
 * Google Play accepts. StoreScreenshotRulesTest checks the files Play would refuse.
 *
 * It runs only with STORE_SCREENSHOTS=1, so CI never compares these pixels:
 *
 *   STORE_SCREENSHOTS=1 ./scripts/remote-gradle.sh testDebugUnitTest --tests com.cashpilot.android.board.StoreScreenshots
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
        4 to "onboard_2_permissions_healthy_dark", // the permissions step of setup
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

    private fun overBlack(c: Int): Int {
        val a = c ushr 24
        if (a == 255) return c and 0xFFFFFF
        fun ch(shift: Int) = ((c shr shift and 0xFF) * a / 255) shl shift
        return ch(16) or ch(8) or ch(0)
    }
}
