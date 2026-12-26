package com.cashpilot.android.service

import android.content.Context
import androidx.annotation.VisibleForTesting
import android.os.Build
import android.provider.Settings.Secure
import android.util.Log
import com.cashpilot.android.BuildConfig
import com.cashpilot.android.model.AppContainer
import com.cashpilot.android.model.AppStatus
import com.cashpilot.android.model.Earnings
import com.cashpilot.android.model.HeartbeatJson
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.Settings
import com.cashpilot.android.model.SystemInfo
import com.cashpilot.android.model.WorkerHeartbeat
import com.cashpilot.android.model.WorkerHeartbeatResponse
import com.cashpilot.android.util.FleetPin
import com.cashpilot.android.util.ServerUrlPolicy
import com.cashpilot.android.util.SettingsStore
import com.cashpilot.android.util.newServerHttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.withLock

/**
 * One heartbeat to the CashPilot server, and what the last one said.
 *
 * This used to live in a foreground service that posted every 30 seconds for as
 * long as the phone was on. [HeartbeatWorker] now runs it on WorkManager's
 * schedule instead (every 15 minutes, plus once when the app is opened or the
 * server details change), so there is no permanent notification and no
 * special-use foreground service to justify to a store.
 *
 * The process is no longer kept alive between heartbeats, so what the UI shows
 * about the last one ([lastHeartbeat], [lastHeartbeatFailed], [earnings],
 * [earningsAsOf], [reportedName]) is written to disk after each run and read back by [restore]
 * when the process starts. Without that, every cold start would say "no
 * heartbeat yet" and "nothing read yet" for up to 15 minutes.
 */
object Heartbeat {

    /**
     * What one send ended with, so a screen can say what the server answered.
     * The pairing step needs to tell "the server refused the key" from "nothing
     * answered": the first means copy the key again, the second means check the
     * address or the network.
     */
    enum class Outcome { SENT, NOT_CONFIGURED, URL_REFUSED, KEY_REFUSED, REJECTED, NOT_CASHPILOT, UNREACHABLE, SAVE_FAILED, PIN_INVALID, PIN_REFUSED }

    /**
     * The pin a report to [settings] must use: null with no server key, the 32
     * bytes of a valid one, or [Pin.Invalid] for a key that does not parse.
     * The URL policy checks the address before the pin is read.
     */
    sealed interface Pin {
        data object None : Pin
        data object Invalid : Pin
        class Key(val bytes: ByteArray) : Pin
    }

    fun pinFor(settings: Settings): Pin {
        if (settings.uiKey.isBlank()) return Pin.None
        val bytes = FleetPin.parseEndpointId(settings.uiKey) ?: return Pin.Invalid
        return Pin.Key(bytes)
    }

    /** Whether a failed request failed because the server's chain did not match the pin. */
    fun pinRefused(e: Throwable): Boolean =
        generateSequence(e) { it.cause }.take(16).any { it is FleetPin.PinMismatch }

    /**
     * Whether a 2xx answer came from a CashPilot server that registered this
     * phone. Both the web server and Desktop's fleet server answer
     * `{"status": "ok", "worker_id": ...}`; a login page, a proxy or another
     * endpoint answers 200 with something else, even a bare `{"status": "ok"}`.
     */
    fun acceptedBy(body: WorkerHeartbeatResponse?): Boolean = body?.status == "ok" && body.workerId != null

    /** The outcome for an HTTP status that was not a success. */
    fun outcomeOf(status: Int): Outcome = if (status == 401 || status == 403) Outcome.KEY_REFUSED else Outcome.REJECTED

    /**
     * Adjusts detected app statuses before sending a heartbeat. An app with
     * unconfirmed in-app setup steps is reported as `running = null`
     * (`"unknown"` on the wire) so the fleet dashboard never claims it is
     * earning before the user confirms those steps, without changing the wire
     * format or sending extra fields.
     */
    fun appsForReport(
        detected: List<AppStatus>,
        settings: Settings,
        firstInstallTimes: Map<String, Long> = emptyMap(),
    ): List<AppStatus> {
        val effective = settings.pruneUninstalledSetup(detected.mapTo(HashSet()) { it.slug }, firstInstallTimes)
        return detected.map { app ->
            val needsSetup = KnownApps.bySlug[app.slug]?.setupGuide != null && !effective.isSetupDone(app.slug)
            if (needsSetup) app.copy(running = null) else app
        }
    }

    private const val TAG = "Heartbeat"
    /** SharedPreferences name. res/xml/data_extraction_rules.xml keeps it on this device. */
    internal const val PREFS = "heartbeat_state"
    private const val K_LAST = "last_heartbeat"
    private const val K_FAILED = "last_heartbeat_failed"
    private const val K_EARNINGS = "earnings_json"
    private const val K_EARNINGS_AS_OF = "earnings_as_of"
    private const val K_SERVER = "server_url"
    private const val K_UI_KEY = "ui_key"
    private const val K_NAME = "reported_name"

    /**
     * The periodic job and the "now" job can run at the same time. One at a
     * time, so an older run can never persist its result last or undo a key
     * the newer run just stored.
     */
    private val sendLock = Mutex()

    /** The server URL the state below belongs to. Results for any other server are not shown. */
    @Volatile private var reportedServer = ""
    @Volatile private var reportedUiKey = ""
    /** Durable copy of [reportedName] written to disk; null after a migration drops the legacy name. */
    @Volatile private var persistedReportedName: String? = null

    /** Timestamp of last successful heartbeat (0 = never). */
    private val _lastHeartbeat = MutableStateFlow(0L)
    val lastHeartbeat: StateFlow<Long> = _lastHeartbeat.asStateFlow()

    /**
     * The worker name the last report this server accepted carried, or null if
     * it accepted none yet. The server stores each report's name, so this is the
     * name Fleet shows, even when that reply moved the worker to the install id
     * and the next report will carry another name.
     */
    private val _reportedName = MutableStateFlow<String?>(null)
    val reportedName: StateFlow<String?> = _reportedName.asStateFlow()

    /** Whether the last heartbeat attempt failed. */
    private val _lastHeartbeatFailed = MutableStateFlow(false)
    val lastHeartbeatFailed: StateFlow<Boolean> = _lastHeartbeatFailed.asStateFlow()

    /**
     * Earnings from the most recent heartbeat that carried them, or null.
     *
     * Null is UNKNOWN, not zero: an older server, a server that could not
     * produce the figures, or no heartbeat yet. The last known value is kept
     * when a later heartbeat omits it, because a phone is offline often and
     * blanking the figure on every blip would be worse than showing a stale
     * one -- but see [earningsAsOf], which is what lets the UI say it is stale
     * rather than pretending it is current.
     */
    private val _earnings = MutableStateFlow<Earnings?>(null)
    val earnings: StateFlow<Earnings?> = _earnings.asStateFlow()

    /** When [earnings] was received (0 = never). */
    private val _earningsAsOf = MutableStateFlow(0L)
    val earningsAsOf: StateFlow<Long> = _earningsAsOf.asStateFlow()

    /**
     * The earnings to keep after a heartbeat: the newly received ones, or the
     * previous value when this response carried none. Pure, so it is
     * unit-tested without Android.
     */
    fun earningsToKeep(current: Earnings?, received: Earnings?): Earnings? = received ?: current

    /**
     * The per-worker key to newly persist, given the currently stored key and the
     * one the server returned on this heartbeat — or `null` if nothing should
     * change (no key issued, blank, or unchanged). Pure, so it is unit-tested.
     */
    fun keyToPersist(current: String, issued: String?): String? =
        issued?.takeIf { it.isNotBlank() && it != current }

    /**
     * The [Settings] to persist after a successful heartbeat, given the current
     * settings and the parsed response body — or `null` if nothing should change.
     * Pure, so the response→persist wiring is unit-tested without Robolectric.
     */
    fun settingsAfterHeartbeat(settings: Settings, body: WorkerHeartbeatResponse): Settings? =
        keyToPersist(settings.workerKey, body.workerKey)?.let { newKey -> settings.copy(workerKey = newKey) }

    /**
     * What to store after the server accepted a report sent with [used]: the
     * issued key, and the old name dropped once the server moved the worker to
     * the install id ([PhoneIdentity.afterReply]), applied to the [current]
     * settings, and only if the server URL, the server key and the key in use
     * are still the ones the request carried. Otherwise the user changed them
     * while the request was out, and [current] wins.
     */
    fun settingsAfterAccepted(current: Settings, used: Settings, body: WorkerHeartbeatResponse): Settings =
        if (current.serverUrl != used.serverUrl || current.activeKey != used.activeKey || current.uiKey != used.uiKey) {
            current
        } else {
            PhoneIdentity.afterReply(settingsAfterHeartbeat(current, body) ?: current, used, body.clientId)
        }

    /**
     * The name to persist on disk for [reportedName], after the server accepted
     * a report [sent] under that name with [used]. None when the reply says the
     * server moved the worker to the install id: the old name holds the start
     * of the Android ID, and [PhoneIdentity.afterReply] forgets it then, so no
     * durable copy of it may stay on disk either. The live session still shows
     * [sent] until the next report updates Fleet to the new name.
     */
    fun nameToKeep(sent: String, used: Settings, body: WorkerHeartbeatResponse?): String? {
        val asked = PhoneIdentity.moveTo(used)
        return if (asked != null && body?.clientId == asked) null else sent
    }

    /**
     * What to store after a 401 to a report sent with [used]: the per-worker key
     * is cleared only if it is still the one that was refused. A key stored since
     * then came from a newer, accepted report.
     */
    fun settingsAfterRejected(current: Settings, used: Settings): Settings =
        if (current.workerKey == used.workerKey) current.copy(workerKey = "") else current

    /** Record the earnings a heartbeat carried, keeping the previous ones if it carried none. */
    fun recordEarnings(body: WorkerHeartbeatResponse, now: Long) {
        val kept = earningsToKeep(_earnings.value, body.earnings)
        _earnings.value = kept
        if (body.earnings != null) _earningsAsOf.value = now
    }

    /** Load what the last run in an earlier process saw. Called once at process start. */
    fun restore(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _lastHeartbeat.value = p.getLong(K_LAST, 0L)
        _lastHeartbeatFailed.value = p.getBoolean(K_FAILED, false)
        _earnings.value = p.getString(K_EARNINGS, null)?.let {
            // A shape this version cannot read is unknown, never a crash at startup.
            runCatching { HeartbeatJson.decodeFromString(Earnings.serializer(), it) }.getOrNull()
        }
        _earningsAsOf.value = p.getLong(K_EARNINGS_AS_OF, 0L)
        val restoredName = p.getString(K_NAME, null)
        _reportedName.value = restoredName
        persistedReportedName = restoredName
        reportedServer = p.getString(K_SERVER, "") ?: ""
        reportedUiKey = p.getString(K_UI_KEY, "") ?: ""
    }

    /**
     * Forget what the last report said when the server URL changes or is
     * cleared, so the dashboard never shows one server's report time or
     * earnings under another server, or with no server at all. Called as soon
     * as the URL is saved, because the next report may wait for a network.
     *
     * The same server written another way (a trailing slash, the host in
     * capitals) keeps what its last report said; only the stored spelling
     * moves. [ifStillServer] treats the two spellings as one server too, so a
     * report already out when the spelling changed is still recorded.
     */
    @Synchronized
    fun matchServer(context: Context, serverUrl: String, uiKey: String = reportedUiKey) {
        // Settings stores the UI key in this form, so the same key typed in
        // another case is not a new key and keeps the last report.
        val key = FleetPin.normalise(uiKey)
        if (serverUrl == reportedServer && key == reportedUiKey) return
        val same = ServerUrlPolicy.sameServer(serverUrl, reportedServer) && key == reportedUiKey
        reportedServer = serverUrl
        reportedUiKey = key
        if (same) {
            persist(context)
            return
        }
        _lastHeartbeat.value = 0L
        _lastHeartbeatFailed.value = false
        _earnings.value = null
        _earningsAsOf.value = 0L
        _reportedName.value = null
        persistedReportedName = null
        persist(context)
    }

    // Under the same monitor as [matchServer] and [ifStillServer], so the name,
    // server and key written together always belong to one server.
    @Synchronized
    internal fun persist(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(K_LAST, _lastHeartbeat.value)
            .putBoolean(K_FAILED, _lastHeartbeatFailed.value)
            .putString(K_EARNINGS, _earnings.value?.let { HeartbeatJson.encodeToString(Earnings.serializer(), it) })
            .putLong(K_EARNINGS_AS_OF, _earningsAsOf.value)
            .putString(K_NAME, persistedReportedName)
            .putString(K_SERVER, reportedServer)
            .putString(K_UI_KEY, reportedUiKey)
            .apply()
    }

    /**
     * Send one heartbeat if a server is configured, and record the outcome.
     * Settings are read inside the lock, so each run uses what is stored when it
     * starts, not what was stored when it was queued.
     */
    suspend fun sendOnce(context: Context): Outcome = sendLock.withLock {
        // The install id is stored before any report goes, so every report names
        // the phone the same way. A failed write sends nothing; the next run retries.
        // The board shows the failure too, or scheduled reports would stop
        // while it still showed the last one that went through.
        try {
            identityWriter(context)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "Could not store the install id: ${e.javaClass.simpleName}")
            // With no report yet, reportedServer is empty: tie the failure to the
            // configured server, if the settings can still be read.
            val server = reportedServer.ifBlank {
                runCatching { SettingsStore.settings(context).first().serverUrl }.getOrDefault("")
            }
            if (server.isNotBlank()) {
                matchServer(context, server)
                _lastHeartbeatFailed.value = true
                persist(context)
            }
            return@withLock Outcome.SAVE_FAILED
        }
        val settings = SettingsStore.settings(context).first()
        matchServer(context, settings.serverUrl, settings.uiKey)
        if (settings.serverUrl.isBlank() || settings.activeKey.isBlank()) return@withLock Outcome.NOT_CONFIGURED
        try {
            send(context, settings)
        } finally {
            persist(context)
        }
    }

    /** Record the outcome only if the server and UI key did not change while the request was out. */
    private inline fun ifStillServer(settings: Settings, block: () -> Unit) {
        synchronized(this) {
            if (ServerUrlPolicy.sameServer(reportedServer, settings.serverUrl) && reportedUiKey == settings.uiKey) block()
        }
    }

    /**
     * The server this phone was set to report to when the process started, ""
     * if none. Read before anything in this process can change the settings,
     * so on the first start after the update it is the server that already
     * knows the phone. A fresh install starts with no server, so its first
     * pairing never keeps the old name.
     */
    @Volatile private var startupServer = CompletableDeferred<String>()
    private val identityScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Called once at process start: note the server the settings point at, then
     * give this install its id. A failed read counts as no server, so the
     * install id is used rather than the old name.
     */
    fun prepareIdentity(context: Context) {
        val noted = CompletableDeferred<String>()
        startupServer = noted
        identityScope.launch {
            val url = runCatching {
                SettingsStore.settings(context).first().let { if (it.serverUrl.isNotBlank() && it.activeKey.isNotBlank()) it.serverUrl else "" }
            }.getOrDefault("")
            noted.complete(url)
            runCatching { ensureIdentity(context) }.onFailure { Log.w(TAG, "Could not store the install id: ${it.javaClass.simpleName}") }
        }
    }

    /**
     * Wait until the startup read has noted the server, so a server saved in the
     * first moments of a fresh install is never taken for one the phone already
     * reported to. If the read takes too long, the snapshot is settled as "no
     * server" before the save goes on: a late read then changes nothing, and
     * the phone uses its install id.
     */
    suspend fun awaitStartupRead() {
        val noted = startupServer
        if (withTimeoutOrNull(startupReadWaitMs) { noted.await() } == null) noted.complete("")
    }

    /** Tests: make the startup read pending again; complete the result to release it. */
    @VisibleForTesting
    internal fun holdStartupRead(): CompletableDeferred<String> = CompletableDeferred<String>().also { startupServer = it }

    /** How long a save waits for the startup read; tests shorten it. */
    @VisibleForTesting
    internal var startupReadWaitMs = 5_000L

    /** Stores the install id before a report; tests swap it to simulate a failed write. */
    @VisibleForTesting
    internal var identityWriter: suspend (Context) -> Unit = { ensureIdentity(it) }

    private suspend fun ensureIdentity(context: Context) {
        val startedWith = startupServer.await()
        SettingsStore.update(context) {
            PhoneIdentity.migrated(it, PhoneIdentity::newInstallId, { legacyName(context) }, startedWith)
        }
    }

    private suspend fun send(context: Context, settings: Settings, retried: Boolean = false): Outcome {
        val url = settings.serverUrl.trimEnd('/') + "/api/workers/heartbeat"
        // The URL may have been saved before HTTPS was required.
        if (!ServerUrlPolicy.allowsToken(url)) {
            ifStillServer(settings) { _lastHeartbeatFailed.value = true }
            Log.w(TAG, "Heartbeat not sent: server URL needs https://")
            return Outcome.URL_REFUSED
        }
        val pin = when (val p = pinFor(settings)) {
            Pin.None -> null
            is Pin.Key -> p.bytes
            Pin.Invalid -> {
                ifStillServer(settings) { _lastHeartbeatFailed.value = true }
                Log.w(TAG, "Heartbeat not sent: the server key is not 64 hex characters")
                return Outcome.PIN_INVALID
            }
        }
        val client = newServerHttpClient(pin)
        return try {
            val detected = AppDetector(context).detectAll(settings.enabledSlugs)
            val pm = context.packageManager
            val firstInstallTimes = HashMap<String, Long>()
            for (appStatus in detected) {
                val known = KnownApps.bySlug[appStatus.slug] ?: continue
                if (known.setupGuide == null) continue
                val ts = known.packages.mapNotNull { pkg ->
                    runCatching { pm.getPackageInfo(pkg, 0).firstInstallTime }.getOrNull()
                }.maxOrNull()
                if (ts != null && ts > 0L) firstInstallTimes[appStatus.slug] = ts
            }
            val apps = appsForReport(detected, settings, firstInstallTimes)

            // Send apps in both formats for backward compatibility:
            // - `apps` (new): rich app data for servers that understand Android workers
            // - `containers` (legacy): simplified format so older servers still show the worker
            val containers = apps.map { app ->
                AppContainer(
                    slug = app.slug,
                    name = "cashpilot-${app.slug}",
                    // Three-valued on the wire too. `unknown` is NOT "stopped":
                    // the server maps a falsy running to "stopped", so sending
                    // false while blind would hand the fleet page a false claim.
                    status = Detection.wireStatus(app.running),
                    labels = mapOf(
                        "cashpilot.managed" to "true",
                        "cashpilot.service" to app.slug,
                    ),
                )
            }

            val heartbeat = WorkerHeartbeat(
                name = PhoneIdentity.workerName(settings),
                containers = containers,
                apps = apps,
                systemInfo = SystemInfo(
                    os = "Android",
                    arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
                    osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    deviceType = "android",
                    version = BuildConfig.VERSION_NAME,
                ),
                clientId = PhoneIdentity.clientId(settings),
                newClientId = PhoneIdentity.moveTo(settings),
            )

            val response: HttpResponse = client.post(url) {
                contentType(ContentType.Application.Json)
                bearerAuth(settings.activeKey)
                setBody(heartbeat)
            }

            val body = if (response.status.isSuccess()) runCatching { response.body<WorkerHeartbeatResponse>() }.getOrNull() else null
            if (response.status.isSuccess() && !acceptedBy(body)) {
                ifStillServer(settings) { _lastHeartbeatFailed.value = true }
                Log.w(TAG, "Heartbeat answered ${response.status.value}, but not by a CashPilot server")
                Outcome.NOT_CASHPILOT
            } else if (response.status.isSuccess()) {
                ifStillServer(settings) {
                    _reportedName.value = heartbeat.name
                    persistedReportedName = nameToKeep(heartbeat.name, settings, body)
                    _lastHeartbeat.value = System.currentTimeMillis()
                    _lastHeartbeatFailed.value = false
                    if (body != null) recordEarnings(body, System.currentTimeMillis())
                }
                // Enrollment: on first contact (and re-delivered until we confirm it
                // by using it) the server returns this device's own fleet key. Store
                // it only if the server details are still the ones this request used,
                // and apply it to what is stored NOW, so a change made while the
                // request was out is never rolled back. A failed write is logged, not
                // shown as a failed report: the server did accept this one, and it
                // re-sends the key until the phone uses it.
                if (body != null) {
                    runCatching {
                        SettingsStore.update(context) { current -> settingsAfterAccepted(current, settings, body) }
                    }.onFailure { Log.w(TAG, "Could not store this device's own fleet key: ${it.message}") }
                }
                Outcome.SENT
            } else {
                ifStillServer(settings) { _lastHeartbeatFailed.value = true }
                Log.w(TAG, "Heartbeat rejected: HTTP ${response.status.value}")
                if (response.status.value == 401 && settings.workerKey.isNotBlank()) {
                    // Only the key this request used: a key stored since then is newer.
                    SettingsStore.update(context) { current -> settingsAfterRejected(current, settings) }
                    Log.i(TAG, "Auth rejected (401): cleared the per-worker key to re-enroll")
                    // Enroll now with the fleet key rather than in 15 minutes, for
                    // example after the phone moved to another server. Only if the
                    // user has not changed or removed the server meanwhile.
                    val now = SettingsStore.settings(context).first()
                    if (!retried && now.apiKey.isNotBlank() &&
                        now.serverUrl == settings.serverUrl && now.apiKey == settings.apiKey && now.uiKey == settings.uiKey
                    ) {
                        return send(context, now.copy(workerKey = ""), retried = true)
                    }
                }
                outcomeOf(response.status.value)
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            ifStillServer(settings) { _lastHeartbeatFailed.value = true }
            Log.w(TAG, "Heartbeat failed: ${e.message}")
            if (pinRefused(e)) Outcome.PIN_REFUSED else Outcome.UNREACHABLE
        } finally {
            client.close()
        }
    }

    /**
     * The name a phone paired before the install id was known by. The only read
     * of the Android ID, made once, at the update, by [PhoneIdentity.migrated].
     */
    private fun legacyName(context: Context): String =
        "${Build.MANUFACTURER} ${Build.MODEL} (${Secure.getString(context.contentResolver, Secure.ANDROID_ID)?.take(8) ?: "unknown"})"
}
