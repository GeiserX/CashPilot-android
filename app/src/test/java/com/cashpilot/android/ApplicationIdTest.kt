package com.cashpilot.android

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test

/**
 * Each channel ships under its own app ID.
 *
 * - sideload keeps com.cashpilot.android, or the people who installed an
 *   earlier APK from GitHub, F-Droid or IzzyOnDroid could not update.
 * - play uses club.cashpilot.android, because Google Play reports
 *   com.cashpilot.android as already in use and never frees a package name.
 */
class ApplicationIdTest {
    @Test
    fun `each channel ships under its own app id`() {
        val expected = when (BuildConfig.FLAVOR) {
            "sideload" -> "com.cashpilot.android"
            "play" -> "club.cashpilot.android"
            else -> fail("unknown flavour ${BuildConfig.FLAVOR}")
        }
        assertEquals(expected, BuildConfig.APPLICATION_ID)
    }
}
