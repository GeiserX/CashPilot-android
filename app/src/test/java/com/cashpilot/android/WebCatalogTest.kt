package com.cashpilot.android

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The catalogue download rides out a short outage, and never hides a long one. */
class WebCatalogTest {

    private class Answer(val status: Int, val retryAfter: String? = null, val drop: Boolean = false)

    private val answers = ArrayDeque<Answer>()
    private var requests = 0
    private val waits = mutableListOf<Long>()

    /** Gives [answers] in order, and the last one again for every request after it. */
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            requests++
            val answer = if (answers.size > 1) answers.removeFirst() else answers.first()
            val body = if (answer.status == 200) zip else ByteArray(0)
            answer.retryAfter?.let { exchange.responseHeaders.add("Retry-After", it) }
            if (!answer.drop) {
                exchange.sendResponseHeaders(answer.status, if (body.isEmpty()) -1 else body.size.toLong())
                exchange.responseBody.write(body)
            }
            exchange.close()
        }
        start()
    }

    private val zip = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            mapOf("services/bandwidth/honeygain.yml" to "name: Honeygain", "services/new_kind/other-app.yml" to "name: Other", "services/_i18n/es.yml" to "x", "README.md" to "x").forEach { (name, text) ->
                zip.putNextEntry(ZipEntry("CashPilot-main/$name"))
                zip.write(text.toByteArray())
            }
        }
    }.toByteArray()

    private fun read(vararg given: Answer): Map<String, String> {
        answers.addAll(given)
        return WebCatalog("http://127.0.0.1:${server.address.port}/main.zip") { waits += it }.read()
    }

    private fun failure(vararg given: Answer): String =
        assertThrows(AssertionError::class.java) { read(*given) }.message!!.also { assertTrue("Could not read http://" in it && "not drift" in it, it) }

    @Test
    fun `every service folder is read, and the translations are not`() {
        assertEquals(setOf("honeygain", "other-app"), read(Answer(200)).keys)
    }

    @AfterEach
    fun stop() = server.stop(0)

    @Test
    fun `an outage that ends within the tries passes`() {
        assertEquals("name: Honeygain", read(Answer(503), Answer(429), Answer(500), Answer(200))["honeygain"])
        assertEquals(4, requests)
        assertEquals(listOf(5L, 15L, 30L), waits)
    }

    @Test
    fun `an outage that does not end fails`() {
        failure(Answer(503))
        assertEquals(4, requests)
        assertTrue(waits.sum() <= 60, "$waits")
    }

    @Test
    fun `a connection that always drops fails`() {
        failure(Answer(0, drop = true))
        assertEquals(50, waits.sum())
    }

    @Test
    fun `a moved file fails at once`() {
        failure(Answer(404))
        assertEquals(1, requests)
        assertEquals(emptyList<Long>(), waits)
    }

    @Test
    fun `Retry-After makes the wait longer`() {
        read(Answer(503, retryAfter = "20"), Answer(200))
        assertEquals(listOf(20L), waits)
    }

    @Test
    fun `a Retry-After past the limit ends the tries`() {
        failure(Answer(429, retryAfter = "3600"))
        assertEquals(1, requests)
        assertEquals(emptyList<Long>(), waits)
    }
}
