package com.cashpilot.android

import com.cashpilot.android.service.AppNotificationListener
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * The listener's initial sync on connect. Until the first scan of the current
 * notifications has finished, an empty map means "not looked yet", so the
 * listener must not claim to be connected: [com.cashpilot.android.service.Detection]
 * reads a connected listener's silence as STOPPED.
 */
class AppNotificationListenerSyncTest {

    private val earnapp = "com.brd.earnapp.play"
    private val mysterium = "network.mysterium.provider"

    @BeforeEach
    fun setUp() = AppNotificationListener.invalidate()

    @AfterEach
    fun tearDown() = setUp()

    @Test
    fun `not connected while the initial scan runs`() {
        var seenDuringScan: Pair<Boolean, Set<String>?>? = null
        AppNotificationListener.resync {
            seenDuringScan = AppNotificationListener.isConnected() to AppNotificationListener.snapshot()
            listOf(earnapp)
        }
        assertEquals(false to null, seenDuringScan, "claimed a connection before the scan finished")
        assertTrue(AppNotificationListener.isConnected())
        assertEquals(setOf(earnapp), AppNotificationListener.snapshot())
    }

    @Test
    fun `a scan that throws leaves the listener disconnected`() {
        assertDoesNotThrow {
            AppNotificationListener.resync { throw SecurityException("listener not bound yet") }
        }
        assertFalse(AppNotificationListener.isConnected())
        assertNull(AppNotificationListener.snapshot())
    }

    @Test
    fun `a scan with no answer leaves the listener disconnected`() {
        AppNotificationListener.resync { null }
        assertFalse(AppNotificationListener.isConnected())
        assertNull(AppNotificationListener.snapshot())
    }

    @Test
    fun `a reconnect drops entries from before it and ignores unknown packages`() {
        AppNotificationListener.activeNotifications_[mysterium] = 1L
        AppNotificationListener.resync { listOf(earnapp, "com.example.notwatched") }
        assertEquals(setOf(earnapp), AppNotificationListener.snapshot())
    }

    @Test
    fun `disconnect invalidates the view without changing a previously returned snapshot`() {
        AppNotificationListener.resync { listOf(earnapp, mysterium) }
        val previous = AppNotificationListener.snapshot()
        AppNotificationListener.invalidate()
        assertNull(AppNotificationListener.snapshot())
        assertEquals(setOf(earnapp, mysterium), previous)
        assertFalse(AppNotificationListener.isAppNotificationActive(earnapp))
    }

    @Test
    fun `empty scan after removal leaves unrelated notifications active`() {
        AppNotificationListener.resync { listOf(earnapp, mysterium) }
        AppNotificationListener.resync(earnapp) { emptyList() }
        assertEquals(setOf(mysterium), AppNotificationListener.snapshot())
    }

    @Test
    fun `another ongoing notification keeps the changed package active`() {
        AppNotificationListener.resync { listOf(earnapp, mysterium) }
        AppNotificationListener.resync(earnapp) { listOf(earnapp) }
        assertEquals(setOf(earnapp, mysterium), AppNotificationListener.snapshot())
    }

    @Test
    fun `failed rescan after removal invalidates stale data until recovery`() {
        AppNotificationListener.resync { listOf(earnapp, mysterium) }
        AppNotificationListener.resync(earnapp) { throw SecurityException() }
        assertNull(AppNotificationListener.snapshot())
        assertTrue(AppNotificationListener.activeNotifications_.isEmpty())
        AppNotificationListener.resync(earnapp) { listOf(mysterium) }
        assertEquals(setOf(mysterium), AppNotificationListener.snapshot())
    }

    @Test
    fun `an empty scan is a real view of no notifications`() {
        AppNotificationListener.resync { emptyList() }
        assertTrue(AppNotificationListener.isConnected())
        assertEquals(emptySet<String>(), AppNotificationListener.snapshot())
    }
}
