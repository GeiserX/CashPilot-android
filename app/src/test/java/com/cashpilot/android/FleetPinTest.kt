package com.cashpilot.android

import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.Heartbeat
import com.cashpilot.android.ui.board.UiKeyIssue
import com.cashpilot.android.ui.board.hasDraft
import com.cashpilot.android.ui.board.uiKeyIssue
import com.cashpilot.android.util.FleetPin
import com.cashpilot.android.util.newServerHttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * The phone's pin on the server's fleet identity (docs/fleet-transport.md in
 * the server repository, sections 3.2, 4 and 5).
 */
class FleetPinTest {

    private fun der(chain: List<X509Certificate>) = chain.map { it.encoded }

    private fun resource(name: String) = checkNotNull(javaClass.getResourceAsStream("/fleet/$name")) { "missing fixture $name" }

    // ---- 3.2 The endpoint id ----

    @Test
    fun `an endpoint id is exactly 64 hex characters, trimmed and lowercased`() {
        val id = "5a2fe1db0c4e7304ea22ec6fa22b1b4b9ed2c1f0a3b4c5d6e7f8091a2b3cb223"
        val bytes = checkNotNull(FleetPin.parseEndpointId(id))
        assertEquals(32, bytes.size)
        assertEquals(0x5a.toByte(), bytes[0])
        assertEquals(0x23.toByte(), bytes[31])
        assertArrayEquals(bytes, FleetPin.parseEndpointId("  ${id.uppercase()}\n"))
        for (bad in listOf("", id.take(10), id.dropLast(1), id + "0", id.replaceFirst('5', 'g'), "CASHPILOT_UI_KEY=$id", id.chunked(8).joinToString(" "))) {
            assertNull(FleetPin.parseEndpointId(bad), bad)
        }
    }

    // ---- 5.2 Verifying by pin ----

    @Test
    fun `the chain the server's own code makes passes the pin`() {
        // server_chain.pem is what CashPilotClub's app/fleet_tls.py (ensure_leaf)
        // wrote, unchanged: [leaf, identity certificate]. Public certificates
        // only; no key is committed.
        val chain = CertificateFactory.getInstance("X.509").generateCertificates(resource("server_chain.pem")).map { it.encoded }
        val pin = FleetPin.parseEndpointId(resource("server_endpoint_id.txt").bufferedReader().readText())!!
        assertEquals(2, chain.size)
        FleetPin.verifyChain(chain, pin)
        // The same chain against any other pin, or in the wrong order, is refused.
        assertThrows(FleetPin.PinMismatch::class.java) { FleetPin.verifyChain(chain, raw(ed25519())) }
        assertThrows(FleetPin.PinMismatch::class.java) { FleetPin.verifyChain(chain.reversed(), pin) }
    }

    @Test
    fun `a chain is accepted only when all five checks hold`() {
        val s = testFleetIdentity()
        val pin = raw(s.id)
        FleetPin.verifyChain(der(s.chain), pin)

        fun refused(chain: List<ByteArray>, why: String) {
            val e = assertThrows(FleetPin.PinMismatch::class.java) { FleetPin.verifyChain(chain, pin) }
            assertTrue(e.message!!.contains(why), "${e.message} should say $why")
        }
        // 1. Exactly two certificates.
        refused(der(s.chain.take(1)), "want 2 certificates, got 1")
        refused(der(s.chain + s.chain[1]), "want 2 certificates, got 3")
        // 2. The second certificate is the pinned Ed25519 key.
        val other = testFleetIdentity()
        refused(der(other.chain), "is not the pinned server")
        refused(der(listOf(s.chain[0], s.chain[0])), "identity certificate key is not Ed25519")
        // 3. The identity certificate's self-signature verifies.
        refused(der(listOf(s.chain[0], identityCert(s.id, signer = ed25519()))), "self-signature does not verify")
        // 4. The leaf is signed by the pinned key: a leaf signed by another key, under our identity certificate.
        refused(der(listOf(leafCert(s.id, ec(), signer = ed25519()), s.chain[1])), "leaf is not signed by the pinned identity")
        // 5. The leaf's key is P-256.
        refused(der(listOf(leafCert(s.id, ec("secp384r1")), s.chain[1])), "leaf key is not P-256")
        // Something that is not a certificate.
        refused(listOf(byteArrayOf(1, 2, 3), s.chain[1].encoded), "does not parse")
    }

    // ---- 5.1 The channel, end to end ----

    /** A TLS server like the UI's fleet port: [versions], chain [leaf, identity], no client certificate. */
    private fun <T> fleetPort(s: TestFleetIdentity, versions: Array<String> = arrayOf("TLSv1.3"), block: (String) -> T): T {
        val http = testFleetServer(s, versions)
        http.createContext("/api/workers/heartbeat") { ex ->
            val body = """{"status":"ok","worker_id":7}""".toByteArray()
            ex.responseHeaders.set("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        http.start()
        try {
            return block("https://127.0.0.1:${http.address.port}/api/workers/heartbeat")
        } finally {
            http.stop(0)
        }
    }

    private fun post(url: String, pin: ByteArray?): Pair<HttpStatusCode, String> = runBlocking {
        val client = newServerHttpClient(pin)
        try {
            val r = client.post(url) { setBody("{}") }
            r.status to r.bodyAsText()
        } finally {
            client.close()
        }
    }

    @Test
    fun `a pinned phone reports to the fleet port over TLS 1_3, with no CA and no host name`() {
        val s = testFleetIdentity()
        fleetPort(s) { url ->
            // The leaf names the endpoint id, not 127.0.0.1, and no CA signed it:
            // the pin alone lets this through.
            val (status, body) = post(url, raw(s.id))
            assertEquals(HttpStatusCode.OK, status)
            assertTrue(body.contains("\"worker_id\":7"))
        }
    }

    @Test
    fun `without the pin the same server is refused, because no CA vouches for it`() {
        val s = testFleetIdentity()
        fleetPort(s) { url ->
            val failure = runCatching { post(url, null) }.exceptionOrNull()
            assertInstanceOf(IOException::class.java, failure)
            assertFalse(Heartbeat.pinRefused(failure!!))
        }
    }

    @Test
    fun `a server holding another key is refused, and the failure says the pin did not match`() {
        val s = testFleetIdentity()
        fleetPort(s) { url ->
            val failure = runCatching { post(url, raw(ed25519())) }.exceptionOrNull()
            assertNotNull(failure)
            assertTrue(Heartbeat.pinRefused(failure!!), "a pin mismatch must be told apart from no answer: $failure")
        }
    }

    @Test
    fun `a server offering only TLS 1_2 is refused`() {
        val s = testFleetIdentity()
        fleetPort(s, versions = arrayOf("TLSv1.2")) { url ->
            val failure = runCatching { post(url, raw(s.id)) }.exceptionOrNull()
            assertInstanceOf(IOException::class.java, failure)
        }
    }

    // ---- Settings and the form ----

    private val id = "5a2fe1db0c4e7304ea22ec6fa22b1b4b9ed2c1f0a3b4c5d6e7f8091a2b3cb223"

    @Test
    fun `a report uses the pin only with a valid key`() {
        val https = Settings(serverUrl = "https://192.168.1.10:8443", apiKey = "k")
        assertEquals(Heartbeat.Pin.None, Heartbeat.pinFor(https))
        val pin = Heartbeat.pinFor(https.copy(uiKey = id))
        assertInstanceOf(Heartbeat.Pin.Key::class.java, pin)
        assertArrayEquals(FleetPin.parseEndpointId(id), (pin as Heartbeat.Pin.Key).bytes)
        assertEquals(Heartbeat.Pin.Invalid, Heartbeat.pinFor(https.copy(uiKey = id.take(10))))
    }

    @Test
    fun `a new server key drops the key the old server issued`() {
        val s = Settings(serverUrl = "https://a.example:8443", apiKey = "shared", workerKey = "issued", uiKey = id)
        assertEquals("issued", s.withUiKey(" ${id.uppercase()} ").workerKey)
        assertEquals(id, s.withUiKey(" ${id.uppercase()} ").uiKey)
        val other = "ab".repeat(32)
        assertEquals("", s.withUiKey(other).workerKey)
        assertEquals("", s.withUiKey("").workerKey)
    }

    @Test
    fun `the server key field says what is wrong`() {
        assertNull(uiKeyIssue("https://a.example:8443", ""))
        assertNull(uiKeyIssue("https://a.example:8443", id))
        assertNull(uiKeyIssue("", id))
        assertEquals(UiKeyIssue.INVALID, uiKeyIssue("https://a.example:8443", "5a2fe1db0c"))
        assertEquals(UiKeyIssue.NEEDS_HTTPS, uiKeyIssue("http://192.168.1.10:8080", id))
    }

    @Test
    fun `an edited server key is a draft, the same key in capitals is not`() {
        val saved = Settings(serverUrl = "https://a.example", apiKey = "fleet", uiKey = id)
        assertFalse(hasDraft("https://a.example", true, "fleet", true, saved, id.uppercase(), true))
        assertTrue(hasDraft("https://a.example", true, "fleet", true, saved, "", true))
        assertFalse(hasDraft("https://a.example", true, "fleet", true, saved, "", false))
    }
}
