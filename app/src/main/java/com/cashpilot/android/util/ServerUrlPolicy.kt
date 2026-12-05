package com.cashpilot.android.util

import io.ktor.http.Url
import java.net.URI

/** Whether the app can send a fleet key to a server URL. */
object ServerUrlPolicy {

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
        val address = url.trim()
        if (!address.startsWith("https://", ignoreCase = true)) return false
        val parsed = runCatching { Url(address) }.getOrNull() ?: return false
        return parsed.protocol.name == "https"
    }
}
