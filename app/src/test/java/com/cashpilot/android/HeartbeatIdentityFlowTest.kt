package com.cashpilot.android

import android.provider.Settings.Secure
import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.Heartbeat
import com.cashpilot.android.ui.board.AndroidStrings
import com.cashpilot.android.ui.board.Tone
import com.cashpilot.android.ui.board.pairMessage
import com.cashpilot.android.ui.board.pairResultOf
import com.cashpilot.android.util.SettingsStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

/**
 * The install id through the real send path: real settings storage, the real
 * HTTP client, and local servers that answer like CashPilotClub and check the key.
 * One test, so one DataStore lives in the process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeartbeatIdentityFlowTest {
    private val androidId = "a1b2c3d4e5f60718"

    /**
     * A local CashPilotClub that accepts the fleet [key] and any worker key it
     * issued, and records each body, its bearer and whether it was accepted.
     */
    private class Fake(val key: String, val reply: String) {
        val bodies = mutableListOf<JsonObject>()
        val accepted = mutableListOf<Boolean>()
        val bearers = mutableListOf<String?>()
        /** Runs while a heartbeat is being answered, before the reply goes. */
        @Volatile var onRequest: () -> Unit = {}
        private val issued = Json.parseToJsonElement(reply).jsonObject["worker_key"]?.jsonPrimitive?.content
        private val identity = testFleetIdentity()
        val pin = identity.pin
        private val server = testFleetServer(identity).apply {
            createContext("/api/workers/heartbeat") { ex ->
                bodies += Json.parseToJsonElement(ex.requestBody.readBytes().decodeToString()).jsonObject
                val bearer = ex.requestHeaders.getFirst("Authorization")
                bearers += bearer
                val ok = bearer == "Bearer $key" || (issued != null && bearer == "Bearer $issued")
                accepted += ok
                onRequest()
                val bytes = (if (ok) reply else """{"detail":"no"}""").toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(if (ok) 200 else 401, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }
            start()
        }
        val url = "https://127.0.0.1:${server.address.port}"
        fun stop() = server.stop(0)
    }

    private fun JsonObject.str(key: String) = this[key]?.jsonPrimitive?.content

    @Test
    fun `a first pairing sends the install id, and an updated phone keeps its name for its own server only`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        Secure.putString(app.contentResolver, Secure.ANDROID_ID, androidId)
        val prefix = androidId.take(8)
        suspend fun stored() = SettingsStore.settings(app).first()
        suspend fun start(s: Settings) {
            // Settle the app's startup snapshot first, so it can never take the
            // server written here for one the phone already reported to.
            Heartbeat.awaitStartupRead()
            SettingsStore.update(app) { s }
            Heartbeat.matchServer(app, s.serverUrl)
        }

        val fakes = mutableListOf<Fake>()
        fun fake(key: String, reply: String) = Fake(key, reply).also { fakes += it }
        try {
            // 1. A fresh install pairs: its details are saved just before the
            // first report. No report carries the Android ID, and the second
            // report, sent with the worker key the server issued, is accepted.
            val fresh = fake("fleet", """{"status":"ok","worker_id":1,"worker_key":"own1"}""")
            start(Settings(serverUrl = fresh.url, apiKey = "fleet", uiKey = fresh.pin))
            assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
            val id = stored().installId
            assertEquals(id, fresh.bodies.single().str("client_id"))
            assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
            assertEquals(listOf("Bearer fleet", "Bearer own1"), fresh.bearers)
            assertEquals(listOf(true, true), fresh.accepted)
            assertEquals(id, fresh.bodies.last().str("client_id"))
            assertFalse(fresh.bodies.first().str("name")!!.contains(prefix))
            assertEquals("", stored().legacyName)

            // 2. A phone that reported before the update, here from before
            // per-worker keys: the first process start after the update finds
            // its server set, and that server keeps getting the name it knows.
            val a = fake("fleet", """{"status":"ok","worker_id":2}""")
            start(Settings(serverUrl = a.url, apiKey = "fleet", uiKey = a.pin))
            Heartbeat.prepareIdentity(app)
            assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
            assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
            val oldName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} ($prefix)"
            for (body in a.bodies) {
                assertEquals(oldName, body.str("name"))
                assertFalse("client_id" in body)
            }

            // 3. Another server never gets that name, only the install id.
            val b = fake("fleet", """{"status":"ok","worker_id":3,"worker_key":"own3"}""")
            SettingsStore.update(app) { it.withServerUrl(b.url).withUiKey(b.pin) }
            Heartbeat.matchServer(app, b.url)
            assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
            val toB = b.bodies.single()
            assertEquals(stored().installId, toB.str("client_id"))
            assertFalse(toB.str("name")!!.contains(prefix))
        } finally {
            fakes.forEach { it.stop() }
            // Heartbeat is a process-wide object that other test classes share
            // in this sandbox: leave it with no server and no failed report.
            start(Settings())
        }
    }

    @Test
    fun `a previously saved LAN HTTP address stops reporting after the update`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val requests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/workers/heartbeat") { ex ->
            requests.incrementAndGet()
            ex.sendResponseHeaders(204, -1)
            ex.close()
        }
        server.start()
        try {
            Heartbeat.awaitStartupRead()
            val url = "http://127.0.0.1:${server.address.port}"
            SettingsStore.update(app) { Settings(serverUrl = url, apiKey = "fleet", workerKey = "issued") }
            Heartbeat.matchServer(app, url)

            assertEquals(Heartbeat.Outcome.URL_REFUSED, Heartbeat.sendOnce(app))
            assertEquals(0, requests.get())
            val saved = SettingsStore.settings(app).first()
            assertEquals(url, saved.serverUrl)
            assertEquals("issued", saved.workerKey)
        } finally {
            server.stop(0)
            SettingsStore.update(app) { Settings() }
            Heartbeat.matchServer(app, "")
        }
    }

    @Test
    fun `a malformed server key shows the format hint before sending a report`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val server = Fake("fleet", """{"status":"ok","worker_id":1}""")
        try {
            Heartbeat.awaitStartupRead()
            val url = server.url
            SettingsStore.update(app) { Settings(serverUrl = url, apiKey = "fleet", uiKey = "bad-key") }

            val outcome = Heartbeat.sendOnce(app)
            val notice = pairMessage(AndroidStrings(app.resources), pairResultOf(outcome), "127.0.0.1", "Phone")
            assertEquals(app.getString(R.string.ui_key_invalid), notice?.body)
            assertEquals(Tone.BAD, notice?.tone)
            assertTrue(server.bodies.isEmpty())
        } finally {
            server.stop()
            SettingsStore.update(app) { Settings() }
            Heartbeat.matchServer(app, "")
        }
    }

    @Test
    fun `a failed identity write marks the last report as failed`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val server = Fake("fleet", """{"status":"ok","worker_id":4}""")
        val saved = Heartbeat.identityWriter
        try {
            SettingsStore.update(app) { Settings(serverUrl = server.url, apiKey = "fleet", uiKey = server.pin) }
            Heartbeat.matchServer(app, server.url)
            assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
            assertFalse(Heartbeat.lastHeartbeatFailed.value)

            Heartbeat.identityWriter = { throw java.io.IOException("disk full") }
            assertEquals(Heartbeat.Outcome.SAVE_FAILED, Heartbeat.sendOnce(app))
            assertTrue(Heartbeat.lastHeartbeatFailed.value)
            // A new process shows it too.
            Heartbeat.restore(app)
            assertTrue(Heartbeat.lastHeartbeatFailed.value)
            assertEquals(1, server.bodies.size)
        } finally {
            Heartbeat.identityWriter = saved
            server.stop()
            SettingsStore.update(app) { Settings() }
            Heartbeat.matchServer(app, "")
        }
    }

    @Test
    fun `a report already out when the same server is saved with a trailing slash is still recorded`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val server = Fake("fleet", """{"status":"ok","worker_id":6}""")
        try {
            SettingsStore.update(app) { Settings(serverUrl = server.url, apiKey = "fleet", uiKey = server.pin) }
            Heartbeat.matchServer(app, server.url, server.pin)
            assertEquals(0L, Heartbeat.lastHeartbeat.value)
            // The owner saves the same server another way while the report is out.
            server.onRequest = { Heartbeat.matchServer(app, server.url + "/", server.pin) }
            assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
            assertTrue("the accepted report was dropped", Heartbeat.lastHeartbeat.value > 0)
            assertEquals(server.bodies.single().str("name"), Heartbeat.reportedName.value)
            // A new process shows the name with that server.
            Heartbeat.restore(app)
            assertEquals(server.bodies.single().str("name"), Heartbeat.reportedName.value)
        } finally {
            server.stop()
            SettingsStore.update(app) { Settings() }
            Heartbeat.matchServer(app, "")
        }
    }

    @Test
    fun `a server that moves the worker to the install id leaves no copy of the old name`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val id = "0123456789abcdef0123456789abcdef"
        val oldName = "samsung SM-A515F (a1b2c3d4)"
        val server = Fake("fleet", """{"status":"ok","worker_id":7,"client_id":"$id"}""")
        try {
            SettingsStore.update(app) {
                Settings(serverUrl = server.url, apiKey = "fleet", uiKey = server.pin, installId = id, legacyName = oldName, legacyServer = server.url)
            }
            Heartbeat.matchServer(app, server.url, server.pin)
            assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
            assertEquals(oldName, server.bodies.single().str("name"))
            assertEquals(id, server.bodies.single().str("new_client_id"))
            // The move is confirmed: the settings forget the old name, and no
            // durable copy of it stays on disk or survives a restart, while the
            // live session can still quote what Fleet currently shows.
            assertEquals("", SettingsStore.settings(app).first().legacyName)
            assertEquals(oldName, Heartbeat.reportedName.value)
            val prefs = app.getSharedPreferences(Heartbeat.PREFS, android.content.Context.MODE_PRIVATE)
            assertFalse("the old name stayed on disk", prefs.all.values.any { it.toString().contains("a1b2c3d4") })
            Heartbeat.restore(app)
            assertEquals(null, Heartbeat.reportedName.value)
        } finally {
            server.stop()
            SettingsStore.update(app) { Settings() }
            Heartbeat.matchServer(app, "")
        }
    }

    @Test
    fun `the saved UI key typed in upper case keeps the last report`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val server = Fake("fleet", """{"status":"ok","worker_id":5}""")
        try {
            SettingsStore.update(app) { Settings(serverUrl = server.url, apiKey = "fleet", uiKey = server.pin) }
            Heartbeat.matchServer(app, server.url, server.pin)
            assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
            val sentAt = Heartbeat.lastHeartbeat.value
            assertTrue(sentAt > 0)

            Heartbeat.matchServer(app, server.url, server.pin.uppercase())
            assertEquals(sentAt, Heartbeat.lastHeartbeat.value)

            // A different key is a new identity and drops it.
            Heartbeat.matchServer(app, server.url, "0".repeat(server.pin.length))
            assertEquals(0L, Heartbeat.lastHeartbeat.value)
        } finally {
            server.stop()
            SettingsStore.update(app) { Settings() }
            Heartbeat.matchServer(app, "")
        }
    }

    @Test
    fun `a failed identity write before any report still marks the report as failed`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val saved = Heartbeat.identityWriter
        try {
            // A restored state with no report yet: nothing is tied to a server.
            Heartbeat.matchServer(app, "")
            SettingsStore.update(app) { Settings(serverUrl = "https://127.0.0.1:9", apiKey = "fleet") }
            Heartbeat.identityWriter = { throw java.io.IOException("disk full") }
            assertEquals(Heartbeat.Outcome.SAVE_FAILED, Heartbeat.sendOnce(app))
            assertTrue(Heartbeat.lastHeartbeatFailed.value)
            Heartbeat.restore(app)
            assertTrue(Heartbeat.lastHeartbeatFailed.value)
        } finally {
            Heartbeat.identityWriter = saved
            SettingsStore.update(app) { Settings() }
            Heartbeat.matchServer(app, "")
        }
    }

    @Test
    fun `a connection test waits for the startup read before it saves`() {
        val app = RuntimeEnvironment.getApplication()
        val hold = Heartbeat.holdStartupRead()
        try {
            runBlocking { SettingsStore.update(app) { Settings() } }
            val vm = com.cashpilot.android.ui.MainViewModel(app)
            vm.testConnection("https://127.0.0.1:9", "fleet")
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
            Thread.sleep(300)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertEquals("", runBlocking { SettingsStore.settings(app).first().serverUrl })

            hold.complete("")
            val deadline = System.currentTimeMillis() + 5_000
            while (runBlocking { SettingsStore.settings(app).first().serverUrl }.isEmpty() && System.currentTimeMillis() < deadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(50)
            }
            assertEquals("https://127.0.0.1:9", runBlocking { SettingsStore.settings(app).first().serverUrl })
        } finally {
            hold.complete("")
            runBlocking { SettingsStore.update(app) { Settings() } }
            Heartbeat.matchServer(app, "")
        }
    }

    @Test
    fun `a startup read slower than the wait can no longer mark the saved server as known`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        Secure.putString(app.contentResolver, Secure.ANDROID_ID, androidId)
        val hold = Heartbeat.holdStartupRead()
        val wait = Heartbeat.startupReadWaitMs
        try {
            Heartbeat.startupReadWaitMs = 100
            SettingsStore.update(app) { Settings() }
            // A fresh install pairs while the startup read is still out.
            Heartbeat.awaitStartupRead()
            SettingsStore.update(app) { Settings(serverUrl = "https://127.0.0.1:9", apiKey = "fleet") }
            // The read finishes late and sees the server just saved.
            assertFalse(hold.complete("https://127.0.0.1:9"))
            Heartbeat.identityWriter(app)
            val s = SettingsStore.settings(app).first()
            assertEquals("", s.legacyName)
            assertEquals(32, s.installId.length)
        } finally {
            Heartbeat.startupReadWaitMs = wait
            hold.complete("")
            SettingsStore.update(app) { Settings() }
            Heartbeat.matchServer(app, "")
        }
    }
}
