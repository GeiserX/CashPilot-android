package com.cashpilot.android.util

import io.ktor.http.Url
import java.net.URI

/**
 * Whether the fleet key may be sent to a server URL.
 *
 * https always. http only to a host that cannot be on the public internet,
 * because people run the server at home without a certificate: loopback,
 * private and link-local ranges, Tailscale (the tunnel encrypts), and names
 * that cannot be public. Decided from the URL's literal host and never from
 * DNS, so the answer does not depend on the network the phone is on.
 *
 * [newServerHttpClient] applies this policy before every send. Android's static
 * network security config accepts individual hosts and domain suffixes. The
 * base config permits HTTP so phones can reach user-configured LAN IPs.
 */
object ServerUrlPolicy {

    private val LOOPBACK = setOf("localhost", "127.0.0.1", "::1")
    private val PRIVATE_SUFFIXES = listOf(".local", ".lan", ".home.arpa", ".internal", ".ts.net")
    private val IPV4 = Regex("""(0|[1-9]\d{0,2})(\.(0|[1-9]\d{0,2})){3}""")
    private val IPV6_LOOPBACK = Regex("""[0:]*::?0{0,3}1""")
    private val HEXTET = Regex("""[0-9a-f]{1,4}""")

    // Only a host already in canonical form is judged. OkHttp decodes %2e and
    // normalises Unicode dots and digits, so 8%2e8%2e8%2e8 would reach 8.8.8.8.
    private val CANONICAL = Regex("""[a-z0-9.:-]+""")

    // A dotless number is an IPv4 address to the system resolver (134744072 is 8.8.8.8).
    private val NUMERIC = Regex("""0x[0-9a-f]*|\d+""")

    /**
     * Two server addresses the user would call the same: scheme and host
     * compared without case, the rest (path, query, fragment) as typed, a
     * trailing slash ignored. A path keeps its case, because a proxy may route
     * /A and /a apart. A blank address matches none.
     */
    fun sameServer(a: String, b: String): Boolean {
        val x = normal(a) ?: return false
        return x == normal(b)
    }

    private fun normal(url: String): String? {
        val t = url.trim().trimEnd('/')
        if (t.isEmpty()) return null
        val u = runCatching { URI(t) }.getOrNull() ?: return t
        val scheme = u.scheme ?: return t
        val host = u.host ?: return t
        val port = if (u.port == -1) "" else ":${u.port}"
        val rest = (u.rawPath ?: "") + (u.rawQuery?.let { "?$it" } ?: "") + (u.rawFragment?.let { "#$it" } ?: "")
        return "${scheme.lowercase()}://${host.lowercase()}$port$rest"
    }

    fun allowsToken(url: String): Boolean {
        if ("://" !in url) return false
        val parsed = runCatching { Url(url.trim()) }.getOrNull() ?: return false
        return when (parsed.protocol.name) {
            "https" -> true
            "http" -> allowsCleartext(parsed.host)
            else -> false
        }
    }

    fun allowsCleartext(rawHost: String): Boolean {
        val host = rawHost.removeSurrounding("[", "]").trimEnd('.').lowercase()
        return when {
            !CANONICAL.matches(host) -> false
            host in LOOPBACK -> true
            IPV4.matches(host) -> isPrivateIpv4(host.split('.').map { it.toInt() })
            ':' in host -> isPrivateIpv6(host)
            '.' in host -> PRIVATE_SUFFIXES.any { host.endsWith(it) && host.length > it.length }
            else -> !NUMERIC.matches(host)
        }
    }

    private fun isPrivateIpv4(o: List<Int>): Boolean = o.all { it <= 255 } && when (o[0]) {
        10, 127 -> true
        172 -> o[1] in 16..31
        192 -> o[1] == 168
        169 -> o[1] == 254
        100 -> o[1] in 64..127
        else -> false
    }

    private fun isPrivateIpv6(host: String): Boolean {
        if (IPV6_LOOPBACK.matches(host)) return true
        val first = if (host.startsWith("::")) "0" else host.substringBefore(':')
        if (!HEXTET.matches(first)) return false
        val value = first.toInt(16)
        return (value and 0xfe00) == 0xfc00 || (value and 0xffc0) == 0xfe80
    }
}
