package com.cashpilot.android

import com.cashpilot.android.model.HeartbeatJson
import com.cashpilot.android.model.Settings
import com.cashpilot.android.model.WorkerHeartbeat
import com.cashpilot.android.model.WorkerHeartbeatResponse
import com.cashpilot.android.service.Heartbeat
import com.cashpilot.android.service.PhoneIdentity
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/** The phone names itself by a random install id, and keeps the name its server already knows. */
class PhoneIdentityTest {
    private val id = "0123456789abcdef0123456789abcdef"
    private val a = "http://192.168.1.10:8080"
    private val old = "Acme Phone (a1b2c3d4)"
    private val paired = Settings(serverUrl = a, apiKey = "fleet", workerKey = "own")
    private val legacy = paired.copy(installId = id, legacyName = old, legacyServer = a)
    private val noAndroidId: () -> String = { error("the Android ID must not be read") }

    @Test
    fun `a new install id is 32 hex characters and differs each time`() {
        val x = PhoneIdentity.newInstallId()
        assertTrue(Regex("^[0-9a-f]{32}$").matches(x), x)
        assertTrue(x != PhoneIdentity.newInstallId())
    }

    @Test
    fun `a phone set to its server at the update keeps the name that server knows`() {
        val s = PhoneIdentity.migrated(paired, { id }, { old }, startedWith = a)
        assertEquals(id, s.installId)
        assertEquals(old, s.legacyName)
        assertEquals(a, s.legacyServer)
        assertEquals(old, PhoneIdentity.name("Acme Phone", s))
        assertNull(PhoneIdentity.clientId(s))
    }

    @Test
    fun `a phone from before per-worker keys keeps its name too`() {
        val noKey = paired.copy(workerKey = "")
        assertEquals(old, PhoneIdentity.migrated(noKey, { id }, { old }, startedWith = "$a/").legacyName)
    }

    @Test
    fun `a first pairing never reads the Android ID, even with the details already saved`() {
        // A fresh install starts with no server and saves one just before its
        // first report; a phone moved to another server since the start is the same.
        val saved = paired.copy(workerKey = "")
        assertEquals("", PhoneIdentity.migrated(saved, { id }, noAndroidId, startedWith = "").legacyName)
        assertEquals("", PhoneIdentity.migrated(saved, { id }, noAndroidId, startedWith = "http://192.168.1.20:8080").legacyName)
    }

    @Test
    fun `a phone not yet paired never reads the Android ID`() {
        val s = PhoneIdentity.migrated(Settings(), { id }, noAndroidId, startedWith = "")
        assertEquals("", s.legacyName)
        assertEquals("Acme Phone (01234567)", PhoneIdentity.name("Acme Phone", s))
        assertEquals(id, PhoneIdentity.clientId(s))
    }

    @Test
    fun `a phone with an install id is left as it is`() {
        assertEquals(legacy, PhoneIdentity.migrated(legacy, { error("no new id") }, noAndroidId, startedWith = a))
    }

    @Test
    fun `a malformed install id is replaced`() {
        val s = PhoneIdentity.migrated(Settings(installId = "not-an-id"), { id }, noAndroidId, startedWith = "")
        assertEquals(id, s.installId)
    }

    @Test
    fun `only the server that knows the old name is sent it`() {
        val b = legacy.withServerUrl("https://other.example")
        assertEquals("Acme Phone (01234567)", PhoneIdentity.name("Acme Phone", b))
        assertEquals(id, PhoneIdentity.clientId(b))
        val back = b.withServerUrl("HTTP://192.168.1.10:8080/")
        assertEquals(old, PhoneIdentity.name("Acme Phone", back))
        assertNull(PhoneIdentity.clientId(back))
        assertEquals(old, Heartbeat.settingsAfterRejected(legacy, legacy).legacyName)
    }

    @Test
    fun `a path that differs only in case is another server`() {
        val proxied = legacy.copy(serverUrl = "https://proxy.example/FleetA", legacyServer = "https://proxy.example/FleetA")
        assertTrue(PhoneIdentity.legacyActive(proxied.copy(serverUrl = "https://PROXY.example/FleetA/")))
        assertFalse(PhoneIdentity.legacyActive(proxied.copy(serverUrl = "https://proxy.example/fleeta")))
    }

    @Test
    fun `the report carries the old name to its server and the install id everywhere else`() {
        fun wire(s: Settings) = HeartbeatJson.parseToJsonElement(
            HeartbeatJson.encodeToString(
                WorkerHeartbeat.serializer(),
                WorkerHeartbeat(name = PhoneIdentity.name("Acme Phone", s), clientId = PhoneIdentity.clientId(s)),
            ),
        ).jsonObject

        val toA = wire(legacy)
        assertEquals(old, toA["name"]?.jsonPrimitive?.content)
        assertFalse("client_id" in toA, "the server finds this phone by its name")

        val fresh = wire(paired.copy(installId = id))
        assertEquals("Acme Phone (01234567)", fresh["name"]?.jsonPrimitive?.content)
        assertEquals(id, fresh["client_id"]?.jsonPrimitive?.content)
    }

    @Test
    fun `the report to the old name's server asks it to move the worker to the install id`() {
        fun wire(s: Settings) = HeartbeatJson.parseToJsonElement(
            HeartbeatJson.encodeToString(
                WorkerHeartbeat.serializer(),
                WorkerHeartbeat(
                    name = PhoneIdentity.name("Acme Phone", s),
                    clientId = PhoneIdentity.clientId(s),
                    newClientId = PhoneIdentity.moveTo(s),
                ),
            ),
        ).jsonObject

        assertEquals(id, wire(legacy)["new_client_id"]?.jsonPrimitive?.content)
        assertFalse("new_client_id" in wire(paired.copy(installId = id)), "a phone with no old name has nothing to move")
        assertFalse("new_client_id" in wire(legacy.withServerUrl("https://other.example")), "only the old name's server")
    }

    private fun reply(json: String) = HeartbeatJson.decodeFromString(WorkerHeartbeatResponse.serializer(), json)

    @Test
    fun `once the server moved the worker the phone forgets the old name`() {
        val after = Heartbeat.settingsAfterAccepted(legacy, legacy, reply("""{"status":"ok","worker_id":3,"client_id":"$id"}"""))
        assertEquals("", after.legacyName)
        assertEquals("", after.legacyServer)
        assertEquals("Acme Phone (01234567)", PhoneIdentity.name("Acme Phone", after))
        assertEquals(id, PhoneIdentity.clientId(after))
        assertNull(PhoneIdentity.moveTo(after))
        assertEquals(legacy.workerKey, after.workerKey, "the phone keeps its own key: the row kept it")
    }

    @Test
    fun `a server that did not move the worker keeps the old name`() {
        // It answered with the old name: an install id already taken there, or the shared key in use.
        val refused = reply("""{"status":"ok","worker_id":3,"client_id":"$old"}""")
        assertEquals(old, Heartbeat.settingsAfterAccepted(legacy, legacy, refused).legacyName)
        // A server without the move, and the Desktop hub, never send client_id.
        val older = reply("""{"status":"ok","worker_id":3}""")
        assertEquals(old, Heartbeat.settingsAfterAccepted(legacy, legacy, older).legacyName)
    }

    @Test
    fun `a move answered after the settings changed keeps what is stored now`() {
        val moved = reply("""{"status":"ok","worker_id":3,"client_id":"$id"}""")
        val otherServer = legacy.withServerUrl("https://other.example")
        assertEquals(otherServer, Heartbeat.settingsAfterAccepted(otherServer, legacy, moved))
        val newId = legacy.copy(installId = "f".repeat(32))
        assertEquals(newId, PhoneIdentity.afterReply(newId, legacy, id))
    }

    @Test
    fun `a report that did not ask never drops the old name`() {
        val fresh = paired.copy(installId = id)
        assertEquals(fresh, PhoneIdentity.afterReply(fresh, fresh, id))
        assertEquals(legacy, PhoneIdentity.afterReply(legacy, legacy.copy(serverUrl = "https://other.example"), id))
    }

    @Test
    fun `the Android ID is read in one place only`() {
        val readers = File("src/main").walkTopDown()
            .filter { it.extension == "kt" || it.extension == "java" }
            .filter { "ANDROID_ID" in it.readText() }
            .toList()
        assertEquals(listOf("Heartbeat.kt"), readers.map { it.name })
        assertEquals(1, Regex("""\bANDROID_ID\b""").findAll(readers.single().readText()).count())
    }
}
