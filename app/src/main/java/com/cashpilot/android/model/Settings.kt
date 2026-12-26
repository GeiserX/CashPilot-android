package com.cashpilot.android.model

import com.cashpilot.android.util.FleetPin
import com.cashpilot.android.util.ServerUrlPolicy

/** In-memory representation of user settings (persisted via DataStore). */
data class Settings(
    val serverUrl: String = "",
    val apiKey: String = "",
    val heartbeatIntervalSeconds: Int = 30,
    val enabledSlugs: Set<String> = KnownApps.all.map { it.slug }.toSet(),
    val setupCompleted: Boolean = false,
    /**
     * Per-worker fleet key issued by the server on enrollment. Empty until this
     * device has enrolled; once set it is used for auth instead of [apiKey] (the
     * shared key becomes an enrollment-only bootstrap credential).
     *
     * Kept LAST so it does not shift the positional component order used by
     * `Settings` destructuring in tests.
     */
    val workerKey: String = "",
    /** A random id made once per install. See [com.cashpilot.android.service.PhoneIdentity]. */
    val installId: String = "",
    /**
     * The name [legacyServer] knew this phone by before the install id existed,
     * copied once so that server keeps seeing the same worker. Emptied when
     * that server moves the worker to the install id. Empty otherwise.
     */
    val legacyName: String = "",
    /** The server that knows this phone by [legacyName]; no other server is sent it. */
    val legacyServer: String = "",
    /**
     * The server's endpoint id (`CASHPILOT_UI_KEY`), 64 hex characters, or
     * empty. When set, reports go only over TLS 1.3 to a server that proves it
     * holds this key ([com.cashpilot.android.util.FleetPin]).
     */
    val uiKey: String = "",
    /**
     * Slugs whose extra in-app setup steps the user has marked Done, mapped to
     * the epoch millis when they tapped Done. Kept LAST so positional
     * destructuring in tests stays unchanged.
     */
    val setupDoneAt: Map<String, Long> = emptyMap(),
) {
    /** The key to authenticate heartbeats with: our own once enrolled, else the shared bootstrap key. */
    val activeKey: String get() = workerKey.ifBlank { apiKey }

    fun isSetupDone(slug: String): Boolean = slug in setupDoneAt

    fun withSetupDone(slug: String, atMillis: Long): Settings =
        copy(setupDoneAt = setupDoneAt + (slug to atMillis))

    fun withoutSetupDone(slug: String): Settings =
        copy(setupDoneAt = setupDoneAt - slug)

    /**
     * Drops any Done mark for an app that is no longer installed or was
     * reinstalled after the mark was recorded, so a reinstall shows the setup
     * steps again (the other app's settings reset on uninstall).
     */
    fun pruneUninstalledSetup(
        installedSlugs: Set<String>,
        firstInstallTimes: Map<String, Long> = emptyMap(),
    ): Settings {
        val kept = setupDoneAt.filter { (slug, doneAt) ->
            slug in installedSlugs && (firstInstallTimes[slug]?.let { it <= doneAt } ?: true)
        }
        return if (kept.size == setupDoneAt.size) this else copy(setupDoneAt = kept)
    }

    /**
     * The settings with a new server address. A different address drops this
     * phone's own key: it was issued by the old server and must never be sent
     * to the new one. The same server written another way (a trailing slash,
     * the host in capitals) keeps it.
     */
    fun withServerUrl(url: String): Settings =
        if (url.trim() == serverUrl.trim() || ServerUrlPolicy.sameServer(url, serverUrl)) copy(serverUrl = url) else copy(serverUrl = url, workerKey = "")

    /**
     * The settings with a new shared key typed in. A different key drops this
     * phone's own key, so the next report enrolls with the key just typed and a
     * connection test proves that key, not the one issued earlier.
     */
    fun withApiKey(key: String): Settings = if (key.trim() == apiKey.trim()) copy(apiKey = key) else copy(apiKey = key, workerKey = "")

    /**
     * The settings with a server key typed in, stored trimmed and lowercase. A
     * different key drops this phone's own key: it may belong to another server.
     */
    fun withUiKey(key: String): Settings {
        val k = FleetPin.normalise(key)
        return if (k == uiKey) copy(uiKey = k) else copy(uiKey = k, workerKey = "")
    }

    companion object {
        /**
         * The enabled apps as [stored], plus every app in [known] that the
         * stored list never had a say on. [seen] is the set of apps known when
         * the list was last saved; a list saved before that was recorded
         * counts the apps 1.1.0 watched as seen. Without this, an app added in
         * a later version stays switched off for everyone who saved settings
         * before, although nobody switched it off. No stored list means
         * everything is on.
         */
        fun enabledFrom(
            stored: Set<String>?,
            seen: Set<String>?,
            known: List<String> = KnownApps.all.map { it.slug },
        ): Set<String> =
            if (stored == null) known.toSet() else stored + (known.toSet() - (seen ?: KnownApps.watchedIn110))

        /** Encodes [setupDoneAt] for DataStore string-set persistence. */
        fun encodeSetupDone(doneAt: Map<String, Long>): Set<String> =
            doneAt.entries.mapTo(HashSet()) { (slug, ts) -> "$slug:$ts" }

        /** Decodes [setupDoneAt] from DataStore; absent (e.g. upgrade from 1.3.2) means empty. */
        fun decodeSetupDone(raw: Set<String>?): Map<String, Long> {
            if (raw.isNullOrEmpty()) return emptyMap()
            val out = LinkedHashMap<String, Long>()
            for (entry in raw) {
                val sep = entry.lastIndexOf(':')
                if (sep <= 0) continue
                val slug = entry.substring(0, sep)
                val ts = entry.substring(sep + 1).toLongOrNull() ?: continue
                if (ts > 0L) out[slug] = ts
            }
            return out
        }
    }
}
