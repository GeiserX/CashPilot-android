package com.cashpilot.android

import android.provider.Settings.Secure
import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.Heartbeat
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

/**
 * The install id through the real send path: real settings storage, the real
 * HTTP client, and local servers that answer like CashPilot and check the key.
 * One test, so one DataStore lives in the process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeartbeatIdentityFlowTest {
    private val androidId = "a1b2c3d4e5f60718"

    /** A local CashPilot that accepts only [key] and records each body. */
    private class Fake(val key: String, val reply: String) {
        val bodies = mutableListOf<JsonObject>()
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/workers/heartbeat") { ex ->
                bodies += Json.parseToJsonElement(ex.requestBody.readBytes().decodeToString()).jsonObject
                val ok = ex.requestHeaders.getFirst("Authorization") == "Bearer $key"
                val bytes = (if (ok) reply else """{"detail":"no"}""").toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(if (ok) 200 else 401, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }
            start()
        }
        val url = "http://127.0.0.1:${server.address.port}"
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
            SettingsStore.update(app) { s }
            Heartbeat.matchServer(app, s.serverUrl)
        }

        // 1. A fresh install pairs: its details are saved just before the first
        // report. No report carries the Android ID.
        val fresh = Fake("fleet", """{"status":"ok","worker_id":1,"worker_key":"own1"}""")
        start(Settings(serverUrl = fresh.url, apiKey = "fleet"))
        assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
        val id = stored().installId
        assertEquals(id, fresh.bodies.single().str("client_id"))
        Heartbeat.sendOnce(app)
        assertEquals(id, fresh.bodies.last().str("client_id"))
        assertFalse(fresh.bodies.first().str("name")!!.contains(prefix))
        assertEquals("", stored().legacyName)
        fresh.stop()

        // 2. A phone that reported before the update, here from before
        // per-worker keys: the first process start after the update finds its
        // server set, and that server keeps getting the name it knows.
        val a = Fake("fleet", """{"status":"ok","worker_id":2}""")
        start(Settings(serverUrl = a.url, apiKey = "fleet"))
        Heartbeat.prepareIdentity(app)
        assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
        assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
        val oldName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} ($prefix)"
        for (body in a.bodies) {
            assertEquals(oldName, body.str("name"))
            assertFalse("client_id" in body)
        }

        // 3. Another server never gets that name, only the install id.
        val b = Fake("fleet", """{"status":"ok","worker_id":3,"worker_key":"own3"}""")
        SettingsStore.update(app) { it.withServerUrl(b.url) }
        Heartbeat.matchServer(app, b.url)
        assertEquals(Heartbeat.Outcome.SENT, Heartbeat.sendOnce(app))
        val toB = b.bodies.single()
        assertEquals(stored().installId, toB.str("client_id"))
        assertFalse(toB.str("name")!!.contains(prefix))
        a.stop()
        b.stop()
        // Heartbeat is a process-wide object that other test classes share in
        // this sandbox: leave it with no server and no failed report.
        start(Settings())
    }
}
