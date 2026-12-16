package com.cashpilot.android.board

import android.content.ComponentName
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.cashpilot.android.R
import com.cashpilot.android.service.AppNotificationListener
import com.cashpilot.android.ui.board.Access
import com.cashpilot.android.ui.board.accessIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Continue to Android settings opens this app's own switch where Android has
 * a page for it, so the user does not have to find the app in a list, and
 * the step's text says how to come back, because Android stays in Settings.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccessSettingsTest {
    private val pkg = "com.cashpilot.android"

    @Test
    fun notificationAccessOpensTheAppsOwnPageFromAndroid11ThenTheList() {
        val intents = accessIntents(Access.NOTIFICATIONS, pkg, sdk = 30)
        assertEquals(
            listOf(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            intents.map { it.action },
        )
        assertEquals(
            ComponentName(pkg, AppNotificationListener::class.java.name).flattenToString(),
            intents[0].getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME),
        )
    }

    @Test
    fun notificationAccessBeforeAndroid11OpensTheList() {
        assertEquals(
            listOf(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            accessIntents(Access.NOTIFICATIONS, pkg, sdk = 29).map { it.action },
        )
    }

    @Test
    fun usageAccessOpensTheAppsOwnPageFromAndroid10ThenTheList() {
        val intents = accessIntents(Access.USAGE, pkg, sdk = 29)
        assertEquals(listOf(Settings.ACTION_USAGE_ACCESS_SETTINGS, Settings.ACTION_USAGE_ACCESS_SETTINGS), intents.map { it.action })
        assertEquals("package:$pkg", intents[0].dataString)
        assertEquals(null, intents[1].data)
    }

    @Test
    fun usageAccessBeforeAndroid10OpensTheList() {
        val intents = accessIntents(Access.USAGE, pkg, sdk = 28)
        assertEquals(listOf(Settings.ACTION_USAGE_ACCESS_SETTINGS), intents.map { it.action })
        assertEquals(null, intents[0].data)
    }

    @Test
    fun theStepSaysToPressBackInsteadOfPromisingAnAutomaticReturn() {
        val lead = ApplicationProvider.getApplicationContext<android.content.Context>().getString(R.string.permissions_lead)
        assertFalse(lead, lead.contains("straight back"))
        assertTrue(lead, lead.contains("press Back"))
    }
}
