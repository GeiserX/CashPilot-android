package com.cashpilot.android.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.cashpilot.android.model.KnownApps
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Listens for status bar notifications from monitored passive income apps.
 *
 * Only counts ongoing (FLAG_ONGOING_EVENT) notifications, which correspond to
 * foreground service notifications. Transient notifications (promos, updates)
 * are ignored.
 *
 * On removal, re-scans remaining notifications for the package instead of
 * blindly clearing — so dismissing one notification doesn't create a false
 * "stopped" if the foreground service notification is still present.
 *
 * Requires the user to grant Notification Access in system settings.
 */
class AppNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg !in KnownApps.byPackage) return
        if (!isConnected()) {
            // Retry a failed initial scan on the next relevant callback.
            refreshNotifications()
        } else if (sbn.isOngoing) {
            recordOngoing(pkg)
        } else if (isAppNotificationActive(pkg)) {
            // An update may have removed the ongoing flag.
            refreshNotifications(pkg)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap?, reason: Int) {
        val pkg = sbn.packageName
        if (pkg !in KnownApps.byPackage) return
        refreshNotifications(pkg)
        if (sbn.isOngoing && reason in ENDED_BY_APP) recordEnded(pkg)
    }

    override fun onListenerConnected() = refreshNotifications()

    private fun refreshNotifications(changedPackage: String? = null) {
        resync(changedPackage) { activeNotifications?.filter { it.isOngoing }?.map { it.packageName } }
    }

    override fun onListenerDisconnected() = invalidate()

    companion object {
        /** Package name → timestamp when ongoing notification was last seen. */
        val activeNotifications_ = ConcurrentHashMap<String, Long>()

        /**
         * Package name → when the app's last ongoing notification ended. Kept
         * while the listener is disconnected; a notification that is back clears it.
         */
        private val endedAt = ConcurrentHashMap<String, Long>()

        /**
         * The app cancelled the notification, or its process or package went
         * away (Android cancels it in the app's name). Any other reason, such as
         * the user swiping it away, says nothing about the app.
         */
        private val ENDED_BY_APP = setOf(REASON_APP_CANCEL, REASON_APP_CANCEL_ALL, REASON_PACKAGE_CHANGED)

        private val connected = AtomicBoolean(false)

        @Synchronized
        internal fun invalidate() {
            connected.set(false)
            activeNotifications_.clear()
        }

        @Synchronized
        private fun recordOngoing(pkg: String) {
            activeNotifications_[pkg] = System.currentTimeMillis()
            endedAt.remove(pkg)
        }

        /** Only with a scan that shows no other ongoing notification of [pkg]. */
        @Synchronized
        internal fun recordEnded(pkg: String, at: Long = System.currentTimeMillis()) {
            if (connected.get() && !activeNotifications_.containsKey(pkg)) endedAt[pkg] = at
        }

        internal fun endedAt(packageName: String): Long? = endedAt[packageName]

        @Synchronized
        fun isAppNotificationActive(packageName: String): Boolean {
            if (!connected.get()) return false
            return activeNotifications_.containsKey(packageName)
        }

        fun isConnected(): Boolean = connected.get()

        /**
         * Rebuild the snapshot on connect or recovery. While connected, a
         * notification change only updates [changedPackage]. Android can
         * return an empty scan even when other apps are still running.
         *
         * The listener only claims to be connected once the scan has filled
         * the map. Before that an empty map means "not looked yet", and a
         * connected listener's silence is read as STOPPED (see [Detection]).
         * A scan that fails or gives no answer leaves it disconnected, so
         * detection reports what it cannot see as unknown.
         */
        internal fun resync(changedPackage: String? = null, scan: () -> Collection<String>?) {
            val target = changedPackage?.takeIf { isConnected() }
            if (target == null) invalidate()
            val ongoing = try {
                scan()
            } catch (_: RuntimeException) {
                // getActiveNotifications throws SecurityException when the
                // listener is not bound yet. Never crash the service over it.
                null
            } ?: return invalidate()
            // Listener callbacks are serialized on the main thread. Publish
            // the result atomically to detector threads, outside the system call.
            synchronized(this) {
                if (target != null) {
                    if (target in ongoing) recordOngoing(target) else activeNotifications_.remove(target)
                    return
                }
                ongoing.forEach { pkg ->
                    if (pkg in KnownApps.byPackage) recordOngoing(pkg)
                }
                connected.set(true)
            }
        }

        /** Null until the current connection has a complete notification scan. */
        @Synchronized
        internal fun snapshot(): Set<String>? =
            if (connected.get()) activeNotifications_.keys.toSet() else null
    }
}

private val StatusBarNotification.isOngoing: Boolean
    get() = notification.flags and Notification.FLAG_ONGOING_EVENT != 0
