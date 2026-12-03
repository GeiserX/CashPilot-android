package com.cashpilot.android.service

import com.cashpilot.android.model.Settings
import java.net.URI
import java.util.UUID

/**
 * How this phone names itself to the server.
 *
 * Each install makes a random id once and sends it as `client_id`, with the
 * name "<maker> <model> (<first 8 of the id>)". It is stored with the
 * settings, which never leave the phone in a backup, so reinstalling the app
 * or clearing its data makes a new one.
 *
 * A phone that reported before this existed is known to its server by
 * "<maker> <model> (<first 8 of the Android ID>)". That name is copied once,
 * at the update, into [Settings.legacyName], and the phone goes on sending it,
 * and only it, to that one server ([Settings.legacyServer]), so the server
 * sees the same worker it always did. Nothing on the server has to change,
 * and the CashPilot Desktop hub, which keys phones on their name, keeps them
 * too. The Android ID itself is never read again, and the copy goes with the
 * app's data. Every other server gets the install id.
 */
object PhoneIdentity {
    private val ID = Regex("^[0-9a-f]{32}$")

    fun newInstallId(): String = UUID.randomUUID().toString().replace("-", "")

    /**
     * Two server addresses the user would call the same: scheme and host
     * compared without case, the rest (path, query, fragment) as typed, a
     * trailing slash ignored. A path keeps its case, because a proxy may route
     * /A and /a apart.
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

    /**
     * [current] with an install id. A phone that already has one is returned
     * unchanged, and [legacyName] is never called. The old name is kept only for
     * [startedWith], the server the phone was set to report to when the process
     * started: on the first start after the update, that is the server the old
     * app reported to under that name. A fresh install starts with no server,
     * so a first pairing never sends it.
     */
    fun migrated(current: Settings, newId: () -> String, legacyName: () -> String, startedWith: String): Settings {
        if (ID.matches(current.installId)) return current
        val known = current.activeKey.isNotBlank() && sameServer(current.serverUrl, startedWith)
        return if (known) {
            current.copy(installId = newId(), legacyName = legacyName(), legacyServer = current.serverUrl)
        } else {
            current.copy(installId = newId(), legacyName = "", legacyServer = "")
        }
    }

    /** Whether reports to the saved server go under the old name. */
    fun legacyActive(settings: Settings): Boolean =
        settings.legacyName.isNotBlank() && sameServer(settings.serverUrl, settings.legacyServer)

    /** The worker name: the old name for the server that knows it, else "<device> (<id prefix>)". */
    fun name(device: String, settings: Settings): String =
        if (legacyActive(settings)) settings.legacyName else "$device (${settings.installId.take(8)})"

    /** The `client_id` to send: none to the server that knows the old name, so it finds the phone by it. */
    fun clientId(settings: Settings): String? =
        settings.installId.takeIf { it.isNotBlank() && !legacyActive(settings) }
}
