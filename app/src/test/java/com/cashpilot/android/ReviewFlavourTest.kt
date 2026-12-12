package com.cashpilot.android

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReviewFlavourTest {
    @Test
    fun `only Play ships review and its Play Services tasks dependency`() {
        for (type in listOf(
            "com.google.android.play.core.review.ReviewManagerFactory",
            "com.google.android.gms.tasks.Task",
        )) {
            val present = checkNotNull(javaClass.classLoader).getResource(type.replace('.', '/') + ".class") != null
            assertEquals(BuildConfig.FLAVOR == "play", present, "${BuildConfig.FLAVOR}: $type")
        }
    }
}
