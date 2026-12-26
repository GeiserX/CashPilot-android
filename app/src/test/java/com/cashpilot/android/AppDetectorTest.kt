@file:Suppress("DEPRECATION") // ConnectivityManager.TYPE_* are what querySummary takes

package com.cashpilot.android

import android.app.usage.UsageStatsManager
import android.net.ConnectivityManager
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.AppDetector
import com.cashpilot.android.service.DetectionSources
import com.cashpilot.android.service.TrafficBucket
import com.cashpilot.android.service.TrafficCursor
import com.cashpilot.android.service.UsageRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * [AppDetector] against a fake device. The fake counts every device-wide scan,
 * so these tests can hold a refresh to one usage query and one network summary
 * per window and network type, however many apps are watched.
 */
class AppDetectorTest {

    private val now = 1_800_000_000_000L
    private val hour = 60 * 60 * 1000L

    private val earnapp = KnownApps.all[0]
    private val mysterium = KnownApps.all[1]
    private val traffmonetizer = KnownApps.all[2]

    private class FakeSources(
        var notificationAccess: Boolean = true,
        var usageAccess: Boolean = true,
        var ongoing: Set<String>? = emptySet(),
        val uids: Map<String, Int> = emptyMap(),
        val usage: List<UsageRecord>? = emptyList(),
        val usageFails: Boolean = false,
        /** Buckets per (networkType, window start). */
        val traffic: Map<Pair<Int, Long>, List<TrafficBucket>> = emptyMap(),
        /** Network types whose cursor throws after its first bucket. */
        val failingTypes: Set<Int> = emptySet(),
        val ended: Map<String, Long> = emptyMap(),
        val forceStopped: Set<String> = emptySet(),
    ) : DetectionSources {
        val usageQueries = mutableListOf<Triple<Int, Long, Long>>()
        val trafficQueries = mutableListOf<Triple<Int, Long, Long>>()
        var openCursors = 0
        var notificationScans = 0

        override fun notificationAccess() = notificationAccess
        override fun usageAccess() = usageAccess
        override fun ongoingNotifications(): Set<String>? {
            notificationScans++
            return ongoing
        }
        override fun notificationEndedAt(packageName: String) = ended[packageName]
        override fun uidOf(packageName: String) = uids[packageName]
        override fun isForceStopped(packageName: String) = packageName in forceStopped

        override fun queryUsage(intervalType: Int, start: Long, end: Long): List<UsageRecord>? {
            usageQueries += Triple(intervalType, start, end)
            if (usageFails) throw SecurityException("usage access revoked")
            return usage
        }

        override fun openTraffic(networkType: Int, start: Long, end: Long): TrafficCursor {
            trafficQueries += Triple(networkType, start, end)
            val rows = traffic[networkType to start].orEmpty().iterator()
            val fails = networkType in failingTypes
            openCursors++
            return object : TrafficCursor {
                var served = 0
                var closed = false
                override fun next(): TrafficBucket? {
                    if (fails && served > 0) throw IllegalStateException("summary broke mid-read")
                    if (!rows.hasNext()) return null
                    served++
                    return rows.next()
                }

                override fun close() {
                    if (!closed) openCursors--
                    closed = true
                }
            }
        }
    }

    private fun detector(sources: FakeSources) = AppDetector(sources) { now }

    private val allInstalled = mapOf(
        earnapp.packageName to 10_001,
        mysterium.packageName to 10_002,
        traffmonetizer.packageName to 10_003,
    )

    // ------------------------------------------------- a killed app, and its older traffic

    /** The app moved 13 KB in the last 2 hours, and nothing else shows life. */
    private fun quiet(
        ongoing: Set<String>? = emptySet(),
        ended: Map<String, Long> = emptyMap(),
        forceStopped: Set<String> = emptySet(),
        notificationAccess: Boolean = true,
        usageAccess: Boolean = true,
        bytes: Long = 13 * 1024,
    ): Boolean? {
        val uid = allInstalled.getValue(earnapp.packageName)
        val sources = FakeSources(
            notificationAccess, usageAccess, ongoing, allInstalled, ended = ended, forceStopped = forceStopped,
            traffic = if (!usageAccess) emptyMap() else mapOf(
                (ConnectivityManager.TYPE_WIFI to now - 2 * hour) to listOf(TrafficBucket(uid, bytes, 0)),
            ),
        )
        return detector(sources).detectAll(setOf(earnapp.slug)).single().running
    }

    @Test
    fun `a force-stopped app is stopped at once, whatever it moved before`() {
        assertEquals(false, quiet(forceStopped = setOf(earnapp.packageName)))
    }

    @Test
    fun `a force stop is seen with only one access, or none`() {
        val stopped = setOf(earnapp.packageName)
        assertEquals(false, quiet(ongoing = null, notificationAccess = false, forceStopped = stopped))
        assertEquals(false, quiet(usageAccess = false, forceStopped = stopped))
        assertEquals(false, quiet(ongoing = null, notificationAccess = false, usageAccess = false, forceStopped = stopped))
    }

    @Test
    fun `an app with two packages is stopped only when every installed one is`() {
        val two = KnownApps.all.firstOrNull { it.packages.size > 1 } ?: return
        val (a, b) = two.packages
        fun state(installed: List<String>, stopped: Set<String>) = detector(
            FakeSources(
                uids = installed.associateWith { 10_050 + installed.indexOf(it) },
                forceStopped = stopped,
                traffic = mapOf((ConnectivityManager.TYPE_WIFI to now - 2 * hour) to listOf(TrafficBucket(10_050, 4096, 0))),
            ),
        ).detectAll(setOf(two.slug)).single().running
        assertEquals(true, state(listOf(a, b), setOf(b)))
        assertEquals(false, state(listOf(a, b), setOf(a, b)))
        assertEquals(false, state(listOf(a), setOf(a)))
    }

    @Test
    fun `traffic does not prove life once the app's notification has ended`() {
        // It may be from before the app died, or the app may work on without a
        // notification. Neither running nor stopped is a fact.
        assertNull(quiet(ended = mapOf(earnapp.packageName to now - 30 * 60_000)))
        assertNull(quiet(ended = mapOf(earnapp.packageName to now - 4 * hour)))
    }

    @Test
    fun `an ended notification puts only its own package's traffic in doubt`() {
        val two = KnownApps.all.firstOrNull { it.packages.size > 1 } ?: return
        val (a, b) = two.packages
        fun state(trafficUid: Int, uidOfB: Int = 10_051) = detector(
            FakeSources(
                uids = mapOf(a to 10_050, b to uidOfB),
                ended = mapOf(a to now - 30 * 60_000),
                traffic = mapOf((ConnectivityManager.TYPE_WIFI to now - 2 * hour) to listOf(TrafficBucket(trafficUid, 4096, 0))),
            ),
        ).detectAll(setOf(two.slug)).single().running
        assertEquals(true, state(trafficUid = 10_051))
        assertNull(state(trafficUid = 10_050))
        assertNull(state(trafficUid = 10_050, uidOfB = 10_050), "one uid: the bytes can be from either package")
    }

    @Test
    fun `an ended notification and no traffic is stopped`() {
        assertEquals(false, quiet(ended = mapOf(earnapp.packageName to now - 30 * 60_000), bytes = 0))
    }

    @Test
    fun `traffic proves life again once all of it is from after the notification ended`() {
        assertEquals(true, quiet(ended = mapOf(earnapp.packageName to now - 5 * hour)))
    }

    @Test
    fun `an app that never showed a notification stays running on traffic alone`() {
        assertEquals(true, quiet())
    }

    // ------------------------------------------------- notification listener

    @Test
    fun `granted access with the listener disconnected is unknown, not stopped`() {
        // Access is on in settings, but the listener is not bound (killed, not
        // yet connected, or still syncing). Its silence is not evidence.
        val sources = FakeSources(ongoing = null, uids = allInstalled)
        val status = detector(sources).detectAll(setOf(earnapp.slug)).single()
        assertNull(status.running, "a disconnected listener must not report STOPPED")
    }

    @Test
    fun `positive network evidence still counts with the listener disconnected`() {
        val uid = allInstalled.getValue(earnapp.packageName)
        val sources = FakeSources(
            ongoing = null,
            uids = allInstalled,
            traffic = mapOf(
                (ConnectivityManager.TYPE_WIFI to now - 2 * hour) to listOf(TrafficBucket(uid, 4096, 4096)),
            ),
        )
        assertEquals(true, detector(sources).detectAll(setOf(earnapp.slug)).single().running)
    }

    @Test
    fun `a connected listener with full access and no signal is a real stopped`() {
        val sources = FakeSources(ongoing = emptySet(), uids = allInstalled)
        assertEquals(false, detector(sources).detectAll(setOf(earnapp.slug)).single().running)
    }

    @Test
    fun `an ongoing notification proves it is running`() {
        val sources = FakeSources(ongoing = setOf(earnapp.packageName), uids = allInstalled)
        val status = detector(sources).detectAll(setOf(earnapp.slug)).single()
        assertEquals(true, status.running)
        assertTrue(status.notificationActive)
    }

    @Test
    fun `only usage newer than fifteen minutes proves activity during disconnect`() {
        val sources = FakeSources(
            ongoing = null,
            uids = allInstalled,
            usage = listOf(
                UsageRecord(earnapp.packageName, now - 15 * 60_000 + 1),
                UsageRecord(mysterium.packageName, now - 15 * 60_000),
            ),
        )
        val apps = detector(sources).detectAll(setOf(earnapp.slug, mysterium.slug)).associateBy { it.slug }
        assertEquals(true, apps.getValue(earnapp.slug).running)
        assertNull(apps.getValue(mysterium.slug).running)
    }

    @Test
    fun `usage query failure preserves notification evidence and makes silence unknown`() {
        val sources = FakeSources(
            ongoing = setOf(earnapp.packageName),
            uids = allInstalled,
            usageFails = true,
        )
        val apps = detector(sources).detectAll(setOf(earnapp.slug, mysterium.slug)).associateBy { it.slug }
        assertEquals(true, apps.getValue(earnapp.slug).running)
        assertNull(apps.getValue(mysterium.slug).running)
    }

    @Test
    fun `missing usage service is unknown even when access is granted`() {
        val sources = FakeSources(uids = allInstalled, usage = null)
        assertNull(detector(sources).detectAll(setOf(earnapp.slug)).single().running)
    }

    @Test
    fun `partial recent traffic can prove activity but cannot prove stopped`() {
        val e = allInstalled.getValue(earnapp.packageName)
        val m = allInstalled.getValue(mysterium.packageName)
        val sources = FakeSources(
            uids = allInstalled,
            traffic = mapOf(
                (ConnectivityManager.TYPE_WIFI to now - 2 * hour) to listOf(TrafficBucket(e, 512, 512)),
                (ConnectivityManager.TYPE_MOBILE to now - 2 * hour) to listOf(
                    TrafficBucket(e, 0, 1), TrafficBucket(m, 512, 512),
                ),
            ),
            failingTypes = setOf(ConnectivityManager.TYPE_WIFI),
        )
        val apps = detector(sources).detectAll(setOf(earnapp.slug, mysterium.slug)).associateBy { it.slug }
        assertEquals(true, apps.getValue(earnapp.slug).running)
        assertNull(apps.getValue(mysterium.slug).running)
        assertEquals(0, sources.openCursors)
    }

    // ------------------------------------------------------------- batching

    @Test
    fun `one refresh scans the device once per source, however many apps`() {
        val sources = FakeSources(uids = allInstalled)
        val enabled = setOf(earnapp.slug, mysterium.slug, traffmonetizer.slug)

        assertEquals(3, detector(sources).detectAll(enabled).size)

        assertEquals(1, sources.notificationScans)
        assertEquals(1, sources.usageQueries.size, "usage stats queried ${sources.usageQueries.size} times")
        // 24h and 2h windows, each over Wi-Fi and mobile.
        assertEquals(4, sources.trafficQueries.size, "network summary opened ${sources.trafficQueries.size} times")
    }

    @Test
    fun `the query windows are unchanged`() {
        val sources = FakeSources(uids = allInstalled)
        detector(sources).detectAll(setOf(earnapp.slug, mysterium.slug))

        assertEquals(
            setOf(Triple(UsageStatsManager.INTERVAL_DAILY, now - 24 * hour, now)),
            sources.usageQueries.toSet(),
        )
        assertEquals(
            setOf(
                Triple(ConnectivityManager.TYPE_WIFI, now - 24 * hour, now),
                Triple(ConnectivityManager.TYPE_MOBILE, now - 24 * hour, now),
                Triple(ConnectivityManager.TYPE_WIFI, now - 2 * hour, now),
                Triple(ConnectivityManager.TYPE_MOBILE, now - 2 * hour, now),
            ),
            sources.trafficQueries.toSet(),
        )
    }

    @Test
    fun `only enabled installed apps are reported`() {
        val sources = FakeSources(
            uids = mapOf(earnapp.packageName to 10_001, traffmonetizer.packageName to 10_003),
        )
        // mysterium is enabled but not installed; traffmonetizer is installed but off.
        val result = detector(sources).detectAll(setOf(earnapp.slug, mysterium.slug))
        assertEquals(listOf(earnapp.slug), result.map { it.slug })
    }

    @Test
    fun `an app dropped in an update is not reported, although it is installed and in the saved list`() {
        // 1.2.0 watched Repocket and saved its slug. It ended bandwidth sharing in 2026.
        val saved = setOf("repocket", mysterium.slug)
        val sources = FakeSources(uids = mapOf("com.app.repocket" to 10_004, mysterium.packageName to 10_002))
        val result = detector(sources).detectAll(Settings.enabledFrom(stored = saved, seen = saved))
        assertEquals(listOf(mysterium.slug), result.map { it.slug })
    }

    @Test
    fun `Noderr, dropped in 1_3_2, is not reported and every other saved choice stays`() {
        // Saved by 1.3.1 with Noderr on and Grass switched off. All three are installed and running.
        val grass = KnownApps.bySlug.getValue("grass")
        val seen = KnownApps.all.map { it.slug }.toSet() + "noderr"
        val uids = mapOf("com.noderr.micronode" to 10_006, mysterium.packageName to 10_002, grass.packageName to 10_007)
        val sources = FakeSources(ongoing = uids.keys, uids = uids)
        val result = detector(sources).detectAll(Settings.enabledFrom(stored = seen - "grass", seen = seen))
        assertEquals(listOf(mysterium.slug to true), result.map { it.slug to it.running })
    }

    @Test
    fun `Titan, dropped after 1_3_2, is not reported and every other saved choice stays`() {
        // Saved by 1.3.2 with Titan on and Grass switched off. All three are installed and running.
        val grass = KnownApps.bySlug.getValue("grass")
        val seen = KnownApps.all.map { it.slug }.toSet() + "titan"
        val uids = mapOf("com.titan_network_vip.titan_app" to 10_008, mysterium.packageName to 10_002, grass.packageName to 10_007)
        val sources = FakeSources(ongoing = uids.keys, uids = uids)
        val result = detector(sources).detectAll(Settings.enabledFrom(stored = seen - "grass", seen = seen))
        assertEquals(listOf(mysterium.slug to true), result.map { it.slug to it.running })
    }

    @Test
    fun `Nodepay, dropped after 1_3_2, is not reported and every other saved choice stays`() {
        // Saved by 1.3.2 with Nodepay on and Grass switched off. All three are installed and running.
        val grass = KnownApps.bySlug.getValue("grass")
        val seen = KnownApps.all.map { it.slug }.toSet() + "nodepay"
        val uids = mapOf("ai.nodepay.mobileapp" to 10_008, mysterium.packageName to 10_002, grass.packageName to 10_007)
        val sources = FakeSources(ongoing = uids.keys, uids = uids)
        val result = detector(sources).detectAll(Settings.enabledFrom(stored = seen - "grass", seen = seen))
        assertEquals(listOf(mysterium.slug to true), result.map { it.slug to it.running })
    }

    @Test
    fun `Traffmonetizer saved by 1_2_0 is reported again, in the APK build only`() {
        val pkg = "com.traffmonetizer.client"
        val saved = KnownApps.watchedIn110
        val sources = FakeSources(ongoing = setOf(pkg), uids = mapOf(pkg to 10_005))
        val result = detector(sources).detectAll(Settings.enabledFrom(stored = saved, seen = saved))
        val expected = if (BuildConfig.FLAVOR == "sideload") listOf("traffmonetizer" to true) else emptyList()
        assertEquals(expected, result.map { it.slug to it.running })
    }

    @Test
    fun `nothing enabled and installed means no device scan at all`() {
        val sources = FakeSources(uids = emptyMap())
        assertEquals(emptyList<Any>(), detector(sources).detectAll(setOf(earnapp.slug)))
        assertEquals(0, sources.notificationScans)
        assertEquals(0, sources.usageQueries.size)
        assertEquals(0, sources.trafficQueries.size)
    }

    // ------------------------------------------------------- per-app figures

    @Test
    fun `each app gets its own traffic and last use from the shared scans`() {
        val e = allInstalled.getValue(earnapp.packageName)
        val m = allInstalled.getValue(mysterium.packageName)
        val stranger = 99_999
        val sources = FakeSources(
            uids = allInstalled,
            usage = listOf(
                UsageRecord(earnapp.packageName, now - 5 * 60 * 1000L),
                UsageRecord(earnapp.packageName, now - 3 * hour),
                UsageRecord(mysterium.packageName, 0L),
            ),
            traffic = mapOf(
                (ConnectivityManager.TYPE_WIFI to now - 24 * hour) to listOf(
                    TrafficBucket(e, 100, 200),
                    TrafficBucket(m, 7, 8),
                    TrafficBucket(stranger, 1_000_000, 1_000_000),
                    TrafficBucket(e, 1, 2),
                ),
                (ConnectivityManager.TYPE_MOBILE to now - 24 * hour) to listOf(TrafficBucket(e, 10, 20)),
            ),
        )
        val bySlug = detector(sources)
            .detectAll(setOf(earnapp.slug, mysterium.slug))
            .associateBy { it.slug }

        val ea = bySlug.getValue(earnapp.slug)
        assertEquals(111L, ea.netTx24h)
        assertEquals(222L, ea.netRx24h)
        assertEquals(true, ea.running, "used 5 minutes ago")
        assertEquals("2027-01-15T07:55:00Z", ea.lastActive)

        val my = bySlug.getValue(mysterium.slug)
        assertEquals(7L, my.netTx24h)
        assertEquals(8L, my.netRx24h)
        assertNull(my.lastActive, "a zero lastTimeUsed is no use at all")
        assertEquals(false, my.running, "24h bytes alone do not prove it is running now")
    }

    // ---------------------------------------------------------------- closing

    @Test
    fun `every network summary is closed, even when one breaks mid-read`() {
        val e = allInstalled.getValue(earnapp.packageName)
        val sources = FakeSources(
            uids = allInstalled,
            traffic = mapOf(
                (ConnectivityManager.TYPE_WIFI to now - 24 * hour) to listOf(TrafficBucket(e, 1, 1), TrafficBucket(e, 1, 1)),
                (ConnectivityManager.TYPE_MOBILE to now - 24 * hour) to listOf(TrafficBucket(e, 5, 6)),
            ),
            failingTypes = setOf(ConnectivityManager.TYPE_WIFI),
        )
        val status = detector(sources).detectAll(setOf(earnapp.slug)).single()

        assertEquals(0, sources.openCursors, "a network summary was left open")
        // The broken Wi-Fi read does not cost the mobile figures.
        assertEquals(6L, status.netTx24h)
        assertEquals(7L, status.netRx24h)
        assertEquals(false, status.running, "only the 24h scan failed")
    }
}
