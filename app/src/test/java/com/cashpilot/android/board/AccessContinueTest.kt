package com.cashpilot.android.board

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.cashpilot.android.service.AppNotificationListener
import com.cashpilot.android.ui.MainViewModel
import com.cashpilot.android.ui.board.BoardApp
import com.cashpilot.android.ui.theme.CashPilotTheme
import com.cashpilot.android.util.SettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.cashpilot.android.model.Settings as AppSettings

/**
 * Tapping Continue to Android settings on the onboarding access steps starts
 * this app's own switch page, and the list of every app only when Settings has
 * no such page. [AccessSettingsTest] holds the list of intents; this holds the
 * button to it, by the intent Android was really asked to start.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE)
class AccessContinueTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun freshOnboarding() {
        runBlocking { SettingsStore.update(app) { AppSettings() } }
        shadowOf(app).clearNextStartedActivities()
    }

    /** From the welcome step, tap the Allow button named [allow] on the access step, then Continue on its disclosure. */
    private fun continueFrom(allow: String): Intent? {
        val vm = MainViewModel(app)
        rule.setContent { CashPilotTheme(darkTheme = true) { BoardApp(vm) } }
        rule.onNodeWithText("Get started").performClick()
        rule.onNodeWithContentDescription(allow).performScrollTo().performClick()
        rule.onNodeWithText("Continue to Android settings").performClick()
        rule.waitForIdle()
        return shadowOf(app).nextStartedActivity
    }

    @Test
    fun notificationContinueStartsTheAppsOwnSwitch() {
        val started = continueFrom("Allow notification access")!!
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, started.action)
        assertEquals(
            ComponentName(app.packageName, AppNotificationListener::class.java.name).flattenToString(),
            started.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME),
        )
        assertNull("only one page opens", shadowOf(app).nextStartedActivity)
    }

    @Test
    fun notificationContinueOpensTheListWhenSettingsHasNoPageForTheApp() {
        // Settings here resolves only the list: starting the detail page fails.
        shadowOf(app).checkActivities(true)
        shadowOf(app.packageManager).addResolveInfoForIntent(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = "com.android.settings"; name = "NotificationAccessList" } },
        )
        val started = continueFrom("Allow notification access")!!
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, started.action)
        assertNull(started.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME))
        assertNull("only one page opens", shadowOf(app).nextStartedActivity)
    }

    @Test
    fun usageContinueStartsTheAppsOwnSwitch() {
        // The sandbox grants usage access by default, which hides its Allow button.
        shadowOf(app.getSystemService(AppOpsManager::class.java))
            .setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_IGNORED)
        val started = continueFrom("Allow usage access")!!
        assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS, started.action)
        assertEquals("package:${app.packageName}", started.dataString)
        assertNull("only one page opens", shadowOf(app).nextStartedActivity)
    }
}
