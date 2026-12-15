package com.cashpilot.android

import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.PhoneIdentity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

/**
 * After Connect the app tells the user the name to look for on the server's
 * fleet page. That must be the name the heartbeat sends, which the server
 * stores and shows as is: maker and model plus the start of the install id.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FleetNameTest {
    private val id = "a1b2c3d4e5f60718293a4b5c6d7e8f90"

    @Test
    fun thePairNoticeNamesThePhoneAsTheHeartbeatDoes() {
        ShadowBuild.setManufacturer("samsung")
        ShadowBuild.setModel("SM-A515F")
        val settings = Settings(serverUrl = "https://cashpilot.home.example", apiKey = "fleet", installId = id)
        assertEquals("samsung SM-A515F (a1b2c3d4)", PhoneIdentity.workerName(settings))
    }

    @Test
    fun aPhoneThatKeepsItsOldNameForItsServerIsNamedByIt() {
        ShadowBuild.setManufacturer("samsung")
        ShadowBuild.setModel("SM-A515F")
        val server = "https://cashpilot.home.example"
        val settings = Settings(serverUrl = server, apiKey = "fleet", installId = id, legacyName = "samsung SM-A515F (0f1e2d3c)", legacyServer = server)
        assertEquals("samsung SM-A515F (0f1e2d3c)", PhoneIdentity.workerName(settings))
    }
}
