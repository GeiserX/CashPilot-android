package com.cashpilot.android.service

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.cashpilot.android.util.Permissions
import java.io.Closeable

/** One per-app traffic row from a device-wide network summary. */
internal data class TrafficBucket(val uid: Int, val txBytes: Long, val rxBytes: Long)

/** A device-wide network summary, read one bucket at a time. Must be closed. */
internal interface TrafficCursor : Closeable {
    /** The next bucket, or null when the summary is exhausted. */
    fun next(): TrafficBucket?
}

/** One row of a device-wide usage-stats query. */
internal data class UsageRecord(val packageName: String, val lastTimeUsed: Long)

/**
 * Everything [AppDetector] reads from the device. The Android implementation
 * is [AndroidDetectionSources]; tests pass a fake, which is how they count the
 * device-wide scans one refresh makes.
 */
internal interface DetectionSources {
    /** Notification-listener access is granted in system settings. */
    fun notificationAccess(): Boolean

    /** Usage access is granted (gates usage stats AND per-app network stats). */
    fun usageAccess(): Boolean

    /**
     * Packages with an ongoing notification, or null when the listener cannot
     * vouch for its view (not connected, or still syncing).
     */
    fun ongoingNotifications(): Set<String>?

    /** When the app itself ended its ongoing notification, or null when that was not seen or it is back. */
    fun notificationEndedAt(packageName: String): Long?

    /** The app's uid, or null when the package is not installed. */
    fun uidOf(packageName: String): Int?

    /**
     * Android holds the package in its stopped state: force-stopped, or never
     * opened since it was installed. It runs nothing until someone opens it.
     * Needs neither access. False when the package is not installed.
     */
    fun isForceStopped(packageName: String): Boolean

    /** One device-wide usage-stats query. Null when the service is missing. */
    fun queryUsage(intervalType: Int, start: Long, end: Long): List<UsageRecord>?

    /** One device-wide network summary. Null when the service is missing. */
    fun openTraffic(networkType: Int, start: Long, end: Long): TrafficCursor?
}

internal class AndroidDetectionSources(private val context: Context) : DetectionSources {
    private val packageManager: PackageManager = context.packageManager
    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
    private val networkStatsManager =
        context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager

    override fun notificationAccess(): Boolean = Permissions.hasNotificationAccess(context)

    override fun usageAccess(): Boolean = Permissions.hasUsageAccess(context)

    override fun ongoingNotifications(): Set<String>? = AppNotificationListener.snapshot()

    override fun notificationEndedAt(packageName: String): Long? = AppNotificationListener.endedAt(packageName)

    override fun uidOf(packageName: String): Int? = infoOf(packageName)?.uid

    override fun isForceStopped(packageName: String): Boolean =
        (infoOf(packageName)?.flags ?: 0) and ApplicationInfo.FLAG_STOPPED != 0

    private fun infoOf(packageName: String): ApplicationInfo? =
        try {
            packageManager.getApplicationInfo(packageName, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    override fun queryUsage(intervalType: Int, start: Long, end: Long): List<UsageRecord>? {
        val usm = usageStatsManager ?: return null
        return usm.queryUsageStats(intervalType, start, end)
            ?.map { UsageRecord(it.packageName, it.lastTimeUsed) }
    }

    @Suppress("DEPRECATION")
    override fun openTraffic(networkType: Int, start: Long, end: Long): TrafficCursor? {
        val nsm = networkStatsManager ?: return null
        // querySummary gives per-app breakdowns for every uid on the device.
        val bucket = NetworkStats.Bucket()
        val summary = nsm.querySummary(networkType, null, start, end) ?: return null
        return object : TrafficCursor {
            override fun next(): TrafficBucket? {
                if (!summary.getNextBucket(bucket)) return null
                return TrafficBucket(bucket.uid, bucket.txBytes, bucket.rxBytes)
            }

            override fun close() = summary.close()
        }
    }
}
