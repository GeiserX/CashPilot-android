package com.cashpilot.android

import com.cashpilot.android.util.newServerHttpClient
import com.sun.net.httpserver.HttpServer
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class ServerHttpClientTest {
    @Test
    fun `app sources construct HTTP clients only in the policy-enforcing factory`() {
        val factoryPath = "src/main/java/com/cashpilot/android/util/ServerHttpClient.kt"
        val factory = File(factoryPath)
        assertTrue(factory.isFile, "Expected the HTTP client factory at $factoryPath")
        assertEquals(1, Regex("""\bHttpClient\s*\(""").findAll(factory.readText()).count())

        // Include app variants. Test code can use its own clients for fixtures.
        val clientApis = Regex(
            """\b(?:HttpClient|URLConnection|HttpURLConnection|HttpsURLConnection|openConnection|openStream|Socket|SSLSocket|DownloadManager|WebView)\b|""" +
                """\b(?:okhttp3|retrofit2|org\.apache\.http|com\.android\.volley|org\.chromium\.net)\s*\.""",
        )
        val offenders = File("src").listFiles().orEmpty().asSequence()
            .filter { it.isDirectory && !it.name.startsWith("test") && !it.name.startsWith("androidTest") }
            .flatMap { it.walkTopDown() }
            .filter { it.extension == "kt" || it.extension == "java" }
            .filter { it != factory && clientApis.containsMatchIn(it.readText()) }
            .toList()
        assertTrue(offenders.isEmpty(), "Use newServerHttpClient() for app HTTP requests: $offenders")
    }

    @Test
    fun `the client blocks cleartext before sending a request even to loopback`() = runBlocking {
        val requests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requests.incrementAndGet()
            exchange.sendResponseHeaders(204, -1)
            exchange.close()
        }
        server.start()
        try {
            for (pin in listOf(null, ByteArray(32))) {
                val client = newServerHttpClient(pin)
                try {
                    val failure = runCatching { client.get("http://127.0.0.1:${server.address.port}") }.exceptionOrNull()
                    assertInstanceOf(IOException::class.java, failure)
                    assertEquals("Server URL policy blocked the HTTP request", failure?.message)
                } finally {
                    client.close()
                }
            }
            assertEquals(0, requests.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `an HTTPS redirect never sends to a local HTTP destination`() = runBlocking {
        val requests = AtomicInteger()
        val destination = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        destination.createContext("/") { exchange ->
            requests.incrementAndGet()
            exchange.sendResponseHeaders(204, -1)
            exchange.close()
        }
        val identity = testFleetIdentity()
        val origin = testFleetServer(identity)
        origin.createContext("/") { exchange ->
            exchange.responseHeaders.set("Location", "http://127.0.0.1:${destination.address.port}")
            exchange.sendResponseHeaders(307, -1)
            exchange.close()
        }
        val client = newServerHttpClient(raw(identity.id))
        destination.start()
        origin.start()
        try {
            val response = client.get("https://127.0.0.1:${origin.address.port}")
            assertEquals(HttpStatusCode.TemporaryRedirect, response.status)
            assertEquals(0, requests.get())
        } finally {
            client.close()
            origin.stop(0)
            destination.stop(0)
        }
    }
}
