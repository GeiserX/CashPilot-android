package com.cashpilot.android.service

import android.os.Build
import com.cashpilot.android.model.Settings
import com.cashpilot.android.util.ServerUrlPolicy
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
 * at the update, into [Settings.legacyName], and the phone sends it, and only
 * it, to that one server ([Settings.legacyServer]), so the server sees the
 * same worker it always did. With it goes the install id as `new_client_id`
 * ([moveTo]). A CashPilotClub server that moves the worker row to the install id
 * says so in its reply, and the phone then forgets the old name ([afterReply]):
 * one worker, with its history, and nothing from the Android ID sent again.
 * An older server, or the CashPilotClub Desktop hub, which keys phones on their
 * name, ignores the field, and the phone keeps the old name there. The Android
 * ID itself is never read again, and the copy goes with the app's data. Every
 * other server gets the install id.
 */
object PhoneIdentity {
    private val ID = Regex("^[0-9a-f]{32}$")

    fun newInstallId(): String = UUID.randomUUID().toString().replace("-", "")

    /** Two server addresses the user would call the same; see [ServerUrlPolicy.sameServer]. */
    fun sameServer(a: String, b: String): Boolean = ServerUrlPolicy.sameServer(a, b)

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

    /**
     * The name the heartbeat sends, which the server stores and its fleet page
     * shows as is. The app quotes it after Connect, so both come from here.
     */
    fun workerName(settings: Settings): String = name("${Build.MANUFACTURER} ${Build.MODEL}", settings)

    /** The worker name: the old name for the server that knows it, else "<device> (<id prefix>)". */
    fun name(device: String, settings: Settings): String =
        if (legacyActive(settings)) settings.legacyName else "$device (${settings.installId.take(8)})"

    /** The `client_id` to send: none to the server that knows the old name, so it finds the phone by it. */
    fun clientId(settings: Settings): String? =
        settings.installId.takeIf { it.isNotBlank() && !legacyActive(settings) }

    /** The `new_client_id` to send: the install id, only with the old name, asking that server to move the worker. */
    fun moveTo(settings: Settings): String? =
        settings.installId.takeIf { legacyActive(settings) && ID.matches(it) }

    /**
     * [current] after the server stored a report sent with [used] under
     * [storedUnder] (the reply's `client_id`). When that is the install id the
     * report asked to move to, the worker moved, and the old name is forgotten.
     * Any other answer, or none, keeps it. So does a change made while the
     * report was out: another install id or another old name.
     */
    fun afterReply(current: Settings, used: Settings, storedUnder: String?): Settings {
        val asked = moveTo(used) ?: return current
        if (storedUnder != asked || current.installId != asked || current.legacyName != used.legacyName) return current
        return current.copy(legacyName = "", legacyServer = "")
    }
}
