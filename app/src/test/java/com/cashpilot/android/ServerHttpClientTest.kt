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
    fun `client permits local HTTP and refuses public HTTP even after a redirect`() = runBlocking {
        val publicUrl = "http://203.0.113.1:1"
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/ok") { exchange ->
            exchange.sendResponseHeaders(204, -1)
            exchange.close()
        }
        server.createContext("/redirect") { exchange ->
            exchange.responseHeaders.set("Location", publicUrl)
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.start()
        val localUrl = "http://127.0.0.1:${server.address.port}"
        val client = newServerHttpClient()
        try {
            assertEquals(HttpStatusCode.NoContent, client.get("$localUrl/ok").status)
            for (url in listOf(publicUrl, "$localUrl/redirect")) {
                val failure = runCatching { client.get(url) }.exceptionOrNull()
                assertInstanceOf(IOException::class.java, failure)
                assertEquals("Server URL policy blocked the HTTP request", failure?.message)
            }
        } finally {
            client.close()
            server.stop(0)
        }
    }
}
