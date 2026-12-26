package com.cashpilot.android.board

import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.net.ConnectivityManager
import android.os.Process
import android.provider.Settings.Secure
import android.service.notification.StatusBarNotification
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.cashpilot.android.BuildConfig
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.AppDetector
import com.cashpilot.android.service.AppNotificationListener
import com.cashpilot.android.service.DetectionSources
import com.cashpilot.android.service.TrafficBucket
import com.cashpilot.android.service.TrafficCursor
import com.cashpilot.android.service.UsageRecord
import com.cashpilot.android.ui.AppState
import com.cashpilot.android.ui.MainViewModel
import com.cashpilot.android.ui.board.BoardApp
import com.cashpilot.android.ui.theme.CashPilotTheme
import com.cashpilot.android.util.SettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.Instant

/**
 * EarnApp has two packages: the one 1.2.0 watched, which phones still run, and
 * the one from EarnApp's own site. Either one is EarnApp, and both are one app.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE)
class EarnAppPackagesTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = RuntimeEnvironment.getApplication()
    private val now = 1_800_000_000_000L

    @Before
    fun onlyTheBuildThatWatchesEarnApp() {
        assumeTrue(BuildConfig.FLAVOR == "sideload")
        AppNotificationListener.resync { emptyList() }
    }

    @After
    fun forgetNotifications() = AppNotificationListener.invalidate()

    // ------------------------------------------------- detection

    /** A phone with [uids] installed and these signs of life. */
    private class Phone(val uids: Map<String, Int>, val now: Long, val ongoing: Set<String>, val used: List<UsageRecord>, val bytes: List<TrafficBucket>) : DetectionSources {
        override fun notificationAccess() = true
        override fun usageAccess() = true
        override fun ongoingNotifications() = ongoing
        override fun notificationEndedAt(packageName: String): Long? = null
        override fun uidOf(packageName: String) = uids[packageName]
        override fun isForceStopped(packageName: String) = false
        override fun queryUsage(intervalType: Int, start: Long, end: Long) = used
        override fun openTraffic(networkType: Int, start: Long, end: Long): TrafficCursor {
            @Suppress("DEPRECATION")
            val rows = (if (networkType == ConnectivityManager.TYPE_WIFI) bytes else emptyList()).iterator()
            return object : TrafficCursor {
                override fun next() = if (rows.hasNext()) rows.next() else null
                override fun close() = Unit
            }
        }
    }

    private fun detect(
        uids: Map<String, Int>,
        ongoing: Set<String> = emptySet(),
        used: List<UsageRecord> = emptyList(),
        bytes: List<TrafficBucket> = emptyList(),
    ) = AppDetector(Phone(uids, now, ongoing, used, bytes)) { now }.detectAll(setOf("earnapp"))

    /** Each signal of [pkg] alone proves EarnApp runs, and no signal means stopped. */
    private fun everySignalWorks(uids: Map<String, Int>, pkg: String) {
        assertEquals("one report entry, stopped", listOf(false), detect(uids).map { it.running })
        detect(uids, ongoing = setOf(pkg)).single().let { assertEquals(true, it.running); assertTrue(it.notificationActive) }
        val used = now - 60_000
        detect(uids, used = listOf(UsageRecord(pkg, used))).single().let {
            assertEquals(true, it.running)
            assertEquals(Instant.ofEpochMilli(used), Instant.parse(it.lastActive))
        }
        detect(uids, bytes = listOf(TrafficBucket(uids.getValue(pkg), txBytes = 4096, rxBytes = 8192))).single().let {
            assertEquals(true, it.running)
            assertEquals(4096L to 8192L, it.netTx24h to it.netRx24h)
        }
    }

    @Test
    fun theOldPackageAloneIsDetected() = everySignalWorks(mapOf(OLD to 1), OLD)

    @Test
    fun theNewPackageAloneIsDetected() = everySignalWorks(mapOf(NEW to 2), NEW)

    @Test
    fun withBothEitherOneRunningIsEnough() {
        val both = mapOf(OLD to 1, NEW to 2)
        everySignalWorks(both, OLD)
        everySignalWorks(both, NEW)
        // Traffic adds up, and the latest use counts.
        val s = detect(
            both,
            used = listOf(UsageRecord(OLD, now - 9_000), UsageRecord(NEW, now - 5_000)),
            bytes = listOf(TrafficBucket(1, 1000, 1000), TrafficBucket(2, 500, 500)),
        ).single()
        assertEquals(3000L, s.netTx24h + s.netRx24h)
        assertEquals(Instant.ofEpochMilli(now - 5_000), Instant.parse(s.lastActive))
        // Two packages under one uid share its traffic: it counts once.
        val shared = detect(mapOf(OLD to 1, NEW to 1), bytes = listOf(TrafficBucket(1, 1000, 1000))).single()
        assertEquals(2000L, shared.netTx24h + shared.netRx24h)
    }

    @Test
    fun withNeitherThereIsNoReportEntry() = assertTrue(detect(emptyMap(), ongoing = setOf(OLD, NEW)).isEmpty())

    // ------------------------------------------------- notification listener

    @Suppress("DEPRECATION") // The only public constructor.
    private fun notification(pkg: String) = StatusBarNotification(
        pkg, pkg, 1, null, 1, 1, 0, Notification().apply { flags = Notification.FLAG_ONGOING_EVENT }, Process.myUserHandle(), 1L,
    )

    private fun listenerHears(pkg: String) {
        Robolectric.buildService(AppNotificationListener::class.java).get().onNotificationPosted(notification(pkg))
        assertEquals(setOf(pkg), AppNotificationListener.snapshot())
        // And the full scan on connect keeps it.
        AppNotificationListener.resync { listOf(pkg, "com.example.other") }
        assertEquals(setOf(pkg), AppNotificationListener.snapshot())
    }

    @Test
    fun theListenerHearsTheOldPackage() = listenerHears(OLD)

    @Test
    fun theListenerHearsTheNewPackage() = listenerHears(NEW)

    // ------------------------------------------------- the manifest

    @Test
    fun theManifestLetsTheAppSeeEveryPackage() {
        val files = listOf("src/main/AndroidManifest.xml", "src/sideload/AndroidManifest.xml").map { File(it).readText() }
        val queried = files.flatMap { Regex("""<package android:name="([^"]+)"""").findAll(it).map { m -> m.groupValues[1] } }
        assertEquals(KnownApps.byPackage.keys + OLD, queried.toSet())
    }

    // ------------------------------------------------- Open

    private fun install(pkg: String, launcher: Boolean = true) {
        val pm = shadowOf(app.packageManager)
        pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = ApplicationInfo().apply { packageName = pkg; uid = pkg.hashCode() and 0xffff } })
        if (!launcher) return
        val main = ComponentName(pkg, "$pkg.Main")
        pm.addOrUpdateActivity(ActivityInfo().apply { packageName = pkg; name = main.className; exported = true })
        pm.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER); addCategory(Intent.CATEGORY_DEFAULT) })
    }

    /** Opens the board's EarnApp row with the packages installed, taps Open, and returns what Android was asked to start. */
    private fun open(): Intent {
        val vm = start()
        assertEquals("one row", 1, vm.apps.value.count { it.app.slug == "earnapp" })
        assertFalse(vm.apps.value.single { it.app.slug == "earnapp" }.state == AppState.NOT_INSTALLED)
        rule.onAllNodesWithText("EarnApp").onFirst().performScrollTo().performClick()
        rule.onNodeWithText("Open EarnApp").performScrollTo().performClick()
        rule.waitForIdle()
        return shadowOf(app).nextStartedActivity
    }

    private fun start(): MainViewModel {
        Secure.putString(app.contentResolver, "enabled_notification_listeners", ComponentName(app, AppNotificationListener::class.java).flattenToString())
        runBlocking { SettingsStore.update(app) { Settings(setupCompleted = true) } }
        val vm = MainViewModel(app)
        vm.refreshStatuses()
        rule.setContent { CashPilotTheme(darkTheme = true) { BoardApp(vm) } }
        rule.waitUntil(10_000) { ShadowLooper.idleMainLooper(); vm.apps.value.isNotEmpty() && rule.onAllNodesWithContentDescription("Settings").fetchSemanticsNodes().isNotEmpty() }
        shadowOf(app).clearNextStartedActivities()
        return vm
    }

    @Test
    fun openStartsTheOldPackage() {
        install(OLD)
        assertEquals(OLD, open().component?.packageName)
    }

    @Test
    fun openStartsTheNewPackage() {
        install(NEW)
        assertEquals(NEW, open().component?.packageName)
    }

    @Test
    fun withBothOpenStartsOneOfThem() {
        install(OLD)
        install(NEW)
        assertEquals(NEW, open().component?.packageName)
        assertEquals("only one app starts", null, shadowOf(app).nextStartedActivity)
    }

    @Test
    fun withoutALauncherOpenShowsTheInstalledPackagesSettings() {
        install(OLD, launcher = false)
        assertEquals("package:$OLD", open().dataString)
    }

    @Test
    fun withNeitherEarnAppIsNotInstalled() {
        // Another app, so the board has a row at all.
        install(KnownApps.everywhere.first().packageName)
        val vm = start()
        assertEquals(AppState.NOT_INSTALLED, vm.apps.value.single { it.app.slug == "earnapp" }.state)
        assertEquals(0, rule.onAllNodesWithText("Open EarnApp").fetchSemanticsNodes().size)
    }

    private companion object {
        const val OLD = "com.brd.earnapp.play"
        const val NEW = "com.brd.earnapp"
    }
}
