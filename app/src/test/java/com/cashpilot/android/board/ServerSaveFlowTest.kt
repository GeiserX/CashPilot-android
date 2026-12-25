package com.cashpilot.android.board

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.provider.Settings.Secure
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import com.cashpilot.android.R
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.AppNotificationListener
import com.cashpilot.android.service.Heartbeat
import com.cashpilot.android.testFleetIdentity
import com.cashpilot.android.testFleetServer
import com.cashpilot.android.ui.MainViewModel
import com.cashpilot.android.ui.board.BoardApp
import com.cashpilot.android.ui.board.hasDraft
import com.cashpilot.android.ui.board.needsReportDisclosure
import com.cashpilot.android.ui.theme.CashPilotTheme
import com.cashpilot.android.util.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Typing a server address saves nothing and sends nothing: a half-typed
 * address must never get the key. The report disclosure comes before the
 * first report to an address that gets no reports yet, and only Connect and
 * send, or Test connection for an address that already gets them, saves and
 * sends. Every report goes to a local server that records it, so each test
 * proves what was sent, not only what was stored.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE)
class ServerSaveFlowTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val rotation = StateRestorationTester(rule)

    private val app get() = RuntimeEnvironment.getApplication()
    private val installId = "0123456789abcdef0123456789abcdef"

    /**
     * A local CashPilotClub that accepts every report and records its Authorization
     * header. It answers under [base], so a server behind a path can be tested.
     */
    private class Fake(base: String = "", reply: String = """{"status":"ok","worker_id":1}""") {
        val bearers = CopyOnWriteArrayList<String?>()

        /** The worker name each report carried, which the server stores and Fleet shows. */
        val names = CopyOnWriteArrayList<String?>()
        private val identity = testFleetIdentity()
        val pin = identity.pin
        private val server = testFleetServer(identity).apply {
            createContext("$base/api/workers/heartbeat") { ex ->
                val body = Json.parseToJsonElement(ex.requestBody.readBytes().decodeToString()).jsonObject
                names += body["name"]?.jsonPrimitive?.content
                bearers += ex.requestHeaders.getFirst("Authorization")
                val bytes = reply.toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }
            start()
        }
        val url = "https://127.0.0.1:${server.address.port}$base"
        fun stop() = server.stop(0)
    }

    /**
     * Runs [body] against a fresh [Fake], with [saved] (given the fake's URL)
     * in storage. With [home], one watched app is installed and notification
     * access is on, so the home screen shows. [failing] makes the last report
     * a failed one, so home offers Check connection. Heartbeat and the
     * settings are process-wide in this sandbox, so both are reset before and
     * after.
     */
    private fun withServer(
        failing: Boolean = false,
        home: Boolean = true,
        base: String = "",
        reply: String = """{"status":"ok","worker_id":1}""",
        saved: (String) -> Settings,
        body: (Fake) -> Unit,
    ) {
        val fake = Fake(base, reply)
        try {
            // No scheduled report may land on the fake while the test counts.
            val work = WorkManager.getInstance(app)
            work.cancelAllWork().result.get()
            val deadline = System.currentTimeMillis() + 5_000
            while (work.getWorkInfos(WorkQuery.fromStates(WorkInfo.State.RUNNING)).get().isNotEmpty() &&
                System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(50)
            }
            val s = saved(fake.url).let { if (it.serverUrl.isNotBlank()) it.copy(uiKey = fake.pin) else it }
            runBlocking { SettingsStore.update(app) { s } }
            Heartbeat.matchServer(app, "")
            Heartbeat.matchServer(app, s.serverUrl)
            if (failing) {
                app.getSharedPreferences(Heartbeat.PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean("last_heartbeat_failed", true).putString("server_url", s.serverUrl).commit()
                Heartbeat.restore(app)
            }
            if (home) {
                val pkg = KnownApps.all.first().packageName
                shadowOf(app.packageManager).installPackage(
                    PackageInfo().apply { packageName = pkg; applicationInfo = ApplicationInfo().apply { packageName = pkg } },
                )
                Secure.putString(
                    app.contentResolver, "enabled_notification_listeners",
                    ComponentName(app, AppNotificationListener::class.java).flattenToString(),
                )
            }
            val vm = MainViewModel(app)
            if (home) vm.refreshStatuses()
            rotation.setContent { CashPilotTheme(darkTheme = true) { BoardApp(vm) } }
            body(fake)
        } finally {
            fake.stop()
            runBlocking { SettingsStore.update(app) { Settings() } }
            Heartbeat.matchServer(app, "")
        }
    }

    private fun saved() = runBlocking { SettingsStore.settings(app).first() }
    private fun field(label: String) = rule.onNode(hasSetTextAction() and hasText(label))
    private fun shown(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(what: () -> Boolean) = rule.waitUntil(10_000) { ShadowLooper.idleMainLooper(); what() }

    /** Let anything a tap started run, including a report on the IO pool. */
    private fun settle() {
        rule.waitForIdle()
        Thread.sleep(1_000)
        ShadowLooper.idleMainLooper()
        rule.waitForIdle()
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun openSettings() {
        waitFor { rule.onAllNodesWithContentDescription("Settings").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick()
        waitFor { shown("Test connection") }
    }

    /** Onboarding's button sits in a fixed bottom bar; Settings scrolls to it. */
    private fun testConnection(scroll: Boolean = true) {
        val button = rule.onNodeWithText("Test connection")
        if (scroll) button.performScrollTo()
        button.performClick()
    }

    @Test
    fun onboardingSendsNothingUntilConnectAndSend() = withServer(home = false, base = "/fleet", saved = { Settings(installId = installId) }) { fake ->
        // Typed with spaces around it and a slash at the end: the disclosure
        // and the save use the address trimmed, and nothing else changes.
        val address = fake.url + "/"
        rule.onNodeWithText("Get started").performClick()
        rule.onNodeWithText("Continue without them").performClick()
        field("Server address").performTextInput("  $address  ")
        field("API key").performTextInput("fleet-key")
        field(app.getString(R.string.ui_key)).performScrollTo().performTextInput(fake.pin)
        // Longer than the old 500 ms debounce that used to save and send as you typed.
        rule.mainClock.advanceTimeBy(2_000)
        settle()
        assertEquals(0, fake.bearers.size)
        assertEquals("", saved().serverUrl)

        testConnection(scroll = false)
        rule.onNodeWithText("Before the first report").assertExists()
        // The address as typed and trimmed: port and path included, not only the host.
        rule.onNodeWithText(app.getString(R.string.report_lead, address)).assertExists()
        rule.onNodeWithText("Not now").performClick()
        settle()
        assertEquals(0, fake.bearers.size)
        assertEquals("", saved().serverUrl)
        assertEquals("", saved().apiKey)

        testConnection(scroll = false)
        rule.onNodeWithText("Before the first report").assertExists()
        back()
        settle()
        assertFalse(shown("Before the first report"))
        assertEquals(0, fake.bearers.size)
        assertEquals("", saved().serverUrl)

        testConnection(scroll = false)
        rule.onNodeWithText("Connect and send").performClick()
        waitFor { fake.bearers.size == 1 }
        settle()
        assertEquals(listOf("Bearer fleet-key"), fake.bearers.toList())
        assertEquals(address, saved().serverUrl)
        assertEquals("fleet-key", saved().apiKey)
        assertFalse(saved().setupCompleted)
    }

    /**
     * The test starts on the disclosure page, so the form comes back with a
     * result that is new: it is read out. The same result shown again, after a
     * rotation or on return to the page, is not.
     */
    @Test
    fun theFirstReportsResultIsSaidOnce() {
        val accessibility = app.getSystemService(AccessibilityManager::class.java)
        shadowOf(accessibility).setEnabled(true)
        fun said(title: Int) = shadowOf(accessibility).sentAccessibilityEvents
            .count { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT && it.text.joinToString().startsWith(app.getString(title)) }
        withServer(saved = { Settings(serverUrl = it, setupCompleted = true, installId = installId) }) {
            openSettings()
            field("API key").performTextInput("fleet-key")
            testConnection()
            rule.onNodeWithText("Connect and send").performClick()
            waitFor { shown("Connected") }
            settle()
            assertEquals(1, said(R.string.pair_ok_title))
            rule.onNodeWithText(app.getString(R.string.pair_ok_title)).assertIsDisplayed()

            rotation.emulateSavedInstanceStateRestore()
            settle()
            rule.onNodeWithText(app.getString(R.string.pair_ok_title)).assertExists()
            assertEquals("said again after a rotation", 1, said(R.string.pair_ok_title))

            back()
            openSettings()
            settle()
            rule.onNodeWithText(app.getString(R.string.pair_ok_title)).assertExists()
            assertEquals("said again on return", 1, said(R.string.pair_ok_title))
        }
    }

    @Test
    fun cleartextDraftIsRefusedWithoutSavingOrOfferingToSend() = withServer(
        saved = { Settings(serverUrl = it, apiKey = "saved-key", setupCompleted = true, installId = installId) },
    ) { fake ->
        val before = saved()
        openSettings()
        field("Server address").performTextReplacement(fake.url.replace("https://", "http://"))
        testConnection()
        waitFor { shown("This address needs https://") }
        assertFalse(shown("Before the first report"))
        assertEquals(before, saved())
        assertTrue(fake.bearers.isEmpty())
    }

    @Test
    fun aNewKeyForAReportingServerGoesStraightToTheTest() = withServer(
        saved = { Settings(serverUrl = it, apiKey = "old-key", setupCompleted = true, installId = installId) },
    ) { fake ->
        openSettings()
        field("API key").performTextReplacement("new-key")
        settle()
        assertEquals(0, fake.bearers.size)
        assertEquals("old-key", saved().apiKey)

        testConnection()
        waitFor { fake.bearers.size == 1 }
        assertFalse(shown("Before the first report"))
        settle()
        assertEquals(listOf("Bearer new-key"), fake.bearers.toList())
        assertEquals("new-key", saved().apiKey)
    }

    @Test
    fun aSavedAddressWithNoKeyGetsTheDisclosure() = withServer(
        // Version 1.1.0 saved the address as it was typed, with no key yet.
        saved = { Settings(serverUrl = it, setupCompleted = true, installId = installId) },
    ) { fake ->
        openSettings()
        field("API key").performTextInput("fleet-key")
        testConnection()
        settle()
        rule.onNodeWithText("Before the first report").assertExists()
        assertEquals(0, fake.bearers.size)
        assertEquals("", saved().apiKey)

        rule.onNodeWithText("Not now").performClick()
        settle()
        assertEquals(0, fake.bearers.size)

        testConnection()
        rule.onNodeWithText("Connect and send").performClick()
        waitFor { fake.bearers.size == 1 }
        settle()
        assertEquals(listOf("Bearer fleet-key"), fake.bearers.toList())
        assertEquals("fleet-key", saved().apiKey)
    }

    @Test
    fun clearingTheAddressAndTestingStopsReports() = withServer(
        saved = { Settings(serverUrl = it, apiKey = "fleet", workerKey = "own-key", setupCompleted = true, installId = installId) },
    ) { fake ->
        openSettings()
        field("Server address").performTextReplacement("")
        settle()
        // Clearing alone saves nothing: reports still go to the saved server.
        assertEquals(fake.url, saved().serverUrl)

        testConnection()
        waitFor { saved().serverUrl.isEmpty() }
        settle()
        assertFalse(shown("Before the first report"))
        assertEquals(0, fake.bearers.size)
        assertEquals("", saved().serverUrl)
        assertEquals("", saved().workerKey)
    }

    @Test
    fun aTrailingSlashKeepsTheServerAndItsWorkerKey() = withServer(
        saved = { Settings(serverUrl = it, apiKey = "fleet", workerKey = "own-key", setupCompleted = true, installId = installId) },
    ) { fake ->
        openSettings()
        field("Server address").performTextReplacement(fake.url + "/")
        testConnection()
        waitFor { fake.bearers.size == 1 }
        assertFalse(shown("Before the first report"))
        settle()
        assertEquals(listOf("Bearer own-key"), fake.bearers.toList())
        assertEquals("own-key", saved().workerKey)
        assertEquals(fake.url + "/", saved().serverUrl)
    }

    @Test
    fun checkConnectionWithAnUnsavedEditSendsNothingAndKeepsIt() = withServer(
        failing = true,
        saved = { Settings(serverUrl = it, apiKey = "fleet", setupCompleted = true, installId = installId) },
    ) { fake ->
        openSettings()
        field("API key").performTextReplacement("draft-key")
        back()
        waitFor { shown("Check connection") }
        rule.onNodeWithText("Check connection").performScrollTo().performClick()
        waitFor { shown("Test connection") }
        settle()
        assertEquals(0, fake.bearers.size)
        assertEquals("fleet", saved().apiKey)
        // The draft is still in the field: Test connection would send it.
        testConnection()
        waitFor { fake.bearers.size == 1 }
        assertEquals(listOf("Bearer draft-key"), fake.bearers.toList())
    }

    @Test
    fun checkConnectionWithNoEditSendsOneReportAndWritesNothing() = withServer(
        failing = true,
        // A key saved by version 1.1.0 with a space at the end, as it was typed.
        saved = { Settings(serverUrl = it, apiKey = "fleet ", setupCompleted = true, installId = installId) },
    ) { fake ->
        waitFor { saved().apiKey == "fleet " }
        val before = saved()
        waitFor { shown("Check connection") }
        rule.onNodeWithText("Check connection").performScrollTo().performClick()
        waitFor { fake.bearers.size == 1 }
        waitFor { shown("Connected") }
        settle()
        assertEquals(1, fake.bearers.size)
        assertEquals(before, saved())
    }

    /** Test connection on a saved server, then the Connected notice must quote the name the report carried. */
    private fun connectedQuotesTheSentName(fake: Fake) {
        openSettings()
        testConnection()
        waitFor { fake.names.size == 1 }
        waitFor { shown("Connected") }
        settle()
        val sent = fake.names.single()!!
        rule.onNodeWithText(app.getString(R.string.pair_ok_body, sent)).assertExists()
    }

    @Test
    fun connectedNamesThePhoneAsTheReportDid() = withServer(
        saved = { Settings(serverUrl = it, apiKey = "fleet", setupCompleted = true, installId = installId) },
    ) { fake ->
        connectedQuotesTheSentName(fake)
        assertTrue(fake.names.single()!!.endsWith("(${installId.take(8)})"))
    }

    @Test
    fun connectedAfterAMoveNamesThePhoneAsTheReportDid() {
        // A phone updated from 1.1.0 reports under its old name, and this server
        // moves the worker to the install id. The phone then forgets the old
        // name before Connected shows, but Fleet lists the name that report
        // carried until the next one, so that is the name to quote.
        val oldName = "samsung SM-A515F (0f1e2d3c)"
        withServer(
            reply = """{"status":"ok","worker_id":1,"client_id":"$installId"}""",
            saved = { Settings(serverUrl = it, apiKey = "fleet", setupCompleted = true, installId = installId, legacyName = oldName, legacyServer = it) },
        ) { fake ->
            connectedQuotesTheSentName(fake)
            assertEquals(oldName, fake.names.single())
            assertEquals("", saved().legacyName)
            // The next report, here the one the worker sends when the app is
            // opened again, carries the install id name, and the server stores
            // it. Connected, still on screen, must follow it.
            assertEquals(Heartbeat.Outcome.SENT, runBlocking { Heartbeat.sendOnce(app) })
            assertEquals(2, fake.names.size)
            val next = fake.names.last()!!
            assertTrue(next.endsWith("(${installId.take(8)})"))
            waitFor { shown(app.getString(R.string.pair_ok_body, next)) }
            assertFalse(shown(app.getString(R.string.pair_ok_body, oldName)))
        }
    }

    @Test
    fun onlyAServerThatGetsNoReportsYetNeedsTheDisclosure() {
        val reporting = Settings(serverUrl = "https://a.example/Fleet", apiKey = "fleet")
        assertTrue(needsReportDisclosure("https://a.example", Settings()))
        assertTrue(needsReportDisclosure("https://b.example", reporting))
        // Version 1.1.0 saved the address as typed: saved, but no report ever went.
        assertTrue(needsReportDisclosure("https://a.example/Fleet", Settings(serverUrl = "https://a.example/Fleet")))
        // A path that differs in case is another server.
        assertTrue(needsReportDisclosure("https://a.example/fleet", reporting))
        // The same server written another way, or with a new key: no disclosure.
        assertFalse(needsReportDisclosure(" https://a.example/Fleet ", reporting))
        assertFalse(needsReportDisclosure("https://A.EXAMPLE/Fleet/", reporting))
        assertFalse(needsReportDisclosure("https://a.example/Fleet", reporting.copy(apiKey = "", workerKey = "own")))
        assertFalse(needsReportDisclosure("", reporting))
        assertFalse(needsReportDisclosure("http://192.168.1.10:8080", reporting))
    }

    @Test
    fun onlyAnEditedFieldIsADraft() {
        val s = Settings(serverUrl = "https://a.example", apiKey = "fleet ")
        assertFalse(hasDraft("https://a.example", true, "fleet ", true, s))
        assertFalse(hasDraft("https://a.example ", true, "fleet", true, s))
        // A field not yet filled from storage holds no edit.
        assertFalse(hasDraft("", false, "", false, s))
        assertTrue(hasDraft("https://b.example", true, "fleet", true, s))
        assertTrue(hasDraft("https://a.example", true, "other", true, s))
        assertTrue(hasDraft("", true, "fleet", true, s))
    }
}
