package com.cashpilot.android

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.zip.ZipInputStream

/**
 * The CashPilot web catalogue, slug -> the text of its service file, from one
 * download of the repository. One request instead of one per file: a burst of
 * requests is what a rate limit answers with 429 or 503.
 */
internal class WebCatalog(
    private val url: String = "https://github.com/GeiserX/CashPilot/archive/refs/heads/main.zip",
    private val sleep: (Long) -> Unit = { Thread.sleep(it * 1_000) },
) {
    fun read(): Map<String, String> {
        val response = fetch()
        assertEquals(200, response.statusCode(), "Could not read $url. A fetch failure or a moved file, not drift.")
        val services = ZipInputStream(response.body().inputStream()).use { zip ->
            generateSequence { zip.nextEntry }
                .mapNotNull { entry -> SERVICE.find(entry.name)?.let { it.groupValues[1] to zip.readBytes().decodeToString() } }
                .toMap()
        }
        assertTrue(services.isNotEmpty(), "Could not read $url: it has no service files. The catalog layout changed; fix this test.")
        return services
    }

    /**
     * Tries again after a dropped connection, a rate limit (429) or a server
     * error (5xx), so a short outage is not reported. Any other answer, a 404
     * included, comes back at once, and so does the last failure, which fails
     * the test. A Retry-After in seconds makes a wait longer, never shorter; one
     * that does not fit in [MAX_WAIT] ends the tries.
     */
    private fun fetch(): HttpResponse<ByteArray> {
        val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).followRedirects(HttpClient.Redirect.NORMAL).build()
        val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(30)).build()
        var waited = 0L
        for (wait in WAITS + null) {
            val answer = runCatching { http.send(request, HttpResponse.BodyHandlers.ofByteArray()) }
            answer.exceptionOrNull()?.let { if (it !is IOException) throw it }
            val response = answer.getOrNull()
            if (response != null && response.statusCode() != 429 && response.statusCode() < 500) return response
            val asked = response?.headers()?.firstValue("Retry-After")?.orElse(null)?.trim()?.toLongOrNull() ?: 0
            val next = wait?.let { maxOf(it, asked) }
            if (next == null || waited + next > MAX_WAIT) {
                return response ?: throw AssertionError("Could not read $url. This is a fetch failure, not drift.", answer.exceptionOrNull())
            }
            sleep(next)
            waited += next
        }
        error("unreachable")
    }

    private companion object {
        /** Seconds between the tries, 50 in all. */
        val WAITS = listOf(5L, 15L, 30L)
        const val MAX_WAIT = 60L

        /** Every folder but those that start with "_", such as the translations in _i18n. */
        val SERVICE = Regex("""^[^/]+/services/[a-z0-9][a-z0-9_-]*/([a-z0-9_-]+)\.yml$""")
    }
}
