package com.cashpilot.android.ui.board

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.cashpilot.android.BuildConfig
import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.AppNotificationListener
import com.cashpilot.android.service.PhoneIdentity
import com.cashpilot.android.ui.MainViewModel
import com.cashpilot.android.util.FleetPin
import com.cashpilot.android.util.ServerUrlPolicy
import kotlinx.coroutines.delay


/**
 * The app: onboarding until setup is done, then the board and the screens it
 * leads to. Navigation is a small saved stack of route strings; four screens
 * and one level of depth need nothing more.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardApp(vm: MainViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val apps by vm.apps.collectAsState()
    val notif by vm.hasNotificationAccess.collectAsState()
    val usage by vm.hasUsageAccess.collectAsState()
    val battery by vm.hasBatteryOptOut.collectAsState()
    val lastHeartbeat by vm.lastHeartbeat.collectAsState()
    val failed by vm.lastHeartbeatFailed.collectAsState()
    val earnings by vm.earnings.collectAsState()
    val earningsAsOf by vm.earningsAsOf.collectAsState()
    val pair by vm.pairResult.collectAsState()
    // Connected quotes the name the last accepted report carried, scheduled
    // ones included. The settings may already name the phone otherwise: a reply
    // that moved the worker to the install id drops the old name, but Fleet
    // shows it until the next report.
    val reportedName by vm.reportedName.collectAsState()
    val refreshing by vm.isRefreshing.collectAsState()

    val stack = rememberSaveable(saver = listSaver<SnapshotStateList<String>, String>({ it.toList() }, { it.toMutableStateList() })) {
        mutableStateListOf(HOME)
    }
    // The picked language, read again after each pick; AppCompat is the source of truth.
    var language by remember { mutableStateOf(Languages.current()) }
    var demo by rememberSaveable { mutableStateOf(false) }
    var step by rememberSaveable { mutableStateOf(0) }

    // The server fields as typed. Typing saves nothing: only a connection test
    // saves them. Filled from storage once, and never after the user has typed
    // in that field, so a slow DataStore read cannot overwrite the newer input.
    var url by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("") }
    var urlSynced by rememberSaveable { mutableStateOf(false) }
    var keySynced by rememberSaveable { mutableStateOf(false) }
    var uiKey by rememberSaveable { mutableStateOf("") }
    var uiKeySynced by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(settings.serverUrl) {
        if (!urlSynced && settings.serverUrl.isNotEmpty()) { url = settings.serverUrl; urlSynced = true }
    }
    LaunchedEffect(settings.apiKey) {
        if (!keySynced && settings.apiKey.isNotEmpty()) { key = settings.apiKey; keySynced = true }
    }
    LaunchedEffect(settings.uiKey) {
        if (!uiKeySynced && settings.uiKey.isNotEmpty()) { uiKey = settings.uiKey; uiKeySynced = true }
    }

    // Ages and the stale-earnings label move while the screen stays open.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    val real = Board.from(apps, settings, lastHeartbeat, failed, earnings, earningsAsOf, notif, usage, battery, now)
    val board = if (demo) Demo.board(now) else real

    fun push(route: String) { stack.add(route) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    val actions = BoardActions(
        openApp = { if (!demo) openApp(context, it) },
        showApp = { push("$APP$it") },
        openSettings = { if (!demo) push(SETTINGS) },
        showSupported = { push(SUPPORTED) },
        showAllSupported = { push(SUPPORTED_ALL) },
        signUp = { if (!demo) signUp(context, it) },
        downloadApp = { if (!demo) downloadApp(context, it) },
        allowNotifications = { push(DISCLOSE + Access.NOTIFICATIONS.name) },
        allowUsage = { push(DISCLOSE + Access.USAGE.name) },
        openBattery = { openSystem(context, AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) },
        // Check what is saved, because that is what the 15-minute reports use,
        // and write nothing. An unsaved edit in the fields is kept and nothing
        // is sent: Settings opens, and the user decides with Test connection.
        checkServer = {
            push(SETTINGS)
            if (!hasDraft(url, urlSynced, key, keySynced, settings, uiKey, uiKeySynced)) vm.checkSaved()
        },
        startDemo = { demo = true; stack.clear(); stack.add(HOME) },
        toggleApp = { if (!demo) vm.toggleApp(it) },
        markSetupDone = { if (!demo) vm.markSetupDone(it) },
        resetSetupDone = { if (!demo) vm.resetSetupDone(it) },
    )
    val settingsActions = SettingsActions(
        onUrl = { url = it; urlSynced = true; vm.clearPairResult() },
        onKey = { key = it; keySynced = true; vm.clearPairResult() },
        onUiKey = { uiKey = it; uiKeySynced = true; vm.clearPairResult() },
        // An address that gets no reports yet gets the report disclosure first; the test runs from it.
        testConnection = { if (needsReportDisclosure(url, settings)) push(REPORT) else vm.testConnection(url, key, uiKey) },
        openUrl = { openUri(context, it) },
        openLanguage = { push(LANGUAGE) },
    )

    val route = stack.last()
    BackHandler(enabled = stack.size > 1 || demo || (!settings.setupCompleted && step > 0)) {
        when {
            stack.size > 1 -> pop()
            demo -> demo = false
            else -> step -= 1
        }
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (route.startsWith(DISCLOSE)) {
            val kind = Access.valueOf(route.removePrefix(DISCLOSE))
            DisclosureScreen(
                kind,
                onContinue = {
                    pop()
                    accessIntents(kind, context.packageName).any { open(context, it) }
                },
                onNotNow = { pop() },
            )
            return@Box
        }
        if (route == REPORT) {
            ReportDisclosureScreen(
                url.trim(),
                onContinue = { pop(); vm.testConnection(url, key, uiKey) },
                onNotNow = ::pop,
            )
            return@Box
        }
        if (!settings.setupCompleted && !demo) {
            when (step) {
                0 -> OnboardWelcome { step = 1 }
                1 -> OnboardPermissions(
                    notif, usage, battery,
                    actions.allowNotifications, actions.allowUsage, actions.openBattery,
                ) { step = 2 }
                else -> OnboardServer(
                    url, key, settingsActions.onUrl, settingsActions.onKey, pair, reportedName ?: PhoneIdentity.workerName(settings),
                    onTest = settingsActions.testConnection,
                    onFinish = { vm.finishSetup(keepServer = true) },
                    onSkip = { url = ""; key = ""; uiKey = ""; vm.finishSetup(keepServer = false) },
                    uiKey = uiKey,
                    onUiKey = settingsActions.onUiKey,
                    newResults = vm.newPairResults,
                )
            }
            return@Box
        }
        val screen: @Composable () -> Unit = {
            when {
                route == SETTINGS -> SettingsScreen(
                    board, ServerForm(url, key, settings.apiKey, pair, uiKey), BuildConfig.VERSION_NAME, reportedName ?: PhoneIdentity.workerName(settings),
                    language, actions, settingsActions, BuildConfig.SUPPORT_LINKS, vm.newPairResults, ::pop,
                )
                // A pick that changes the language recreates the activity, and the
                // saved stack brings the user back here in that language. A pick
                // that leaves it unchanged, such as Español on a Spanish phone,
                // recreates nothing, so `language` moves the check mark.
                route == LANGUAGE -> LanguageScreen(language, { tag -> Languages.pick(tag); language = Languages.current() }, ::pop)
                route == SUPPORTED -> SupportedAppsScreen(board, actions, onBack = ::pop)
                route == SUPPORTED_ALL -> SupportedAppsScreen(board, actions, all = true, onBack = ::pop)
                route.startsWith(APP) -> {
                    val row = board.apps.firstOrNull { it.slug == route.removePrefix(APP) }
                    when {
                        row != null -> AppDetailScreen(row, board, actions, ::pop)
                        // After process death the route is restored before the first
                        // detection lists the apps; only a finished list can say it is gone.
                        apps.isNotEmpty() -> LaunchedEffect(route) { pop() }
                    }
                }
                // Pull down to check every app again; it also checks on every return to the app.
                demo -> HomeScreen(board, actions)
                else -> {
                    if (!refreshing) HomeReview(board, vm)
                    PullToRefreshBox(isRefreshing = refreshing, onRefresh = vm::refreshStatuses) { HomeScreen(board, actions) }
                }
            }
        }
        if (demo) DemoFrame(onExit = { demo = false; stack.clear(); stack.add(HOME) }) { screen() } else screen()
    }
}

private const val HOME = "home"
private const val SETTINGS = "settings"
private const val LANGUAGE = "language"
private const val SUPPORTED = "supported"
private const val SUPPORTED_ALL = "supported/all"
private const val APP = "app/"
private const val DISCLOSE = "disclose/"
private const val REPORT = "report"

/**
 * Whether an HTTPS connection to [typed] needs the report disclosure first.
 * It does unless [typed] is the same server as the saved one and the saved settings
 * have a key, so that server already gets the scheduled reports. A new key for
 * such a server sends the same report to the same place, so it goes straight
 * to the test. A saved address with no key (version 1.1.0 saved the address as
 * it was typed) has never been sent a report, so it gets the disclosure.
 */
fun needsReportDisclosure(typed: String, saved: Settings): Boolean =
    ServerUrlPolicy.allowsToken(typed) && !(ServerUrlPolicy.sameServer(typed, saved.serverUrl) && saved.activeKey.isNotBlank())

/**
 * Whether the server fields hold an edit that is not saved. A field not yet
 * filled from storage holds no edit, and neither does a space at either end:
 * Test connection saves the fields trimmed, and the server key lowercase too.
 */
fun hasDraft(
    url: String,
    urlSynced: Boolean,
    key: String,
    keySynced: Boolean,
    saved: Settings,
    uiKey: String = "",
    uiKeySynced: Boolean = false,
): Boolean =
    (urlSynced && url.trim() != saved.serverUrl.trim()) || (keySynced && key.trim() != saved.apiKey.trim()) ||
        (uiKeySynced && FleetPin.normalise(uiKey) != saved.uiKey)

private fun openSystem(context: Context, action: String) {
    open(context, Intent(action))
}

private fun open(context: Context, intent: Intent): Boolean =
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

/**
 * Where Continue to Android settings goes for [kind], in the order tried: this
 * app's own switch where Android has a page for it (notification access from
 * Android 11, usage access from Android 10), then the list of every app. A
 * phone whose Settings has no such page has no activity for that intent, so
 * starting it fails and the list opens instead. Either way Android stays in
 * Settings after the switch; the step's text tells the user to press Back.
 * The API 30 constants are used only when [sdk], the running release by
 * default, is 30 or newer; lint cannot see that through the parameter.
 */
@SuppressLint("InlinedApi")
internal fun accessIntents(kind: Access, packageName: String, sdk: Int = Build.VERSION.SDK_INT): List<Intent> = when (kind) {
    Access.NOTIFICATIONS -> listOfNotNull(
        if (sdk >= Build.VERSION_CODES.R) {
            Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                AndroidSettings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(packageName, AppNotificationListener::class.java.name).flattenToString(),
            )
        } else {
            null
        },
        Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
    )
    Access.USAGE -> listOfNotNull(
        if (sdk >= Build.VERSION_CODES.Q) Intent(AndroidSettings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", packageName, null)) else null,
        Intent(AndroidSettings.ACTION_USAGE_ACCESS_SETTINGS),
    )
}

private fun openUri(context: Context, uri: String): Boolean = runCatching {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

/** Start the app itself, under the package that is installed. If it has no launcher entry, its system settings page, where Force stop and Open live. */
private fun openApp(context: Context, a: AppRow) {
    val pm = context.packageManager
    val launch = a.packages.firstNotNullOfOrNull(pm::getLaunchIntentForPackage)
    if (launch != null && runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    val installed = a.packages.firstOrNull { runCatching { pm.getApplicationInfo(it, 0) }.isSuccess } ?: a.packageName
    runCatching {
        context.startActivity(
            Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$installed"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * Where Download goes: the provider's official download page or direct APK when
 * distributed outside Google Play, otherwise the Play Store listing. Nowhere
 * for an app that has neither.
 */
internal fun downloadUris(a: AppRow): List<String> = when {
    a.downloadUrl != null -> listOf(a.downloadUrl)
    a.onPlayStore -> listOf(
        "market://details?id=${a.packageName}",
        "https://play.google.com/store/apps/details?id=${a.packageName}",
    )
    else -> emptyList()
}

/** Where Sign up goes: the provider's referral sign-up page, and nowhere else. */
internal fun signUpUris(a: AppRow): List<String> = listOfNotNull(a.referralUrl)

private fun signUp(context: Context, a: AppRow) {
    signUpUris(a).any { openUri(context, it) }
}

private fun downloadApp(context: Context, a: AppRow) {
    downloadUris(a).any { openUri(context, it) }
}
