package com.cashpilot.android

import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import javax.imageio.ImageIO
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The format rules for the store's phone screenshots, checked on every committed
 * one (fastlane/metadata/android/<locale>/images/phoneScreenshots, any locale):
 *
 * - 2 to 8 images in en-US, and in any other locale that has the folder;
 * - each file at most 8 MB;
 * - PNG as 8-bit truecolour RGB (IHDR colour type 2, bit depth 8) with no tRNS
 *   chunk, or JPEG as baseline with 3 components;
 * - each side 320 to 3840 px, and the long side at most twice the short side.
 *   Google's help pages give 2:1 in one place and 2.3:1 in another; 2:1 is our
 *   conservative limit.
 *
 * The first set broke these: 822 x 1782 RGBA, so alpha and a 2.17 ratio.
 * Passing here does not prove Play takes a file; it rules out the failures we know.
 *
 * The images come from StoreScreenshots (see PUBLISHING.md), which also checks
 * that no scene names an app the Google Play build does not watch.
 */
class StoreScreenshotRulesTest {

    private val metadata: File =
        File(generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "fastlane").isDirectory }, "fastlane/metadata/android")

    /** Locale folder name to its screenshots, for every locale with a phoneScreenshots folder. */
    private val sets: Map<String, List<File>> =
        metadata.listFiles().orEmpty()
            .filter { File(it, "images/phoneScreenshots").isDirectory }
            .sortedBy { it.name }
            .associate { locale ->
                locale.name to File(locale, "images/phoneScreenshots")
                    .listFiles { f -> f.isFile && !f.name.startsWith(".") }.orEmpty()
                    .sortedBy { it.name }
            }

    private val screenshots: List<File> = sets.values.flatten()

    private fun formatOf(f: File): String? {
        val head = f.inputStream().use { it.readNBytes(8) }
        return when {
            head.size == 8 && head.contentEquals(PNG_SIGNATURE) -> "png"
            head.size >= 3 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte() -> "jpeg"
            else -> null
        }
    }

    /** Reads the PNG chunks: IHDR must say 8-bit RGB, and no tRNS may follow. */
    private fun pngProblems(f: File): List<String> {
        val out = mutableListOf<String>()
        try {
            DataInputStream(f.inputStream().buffered()).use { s ->
                s.skipNBytes(8)
                var first = true
                while (true) {
                    val length = s.readInt().toLong() and 0xFFFFFFFFL
                    val type = String(s.readNBytes(4), Charsets.ISO_8859_1)
                    if (first) {
                        if (type != "IHDR" || length != 13L) return listOf("the first PNG chunk is not a 13-byte IHDR")
                        s.skipNBytes(8) // width, height
                        val depth = s.readUnsignedByte()
                        val colour = s.readUnsignedByte()
                        if (colour != 2) out += "PNG colour type $colour (${COLOUR_TYPES[colour] ?: "unknown"}), not 2 (RGB)"
                        if (depth != 8) out += "PNG bit depth $depth, not 8"
                        s.skipNBytes(3 + 4) // compression, filter, interlace; CRC
                        first = false
                        continue
                    }
                    if (type == "tRNS") out += "has a tRNS chunk (transparency)"
                    if (type == "IEND") break
                    s.skipNBytes(length + 4) // data; CRC
                }
            }
        } catch (e: EOFException) {
            out += "truncated PNG"
        }
        return out
    }

    /** Walks the JPEG markers to the frame header: it must be baseline (SOF0) with 3 components. */
    private fun jpegProblems(f: File): List<String> {
        try {
            DataInputStream(f.inputStream().buffered()).use { s ->
                s.skipNBytes(2) // SOI
                while (true) {
                    if (s.readUnsignedByte() != 0xFF) return listOf("malformed JPEG marker")
                    var marker = s.readUnsignedByte()
                    while (marker == 0xFF) marker = s.readUnsignedByte()
                    if (marker == 0x01 || marker in 0xD0..0xD7) continue
                    if (marker == 0xDA || marker == 0xD9) return listOf("JPEG has no frame header before its data")
                    val length = s.readUnsignedShort()
                    if (marker in 0xC0..0xCF && marker !in setOf(0xC4, 0xC8, 0xCC)) {
                        s.skipNBytes(5) // precision, height, width
                        val components = s.readUnsignedByte()
                        val out = mutableListOf<String>()
                        if (marker != 0xC0) out += "JPEG frame SOF${marker - 0xC0}, not baseline (SOF0)"
                        if (components != 3) out += "JPEG with $components components, not 3"
                        return out
                    }
                    s.skipNBytes(length - 2L)
                }
            }
        } catch (e: EOFException) {
            return listOf("truncated JPEG")
        }
    }

    private fun problems(f: File): List<String> {
        // The size first, so an oversized file is never decoded.
        if (f.length() > MAX_BYTES) return listOf("${f.length()} bytes, over the 8 MB limit")
        val format = formatOf(f) ?: return listOf("not a PNG or JPEG file")
        val out = mutableListOf<String>()
        val ext = f.extension.lowercase()
        if ((format == "png" && ext != "png") || (format == "jpeg" && ext !in setOf("jpg", "jpeg"))) {
            out += "a $format file named .$ext"
        }
        out += if (format == "png") pngProblems(f) else jpegProblems(f)
        // Width and height come from the header; the pixels are never decoded,
        // so a small file that would expand to a huge image cannot exhaust memory.
        val (w, h) = ImageIO.createImageInputStream(f).use { input ->
            val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull()
                ?: return out + "unreadable $format"
            try {
                reader.input = input
                reader.getWidth(0) to reader.getHeight(0)
            } catch (e: java.io.IOException) {
                return out + "unreadable $format"
            } finally {
                reader.dispose()
            }
        }
        if (w !in 320..3840 || h !in 320..3840) out += "${w}x$h: each side must be 320 to 3840 px"
        if (maxOf(w, h) > 2 * minOf(w, h)) out += "${w}x$h: the long side is more than twice the short side"
        return out
    }

    @Test
    fun `there are screenshots to check`() {
        // An empty list would let every rule below pass without looking at anything.
        assertTrue("en-US" in sets, "no en-US phoneScreenshots folder under $metadata")
        assertTrue(screenshots.isNotEmpty(), "no phone screenshots found under $metadata")
    }

    @Test
    fun `every set has 2 to 8 screenshots`() {
        val bad = sets.filterValues { it.size !in 2..8 }
        assertTrue(
            bad.isEmpty(),
            "a phoneScreenshots folder needs 2 to 8 images:\n" +
                bad.entries.joinToString("\n") { (locale, files) -> "  $locale: ${files.size}" },
        )
    }

    @Test
    fun `every phone screenshot meets the format rules`() {
        val bad = screenshots.associateWith { problems(it) }.filterValues { it.isNotEmpty() }
        assertTrue(
            bad.isEmpty(),
            "screenshots that break the store format rules:\n" +
                bad.entries.joinToString("\n") { (f, p) -> "  ${f.relativeTo(metadata)}: ${p.joinToString("; ")}" },
        )
    }

    private companion object {
        val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val COLOUR_TYPES = mapOf(0 to "greyscale", 2 to "RGB", 3 to "indexed", 4 to "greyscale with alpha", 6 to "RGBA")
        const val MAX_BYTES = 8_000_000L // 8 MB, read as decimal to stay on the safe side
    }
}
