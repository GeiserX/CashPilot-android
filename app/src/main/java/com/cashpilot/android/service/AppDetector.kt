package com.cashpilot.android.service

import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.ConnectivityManager
import com.cashpilot.android.model.AppStatus
import com.cashpilot.android.model.KnownApps
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Detects the state of monitored apps using three complementary Android APIs:
 *
 * 1. NotificationListenerService — instant callback, proves foreground service is alive
 * 2. UsageStatsManager — last foreground time (~2h buckets)
 * 3. NetworkStatsManager — per-app bytes tx/rx (~2h buckets)
 *
 * Usage stats and network summaries are device-wide: one query returns every
 * app on the phone. [detectAll] therefore runs each query once per refresh and
 * keeps only the rows of the enabled, installed apps, instead of re-reading the
 * whole device for every app.
 */
class AppDetector internal constructor(
    private val sources: DetectionSources,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    constructor(context: Context) : this(AndroidDetectionSources(context))

    /** Check all enabled apps and return their current status. */
    fun detectAll(enabledSlugs: Set<String>): List<AppStatus> {
        val watched = KnownApps.all
            .filter { it.slug in enabledSlugs }
            .mapNotNull { app -> sources.uidOf(app.packageName)?.let { uid -> app to uid } }
        if (watched.isEmpty()) return emptyList()

        val now = clock()
        val packages = watched.mapTo(HashSet()) { it.first.packageName }
        val uids = watched.mapTo(HashSet()) { it.second }

        // Ask what we can actually SEE before reading absence as absence. The
        // system services are handed out even when the permission is denied --
        // enforcement happens at query time -- so a non-null manager proves
        // nothing and the empty results it returns look exactly like "stopped".
        // The same holds for notification access: granted in settings does not
        // mean the listener is bound and synced. A null snapshot is "cannot see".
        val ongoing = sources.ongoingNotifications()
        val canSeeNotifications = sources.notificationAccess() && ongoing != null
        val usageGranted = sources.usageAccess()

        val lastUsed = lastActiveTimes(packages, now)
        val traffic24h = trafficByUid(uids, start = now - 24 * HOUR, end = now)
        // Use a 2h window for the "running" heuristic to avoid stale 24h false positives
        val traffic2h = trafficByUid(uids, start = now - 2 * HOUR, end = now)

        return watched.map { (app, uid) ->
            val notificationActive = ongoing?.contains(app.packageName) ?: false
            val lastActive = lastUsed?.get(app.packageName)
            val (tx24h, rx24h) = traffic24h.totals[uid] ?: NO_TRAFFIC
            val (tx2h, rx2h) = traffic2h.totals[uid] ?: NO_TRAFFIC

            // App is "running" if:
            // 1. It has an active foreground notification, OR
            // 2. It was in foreground within the last 15 minutes, OR
            // 3. It has network activity in the last 2h (bandwidth apps run as background services)
            val recentlyActive = lastActive?.let { (now - it) < 15 * 60 * 1000 } ?: false
            val hasRecentNetworkActivity = (tx2h + rx2h) > 1024 // >1KB in last 2h

            AppStatus(
                slug = app.slug,
                running = Detection.resolveRunning(
                    canSeeNotifications = canSeeNotifications,
                    // Only the 2h scan contributes to running. Partial totals
                    // can prove activity, but cannot rule it out.
                    canSeeUsage = usageGranted && lastUsed != null && traffic2h.complete,
                    notificationActive = notificationActive,
                    recentlyActive = recentlyActive,
                    hasRecentNetworkActivity = hasRecentNetworkActivity,
                ),
                notificationActive = notificationActive,
                netTx24h = tx24h,
                netRx24h = rx24h,
                lastActive = lastActive?.let {
                    Instant.ofEpochMilli(it)
                        .atOffset(ZoneOffset.UTC)
                        .format(DateTimeFormatter.ISO_INSTANT)
                },
            )
        }
    }

    /** Check whether a package is installed on this device. */
    fun isInstalled(packageName: String): Boolean = sources.uidOf(packageName) != null

    /** Last foreground time in the past 24h per watched package; one device-wide query. */
    private fun lastActiveTimes(packages: Set<String>, now: Long): Map<String, Long>? {
        val stats = try {
            sources.queryUsage(UsageStatsManager.INTERVAL_DAILY, now - 24 * HOUR, now)
        } catch (_: RuntimeException) {
            // Access may change between the permission check and the query.
            null
        } ?: return null
        val latest = HashMap<String, Long>()
        for (record in stats) {
            if (record.packageName !in packages || record.lastTimeUsed <= 0) continue
            latest.merge(record.packageName, record.lastTimeUsed, ::maxOf)
        }
        return latest
    }

    private data class Traffic(
        val totals: Map<Int, Pair<Long, Long>>,
        val complete: Boolean,
    )

    /**
     * Bytes (tx, rx) per watched uid over Wi-Fi and mobile; one device-wide
     * summary per network type. Each summary is closed even if reading it fails.
     */
    @Suppress("DEPRECATION")
    private fun trafficByUid(uids: Set<Int>, start: Long, end: Long): Traffic {
        var complete = true
        val totals = HashMap<Int, Pair<Long, Long>>()
        for (networkType in intArrayOf(
            ConnectivityManager.TYPE_WIFI,
            ConnectivityManager.TYPE_MOBILE,
        )) {
            try {
                val summary = sources.openTraffic(networkType, start, end)
                if (summary == null) {
                    complete = false
                    continue
                }
                summary.use {
                    while (true) {
                        val b = summary.next() ?: break
                        if (b.uid !in uids) continue
                        val (tx, rx) = totals[b.uid] ?: NO_TRAFFIC
                        totals[b.uid] = (tx + b.txBytes) to (rx + b.rxBytes)
                    }
                }
            } catch (_: Exception) {
                // Keep the rows already read and still try the other transport.
                complete = false
            }
        }
        return Traffic(totals, complete)
    }

    private companion object {
        const val HOUR = 60 * 60 * 1000L
        val NO_TRAFFIC = 0L to 0L
    }
}
