package com.cashpilot.android

import java.io.File
import javax.imageio.ImageIO
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Google Play's rules for phone screenshots, checked on every committed one
 * (fastlane/metadata/android/<locale>/images/phoneScreenshots, any locale):
 * JPEG or 24-bit PNG with no alpha channel, each side 320 to 3840 px, and the
 * long side at most twice the short side. Play rejects a file that breaks
 * one, and the first set did: 822 x 1782 RGBA, so alpha and a 2.17 ratio.
 *
 * The images come from StoreScreenshots (see PUBLISHING.md).
 */
class StoreScreenshotRulesTest {

    private val metadata: File =
        File(generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "fastlane").isDirectory }, "fastlane/metadata/android")

    private val screenshots: List<File> =
        metadata.listFiles().orEmpty()
            .map { File(it, "images/phoneScreenshots") }
            .filter { it.isDirectory }
            .flatMap { dir -> dir.listFiles { f -> f.isFile && !f.name.startsWith(".") }.orEmpty().toList() }
            .sortedBy { it.path }

    private fun formatOf(f: File): String? {
        val head = f.inputStream().use { it.readNBytes(8) }
        return when {
            head.size == 8 && head.contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) -> "png"
            head.size >= 3 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte() -> "jpeg"
            else -> null
        }
    }

    private fun problems(f: File): List<String> {
        val format = formatOf(f) ?: return listOf("not a PNG or JPEG file")
        val out = mutableListOf<String>()
        val ext = f.extension.lowercase()
        if ((format == "png" && ext != "png") || (format == "jpeg" && ext !in setOf("jpg", "jpeg"))) {
            out += "a $format file named .$ext"
        }
        val image = ImageIO.read(f) ?: return out + "unreadable $format"
        val (w, h) = image.width to image.height
        if (image.colorModel.hasAlpha()) out += "has an alpha channel"
        if (format == "png" && image.colorModel.componentSize.any { it != 8 }) out += "not 8 bits per channel (Play wants 24-bit PNG)"
        if (w !in 320..3840 || h !in 320..3840) out += "${w}x$h: each side must be 320 to 3840 px"
        if (maxOf(w, h) > 2 * minOf(w, h)) out += "${w}x$h: the long side is more than twice the short side"
        return out
    }

    @Test
    fun `there are screenshots to check`() {
        // An empty list would let every rule below pass without looking at anything.
        assertTrue(screenshots.isNotEmpty(), "no phone screenshots found under $metadata")
    }

    @Test
    fun `every phone screenshot meets Google Play's rules`() {
        val bad = screenshots.associateWith { problems(it) }.filterValues { it.isNotEmpty() }
        assertTrue(
            bad.isEmpty(),
            "screenshots Google Play would reject:\n" +
                bad.entries.joinToString("\n") { (f, p) -> "  ${f.relativeTo(metadata)}: ${p.joinToString("; ")}" },
        )
    }
}
