package com.cashpilot.android

import android.app.Notification
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.cashpilot.android.service.AndroidDetectionSources
import com.cashpilot.android.service.AppNotificationListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The two signals that say an app was killed, read from Android itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KilledAppSignalsTest {

    private val app = "network.mysterium.provider"
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val listener = Robolectric.setupService(AppNotificationListener::class.java)

    @Before
    fun setUp() = AppNotificationListener.resync { listOf(app) }

    @After
    fun tearDown() {
        // A notification that is back is the only thing that clears an ending.
        AppNotificationListener.resync { listOf(app) }
        AppNotificationListener.invalidate()
    }

    private fun notification(ongoing: Boolean = true) = StatusBarNotification(
        app, app, 1, null, 10_001, 0, 0,
        Notification().apply { if (ongoing) flags = Notification.FLAG_ONGOING_EVENT },
        Process.myUserHandle(), 0L,
    )

    private fun removed(reason: Int, ongoing: Boolean = true) = listener.onNotificationRemoved(notification(ongoing), null, reason)

    @Test
    fun aNotificationTheAppLostIsRemembered() {
        for (reason in listOf(
            NotificationListenerService.REASON_APP_CANCEL,
            NotificationListenerService.REASON_APP_CANCEL_ALL,
            NotificationListenerService.REASON_PACKAGE_CHANGED,
        )) {
            AppNotificationListener.resync { listOf(app) }
            assertNull(AppNotificationListener.endedAt(app))
            removed(reason)
            assertNotNull("reason $reason", AppNotificationListener.endedAt(app))
            assertFalse(AppNotificationListener.isAppNotificationActive(app))
        }
    }

    @Test
    fun aNotificationTheUserSwipedAwaySaysNothingAboutTheApp() {
        for (reason in listOf(
            NotificationListenerService.REASON_CANCEL,
            NotificationListenerService.REASON_CANCEL_ALL,
            NotificationListenerService.REASON_SNOOZED,
            NotificationListenerService.REASON_CHANNEL_BANNED,
        )) {
            AppNotificationListener.resync { listOf(app) }
            removed(reason)
            assertNull("reason $reason", AppNotificationListener.endedAt(app))
        }
    }

    @Test
    fun aPassingMessageIsNotTheAppEnding() {
        removed(NotificationListenerService.REASON_APP_CANCEL, ongoing = false)
        assertNull(AppNotificationListener.endedAt(app))
    }

    @Test
    fun anotherOngoingNotificationMeansTheAppIsStillThere() {
        shadowOf(listener).addActiveNotification(notification())
        removed(NotificationListenerService.REASON_APP_CANCEL)
        assertTrue(AppNotificationListener.isAppNotificationActive(app))
        assertNull(AppNotificationListener.endedAt(app))
    }

    @Test
    fun theEndingIsForgottenWhenTheNotificationIsBackAndNotBefore() {
        removed(NotificationListenerService.REASON_APP_CANCEL)
        // The listener dropping out and coming back does not bring the app back.
        listener.onListenerDisconnected()
        AppNotificationListener.resync { emptyList() }
        assertNotNull(AppNotificationListener.endedAt(app))
        listener.onNotificationPosted(notification())
        assertNull(AppNotificationListener.endedAt(app))
    }

    @Test
    fun androidsForceStoppedMarkIsRead() {
        val sources = AndroidDetectionSources(context)
        fun install(stopped: Boolean) = shadowOf(context.packageManager).installPackage(
            PackageInfo().apply {
                packageName = app
                applicationInfo = ApplicationInfo().apply {
                    packageName = app
                    flags = ApplicationInfo.FLAG_INSTALLED or if (stopped) ApplicationInfo.FLAG_STOPPED else 0
                }
            },
        )
        assertFalse("not installed", sources.isForceStopped(app))
        install(stopped = false)
        assertFalse(sources.isForceStopped(app))
        install(stopped = true)
        assertTrue(sources.isForceStopped(app))
        assertEquals(sources.uidOf(app), context.packageManager.getApplicationInfo(app, 0).uid)
    }
}
