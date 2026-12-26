package com.cashpilot.android.ui

import android.util.Log
import android.app.AppOpsManager
import android.app.Application
import android.os.PowerManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings as SystemSettings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cashpilot.android.model.AppStatus
import com.cashpilot.android.model.Earnings
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.MonitoredApp
import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.AppDetector
import com.cashpilot.android.service.Detection
import com.cashpilot.android.service.AppNotificationListener
import com.cashpilot.android.service.Heartbeat
import com.cashpilot.android.ui.board.PairResult
import com.cashpilot.android.ui.board.pairResultOf
import com.cashpilot.android.util.FleetPin
import com.cashpilot.android.util.ServerUrlPolicy
import com.cashpilot.android.util.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.coroutines.coroutineContext

/**
 * What the dashboard can say about an app.
 *
 * [UNKNOWN] is deliberately NOT a flavour of [STOPPED]. They have different
 * causes and different fixes: STOPPED means the app should be reporting and is
 * not, so restart it; UNKNOWN means this device cannot see, so grant the
 * permission. Collapsing them is what made a permission problem look like
 * eleven dead apps.
 */
enum class AppState { STOPPED, NEEDS_SETUP, UNKNOWN, RUNNING, NOT_INSTALLED, DISABLED }

data class AppDisplayInfo(
    val app: MonitoredApp,
    val state: AppState,
    val status: AppStatus? = null,
)

data class FleetSummary(
    val running: Int = 0,
    val stopped: Int = 0,
    val notInstalled: Int = 0,
    val disabled: Int = 0,
    val totalTx: Long = 0,
    val totalRx: Long = 0,
    /**
     * Apps whose state could not be determined.
     *
     * Without this the counts silently swallow them: every app reads UNKNOWN
     * when the permissions are denied, so running and stopped are both 0 and the
     * header states "0 running" -- which reads as "nothing is earning". Same
     * false claim the per-app cards were just fixed for, one summary line up.
     *
     * Declared LAST on purpose, matching the convention SystemInfo already
     * documents: DataClassContractTest destructures this class positionally, so
     * member order is part of its contract and inserting anywhere else silently
     * changes what component3() means. Adding it third broke that test, which is
     * the convention doing its job.
     */
    val unknown: Int = 0,
    /** Apps installed and enabled that still have unconfirmed in-app setup steps. */
    val needsSetup: Int = 0,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val detector = AppDetector(application)

    val settings: StateFlow<Settings> = SettingsStore.settings(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    private val _apps = MutableStateFlow<List<AppDisplayInfo>>(emptyList())
    val apps: StateFlow<List<AppDisplayInfo>> = _apps.asStateFlow()

    private val _summary = MutableStateFlow(FleetSummary())
    val summary: StateFlow<FleetSummary> = _summary.asStateFlow()

    // A board left open across midnight still represents yesterday's scan.
    private val _lastScanDay = MutableStateFlow<Long?>(null)
    val lastScanDay = _lastScanDay.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _hasNotificationAccess = MutableStateFlow(false)
    val hasNotificationAccess: StateFlow<Boolean> = _hasNotificationAccess.asStateFlow()

    private val _hasUsageAccess = MutableStateFlow(false)
    val hasUsageAccess: StateFlow<Boolean> = _hasUsageAccess.asStateFlow()

    private val _hasBatteryOptOut = MutableStateFlow(false)
    val hasBatteryOptOut: StateFlow<Boolean> = _hasBatteryOptOut.asStateFlow()

    /**
     * True when NO detection signal is available on this device.
     *
     * Not a nicety: while blind, every app reads UNKNOWN, so the app grid can
     * say nothing true and the permission prompt is the only honest content the
     * screen has. Earnings are unaffected -- they come from the server.
     */
    val isBlind: StateFlow<Boolean> = combine(hasNotificationAccess, hasUsageAccess) { notif, usage ->
        Detection.isBlind(canSeeNotifications = notif, canSeeUsage = usage)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val lastHeartbeat: StateFlow<Long> = Heartbeat.lastHeartbeat
    val lastHeartbeatFailed: StateFlow<Boolean> = Heartbeat.lastHeartbeatFailed

    /** The name Fleet shows for this phone: the one the last accepted report carried. */
    val reportedName: StateFlow<String?> = Heartbeat.reportedName

    /**
     * What the server says these platforms earned.
     *
     * The service has carried this since the earnings work landed, and nothing
     * read it -- the phone asked, the server answered, the reply was parsed,
     * stored and kept across offline blips, and then no screen showed it. That
     * was the user's original complaint about this app.
     *
     * Null is UNKNOWN, never zero. [earningsAsOf] is exposed alongside so the
     * dashboard can say a figure is stale instead of presenting it as current;
     * a phone is offline often, so the last known value is kept deliberately.
     */
    val earnings: StateFlow<Earnings?> = Heartbeat.earnings
    val earningsAsOf: StateFlow<Long> = Heartbeat.earningsAsOf

    private var refreshJob: Job? = null

    init {
        checkPermissions()
    }

    fun refreshStatuses() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch { doRefresh() }
    }

    fun toggleApp(slug: String) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            // Toggle inside the DataStore transaction to avoid TOCTOU races
            var newSlugs = emptySet<String>()
            SettingsStore.update(getApplication()) { s ->
                val updated = s.enabledSlugs.toMutableSet()
                if (slug in updated) updated.remove(slug) else updated.add(slug)
                newSlugs = updated.toSet()
                s.copy(enabledSlugs = newSlugs)
            }
            doRefresh(enabledOverride = newSlugs)
        }
    }

    private var refreshGeneration = 0L

    fun markSetupDone(slug: String) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val appCtx = getApplication<Application>()
            var newDone = emptyMap<String, Long>()
            val installedAt = withContext(Dispatchers.IO) {
                firstInstallTimesFor(appCtx, setOf(slug))[slug] ?: 0L
            }
            // Clamp against firstInstallTime so a device clock stepped backward
            // after install never leaves the Done mark older than the install.
            val now = maxOf(System.currentTimeMillis(), installedAt)
            try {
                SettingsStore.update(appCtx) { s ->
                    val updated = s.withSetupDone(slug, now)
                    newDone = updated.setupDoneAt
                    updated
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MainViewModel", "Could not persist setup completion: ${e.javaClass.simpleName}")
                return@launch
            }
            doRefresh(setupDoneOverride = newDone)
        }
    }

    fun resetSetupDone(slug: String) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val appCtx = getApplication<Application>()
            var newDone = emptyMap<String, Long>()
            try {
                SettingsStore.update(appCtx) { s ->
                    val updated = s.withoutSetupDone(slug)
                    newDone = updated.setupDoneAt
                    updated
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MainViewModel", "Could not clear setup completion: ${e.javaClass.simpleName}")
                return@launch
            }
            doRefresh(setupDoneOverride = newDone)
        }
    }

    private suspend fun doRefresh(
        enabledOverride: Set<String>? = null,
        setupDoneOverride: Map<String, Long>? = null,
    ) {
        val gen = ++refreshGeneration
        _isRefreshing.value = true
        try {
            val result = withContext(Dispatchers.IO) {
                val appCtx = getApplication<Application>()
                // Read persisted settings rather than settings.value so the first
                // scan on resume never sees the default empty Settings() before
                // DataStore finishes its initial emission.
                val currentSettings = runCatching { SettingsStore.settings(appCtx).first() }.getOrDefault(settings.value)
                val enabled = enabledOverride ?: currentSettings.enabledSlugs
                val rawDone = setupDoneOverride ?: currentSettings.setupDoneAt
                val installedSlugs = KnownApps.all.filter { detector.isInstalled(it) }.mapTo(HashSet()) { it.slug }
                val firstInstallTimes = firstInstallTimesFor(appCtx, installedSlugs)
                val prunedSettings = currentSettings.copy(setupDoneAt = rawDone)
                    .pruneUninstalledSetup(installedSlugs, firstInstallTimes)
                if (prunedSettings.setupDoneAt != rawDone) {
                    try {
                        SettingsStore.update(appCtx) { it.pruneUninstalledSetup(installedSlugs, firstInstallTimes) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("MainViewModel", "Could not persist pruned setup marks: ${e.javaClass.simpleName}")
                    }
                }
                val detected = detector.detectAll(enabled).associateBy { it.slug }

                val displayList = KnownApps.all.map { app ->
                    val installed = app.slug in installedSlugs
                    val isEnabled = app.slug in enabled
                    val status = detected[app.slug]
                    val needsSetup = app.setupGuide != null && !prunedSettings.isSetupDone(app.slug)

                    val state = AppPresentation.resolveState(
                        installed = installed,
                        enabled = isEnabled,
                        running = status?.running,
                        needsSetup = needsSetup,
                    )

                    AppDisplayInfo(app = app, state = state, status = status)
                }

                // Problems first. This used to sort by AppState.ordinal, which is
                // the enum's declaration order -- RUNNING first -- so the apps that
                // were fine took the top of the screen and anything STOPPED was
                // pushed below them.
                AppPresentation.sortForDashboard(displayList)
            }
            // If this job was cancelled while IO work ran, don't write stale results
            coroutineContext.ensureActive()
            _apps.value = result
            _summary.value = AppPresentation.summarise(result)
            checkPermissions()
            _lastScanDay.value = LocalDate.now().toEpochDay()
        } finally {
            if (refreshGeneration == gen) _isRefreshing.value = false
        }
    }

    private fun firstInstallTimesFor(ctx: Context, installedSlugs: Set<String>): Map<String, Long> {
        val pm = ctx.packageManager
        val out = HashMap<String, Long>()
        for (slug in installedSlugs) {
            val app = KnownApps.bySlug[slug] ?: continue
            if (app.setupGuide == null) continue
            val ts = app.packages.mapNotNull { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0).firstInstallTime }.getOrNull()
            }.maxOrNull()
            if (ts != null && ts > 0L) out[slug] = ts
        }
        return out
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        viewModelScope.launch {
            SettingsStore.update(getApplication(), transform)
        }
    }

    private val _pairResult = MutableStateFlow(PairResult.NONE)

    /** What the last connection test said; NONE until one runs or after the fields change. */
    val pairResult: StateFlow<PairResult> = _pairResult.asStateFlow()

    /** Each result as it arrives, for the form to scroll to and read out once. It waits here until a form shows. */
    private val newResults = Channel<PairResult>(Channel.CONFLATED)
    val newPairResults: Flow<PairResult> = newResults.receiveAsFlow()

    private fun show(result: PairResult) {
        _pairResult.value = result
        newResults.trySend(result)
    }

    private fun clearResult() {
        _pairResult.value = PairResult.NONE
        newResults.tryReceive()
    }

    private var testJob: Job? = null

    /** The fields changed: any result, even one still on its way, is about other details. */
    fun clearPairResult() {
        testJob?.cancel()
        clearResult()
    }

    /**
     * Save the typed server details and send one real report with them. This is
     * the only place the address and key are saved: typing saves nothing, so no
     * report goes to a half-typed address, and the report disclosure shown
     * before a new address always comes first.
     *
     * A real report rather than a ping, so "Connected" means exactly what the
     * 15-minute schedule will do: same URL policy, same key, same enrollment.
     */
    fun testConnection(url: String, key: String, uiKey: String = "") {
        testJob?.cancel()
        testJob = viewModelScope.launch {
            if (url.isNotBlank() && !ServerUrlPolicy.allowsToken(url)) {
                show(PairResult.URL_REFUSED)
                return@launch
            }
            show(PairResult.TESTING)
            val app = getApplication<Application>()
            try {
                saveServer(url, key, uiKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MainViewModel", "Could not save the server details: ${e.javaClass.simpleName}")
                show(PairResult.SAVE_FAILED)
                return@launch
            }
            val outcome = withContext(Dispatchers.IO) { Heartbeat.sendOnce(app) }
            // An edit while the report was out cancelled this job: its answer is
            // about details that are no longer in the fields, so it is not shown.
            coroutineContext.ensureActive()
            show(pairResultOf(outcome))
        }
    }

    /**
     * Send one report with the SAVED server details and show what the server
     * said, as [testConnection] does, but save nothing first: the home screen's
     * Check connection asks about what the 15-minute reports use, so it must
     * not rewrite what is stored.
     */
    fun checkSaved() {
        testJob?.cancel()
        testJob = viewModelScope.launch {
            show(PairResult.TESTING)
            val outcome = withContext(Dispatchers.IO) { Heartbeat.sendOnce(getApplication()) }
            // An edit while the report was out cancelled this job: its answer is
            // about details that are no longer in the fields, so it is not shown.
            coroutineContext.ensureActive()
            show(pairResultOf(outcome))
        }
    }

    private suspend fun saveServer(url: String, key: String, uiKey: String) {
        val app = getApplication<Application>()
        // The startup read must see the settings from before this save.
        Heartbeat.awaitStartupRead()
        SettingsStore.update(app) { it.withServerUrl(url.trim()).withApiKey(key.trim()).withUiKey(uiKey) }
        Heartbeat.matchServer(app, url.trim(), FleetPin.normalise(uiKey))
    }

    /**
     * Leave onboarding. With a server, the details were saved by the connection
     * test that let Finish show, so nothing else is saved here. Without one, the
     * server details are cleared.
     */
    fun finishSetup(keepServer: Boolean) {
        testJob?.cancel()
        viewModelScope.launch {
            if (keepServer) {
                SettingsStore.update(getApplication()) { it.copy(setupCompleted = true) }
            } else {
                SettingsStore.update(getApplication()) { it.copy(serverUrl = "", apiKey = "", workerKey = "", uiKey = "", setupCompleted = true) }
                Heartbeat.matchServer(getApplication(), "", "")
            }
            clearResult()
        }
    }

    private fun checkPermissions() {
        val ctx = getApplication<Application>()

        val flat = SystemSettings.Secure.getString(
            ctx.contentResolver,
            "enabled_notification_listeners",
        ) ?: ""
        val myComponent = ComponentName(ctx, AppNotificationListener::class.java).flattenToString()
        _hasNotificationAccess.value = myComponent in flat

        val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        _hasUsageAccess.value = if (appOps != null) {
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    ctx.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    ctx.packageName,
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } else {
            false
        }

        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        _hasBatteryOptOut.value = pm?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false
    }
}
