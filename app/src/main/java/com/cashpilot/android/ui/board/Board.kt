package com.cashpilot.android.ui.board

import androidx.annotation.DrawableRes
import com.cashpilot.android.R
import com.cashpilot.android.model.AppCategory
import com.cashpilot.android.model.AppSetupGuide
import com.cashpilot.android.model.Earnings
import com.cashpilot.android.model.InstallSource
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.PayoutType
import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.Heartbeat
import com.cashpilot.android.ui.AppDisplayInfo
import com.cashpilot.android.ui.AppState
import com.cashpilot.android.ui.EarningsPresentation
import com.cashpilot.android.util.FleetPin
import com.cashpilot.android.util.FormatUtils
import com.cashpilot.android.util.ServerUrlPolicy
import java.net.URI

/**
 * Everything the screens say, decided outside Compose.
 *
 * The screens only lay out what this file returns: which sentence leads the
 * home screen, which colour it gets, what goes in the task list and in which
 * order, how old a report reads. Each of those is a claim to the user, and as
 * plain functions they are unit tests (BoardTest) instead of something only a
 * screenshot could show.
 *
 * Time is passed in as [Board.now], never read from the clock here, so the same
 * input always gives the same words. That is also what keeps the screen goldens
 * stable from one day to the next.
 */

/** How a line should be coloured. The theme turns this into a colour. */
enum class Tone { OK, WARN, BAD, INFO, MUTED }

enum class ServerState {
    /** No server, or no key. A supported way to use the app, not an error. */
    NONE,

    /** An http:// address on the public internet. The key is never sent there. */
    NEEDS_HTTPS,
    OK,

    /** The last report went through, but none has gone out for over [LATE_AFTER_MS]. */
    LATE,

    /** The last report did not get through: no answer, or the server refused it. */
    FAILING,
}

/** Four missed 15-minute periods: past what Android's normal deferral explains. */
const val LATE_AFTER_MS = 60 * 60 * 1000L

/** Wait a full 24h after the user marks setup Done before offering a low-upload hint. */
const val LOW_UPLOAD_HINT_AFTER_MS = 24 * 60 * 60 * 1000L

/** Less than 1 KB uploaded in 24 h counts as almost nothing uploaded. */
const val LOW_UPLOAD_THRESHOLD_BYTES = 1024L

data class AppRow(
    val slug: String,
    val name: String,
    val packageName: String,
    val state: AppState,
    val lastActive: Long?,
    val bytes24h: Long,
    /** Null means the server has never read this provider. Not zero. */
    val usd: Double?,
    /** The provider reports one balance for the whole account, not this phone. */
    val shared: Boolean,
    val referralUrl: String?,
    /** The provider's own download page or direct APK URL, for an app outside Google Play. */
    val downloadUrl: String? = null,
    /** False when detection has no reading for this app (switched off, or no access): its data use and last-opened time are unknown, not zero. */
    val measured: Boolean = true,
    val category: AppCategory = AppCategory.BANDWIDTH,
    val installSource: InstallSource = InstallSource.GOOGLE_PLAY,
    val payoutType: PayoutType = PayoutType.CASH,
    @DrawableRes val logoRes: Int = 0,
    /** Every package that counts as this app, in the order Open tries them. */
    val packages: List<String> = listOf(packageName),
    /** Bytes uploaded in the last 24 hours, for the optional post-setup low-upload hint. */
    val tx24h: Long = 0L,
    /** Verified extra in-app setup guide, or null if none is needed. */
    val setupGuide: AppSetupGuide? = null,
    /** Epoch millis when the user tapped Done on [setupGuide], or null if not marked done. */
    val setupDoneAt: Long? = null,
) {
    val setupStepCount: Int get() = setupGuide?.steps?.size ?: 1
}

data class Board(
    val apps: List<AppRow>,
    val server: ServerState,
    val host: String,
    val lastReport: Long,
    val total: Double?,
    val windowDays: Int,
    val earningsAsOf: Long,
    /** Decided by [EarningsPresentation]: no server, nothing read, or a figure. */
    val earningsMode: EarningsPresentation.Mode,
    /** A figure that may be out of date. Never true without a figure. */
    val stale: Boolean,
    val notif: Boolean,
    val usage: Boolean,
    val battery: Boolean,
    val now: Long,
) {
    /** Installed and switched on: the apps the board is about. */
    val watched get() = apps.filter { it.state != AppState.NOT_INSTALLED && it.state != AppState.DISABLED }
    val running get() = watched.filter { it.state == AppState.RUNNING }
    val stopped get() = watched.filter { it.state == AppState.STOPPED }
    val needsSetup get() = watched.filter { it.state == AppState.NEEDS_SETUP }
    val unknown get() = watched.filter { it.state == AppState.UNKNOWN }
    val notInstalled get() = apps.filter { it.state == AppState.NOT_INSTALLED }
    val installed get() = apps.filter { it.state != AppState.NOT_INSTALLED }

    /** Settings, Apps to watch: by name only, so a switch never moves the rows under the user's finger. */
    val switches get() = installed.sortedBy { it.name.lowercase() }

    /**
     * Neither permission, so the home screen has nothing true to show. A
     * force-stopped app is the exception: Android tells that without either.
     */
    val blind get() = !notif && !usage && stopped.isEmpty()

    /** Both accesses: an app that still reads unknown gave no clear sign, and no access will change that. */
    val seesAll get() = notif && usage
    val paired get() = server != ServerState.NONE
    val anyShared get() = watched.any { it.shared && it.usd != null }
    val withoutReading get() = watched.filter { it.usd == null }

    companion object {
        fun from(
            apps: List<AppDisplayInfo>,
            settings: Settings,
            lastHeartbeat: Long,
            heartbeatFailed: Boolean,
            earnings: Earnings?,
            earningsAsOf: Long,
            notif: Boolean,
            usage: Boolean,
            battery: Boolean,
            now: Long,
        ): Board {
            val url = settings.serverUrl.trim()
            val configured = url.isNotBlank() && settings.activeKey.isNotBlank()
            return Board(
                apps = apps.map { info ->
                    val p = earnings?.platforms?.firstOrNull { it.slug == info.app.slug }
                    AppRow(
                        slug = info.app.slug,
                        name = info.app.displayName,
                        packageName = info.app.packageName,
                        state = info.state,
                        lastActive = info.status?.lastActive?.let(FormatUtils::parseIso)?.takeIf { it > 0 },
                        bytes24h = (info.status?.netTx24h ?: 0) + (info.status?.netRx24h ?: 0),
                        usd = p?.usd,
                        shared = p?.sharedWithOtherWorkers == true,
                        referralUrl = info.app.referralUrl,
                        downloadUrl = info.app.downloadUrl,
                        measured = info.status != null,
                        category = info.app.category,
                        installSource = info.app.installSource,
                        payoutType = info.app.payoutType,
                        logoRes = info.app.logoRes,
                        packages = info.app.packages,
                        tx24h = info.status?.netTx24h ?: 0L,
                        setupGuide = info.app.setupGuide,
                        setupDoneAt = settings.setupDoneAt[info.app.slug],
                    )
                },
                server = when {
                    !configured -> ServerState.NONE
                    !ServerUrlPolicy.allowsToken(url) -> ServerState.NEEDS_HTTPS
                    heartbeatFailed -> ServerState.FAILING
                    lastHeartbeat > 0L && now - lastHeartbeat > LATE_AFTER_MS -> ServerState.LATE
                    else -> ServerState.OK
                },
                host = hostOf(url),
                lastReport = lastHeartbeat,
                total = earnings?.totalUsd,
                windowDays = earnings?.windowDays ?: 30,
                earningsAsOf = earningsAsOf,
                earningsMode = EarningsPresentation.mode(earnings, configured),
                stale = EarningsPresentation.isStale(earnings, configured, earningsAsOf, now),
                notif = notif,
                usage = usage,
                battery = battery,
                now = now,
            )
        }

        fun hostOf(url: String): String =
            runCatching { URI(url.trim()).host }.getOrNull()?.removeSurrounding("[", "]") ?: url.trim()
    }
}

// ---------------------------------------------------------------------------
// Words
// ---------------------------------------------------------------------------

object Words {
    fun money(s: Strings, usd: Double?): String = FormatUtils.formatPlatformEarnings(usd, s.locale)

    fun bytes(s: Strings, bytes: Long): String = FormatUtils.formatBytes(bytes, s.locale) { n, unit ->
        s.get(
            when (unit) {
                FormatUtils.ByteUnit.B -> R.string.bytes_b
                FormatUtils.ByteUnit.KB -> R.string.bytes_kb
                FormatUtils.ByteUnit.MB -> R.string.bytes_mb
                FormatUtils.ByteUnit.GB -> R.string.bytes_gb
            },
            n,
        )
    }

    /** How long ago, in whole units: what [ago] and [forHowLong] both count in. */
    private sealed interface Age {
        data object Never : Age
        data object JustNow : Age
        data object Yesterday : Age
        data class Minutes(val n: Int) : Age
        data class Hours(val n: Int) : Age
        data class Days(val n: Int) : Age
    }

    private fun age(millis: Long?, now: Long): Age {
        if (millis == null || millis <= 0L) return Age.Never
        val d = ((now - millis) / 1000).coerceAtLeast(0)
        return when {
            d < 60 -> Age.JustNow
            d < 3600 -> Age.Minutes((d / 60).toInt())
            d < 86_400 -> Age.Hours((d / 3600).toInt())
            d < 2 * 86_400 -> Age.Yesterday
            else -> Age.Days((d / 86_400).toInt())
        }
    }

    fun ago(s: Strings, millis: Long?, now: Long): String = when (val a = age(millis, now)) {
        Age.Never -> s.get(R.string.ago_never)
        Age.JustNow -> s.get(R.string.ago_just_now)
        Age.Yesterday -> s.get(R.string.ago_yesterday)
        is Age.Minutes -> s.plural(R.plurals.ago_minutes, a.n, a.n)
        is Age.Hours -> s.plural(R.plurals.ago_hours, a.n, a.n)
        is Age.Days -> s.plural(R.plurals.ago_days, a.n, a.n)
    }

    /** "for 25 min", "for 3 h": how long something has been wrong. */
    fun forHowLong(s: Strings, millis: Long?, now: Long): String = when (val a = age(millis, now)) {
        Age.Never -> s.get(R.string.for_yet)
        Age.JustNow -> s.get(R.string.for_a_moment)
        Age.Yesterday -> s.get(R.string.since_yesterday)
        is Age.Minutes -> s.plural(R.plurals.for_minutes, a.n, a.n)
        is Age.Hours -> s.plural(R.plurals.for_hours, a.n, a.n)
        is Age.Days -> s.plural(R.plurals.for_days, a.n, a.n)
    }

    /** The last four characters of the key, the rest as dots. Never more. */
    fun maskKey(s: Strings, key: String): String = when {
        key.isBlank() -> s.get(R.string.not_set)
        key.length <= 8 -> "••••"
        else -> "•••• •••• " + key.takeLast(4)
    }

    /** The well-known apps the welcome screen names, and how many more there are. */
    fun supportedSample(s: Strings): String {
        // The best-known four this build watches: Honeygain and EarnApp are only in the sideload build.
        val names = listOf("honeygain", "earnapp", "grass", "mysterium", "bytelixir", "wipter")
            .mapNotNull { KnownApps.bySlug[it]?.displayName }
            .take(4)
        val more = KnownApps.all.size - names.size
        return s.plural(R.plurals.supported_sample, more, names.joinToString(s.get(R.string.list_separator)), more)
    }

    /** The supported apps, by name, for the disclosures. */
    fun supportedNames(s: Strings): String =
        s.get(R.string.supported_names, KnownApps.all.joinToString(s.get(R.string.list_separator)) { it.displayName })
}

fun Board.ago(s: Strings, millis: Long?) = Words.ago(s, millis, now)

fun AppRow.stateWord(s: Strings, now: Long): String = when (state) {
    AppState.RUNNING -> s.get(R.string.state_running)
    AppState.STOPPED -> lastActive?.let { s.get(R.string.state_stopped_last_opened, Words.ago(s, it, now)) } ?: s.get(R.string.state_stopped)
    AppState.NEEDS_SETUP -> s.plural(R.plurals.state_needs_setup, setupStepCount, setupStepCount)
    AppState.UNKNOWN -> s.get(R.string.state_unknown)
    AppState.DISABLED -> s.get(R.string.state_disabled)
    AppState.NOT_INSTALLED -> s.get(R.string.state_not_installed)
}

/** The second line of a board row. Data use is the last 24 hours, so it says so. */
fun AppRow.rowLine(s: Strings, now: Long): String =
    if (state == AppState.RUNNING && bytes24h > 0) s.get(R.string.row_running_data, Words.bytes(s, bytes24h)) else stateWord(s, now)

fun AppState.tone(): Tone = when (this) {
    AppState.RUNNING -> Tone.OK
    AppState.STOPPED -> Tone.BAD
    AppState.NEEDS_SETUP -> Tone.INFO
    AppState.UNKNOWN -> Tone.WARN
    AppState.DISABLED, AppState.NOT_INSTALLED -> Tone.MUTED
}

/**
 * Calm hint shown on the detail screen when the user marked setup Done at least
 * 24 hours ago, usage access is on, the app appears running, and almost nothing
 * (< 1 KB) was uploaded in the last 24 hours. Worded purely as a hint: quiet
 * networks can also carry little traffic, and VPN use can create traffic even
 * when providing is off.
 */
fun Board.showsLowUploadHint(a: AppRow): Boolean =
    a.setupGuide != null &&
        a.setupDoneAt != null &&
        a.state == AppState.RUNNING &&
        a.measured &&
        usage &&
        now - a.setupDoneAt >= LOW_UPLOAD_HINT_AFTER_MS &&
        a.tx24h < LOW_UPLOAD_THRESHOLD_BYTES

data class Line(val tone: Tone, val text: String)

/** The one line about the server, the same words on every screen that shows it. */
fun Board.serverLine(s: Strings): Line = when (server) {
    ServerState.NONE -> Line(Tone.MUTED, s.get(R.string.server_line_none))
    ServerState.NEEDS_HTTPS -> Line(Tone.WARN, s.get(R.string.server_line_needs_https, host))
    ServerState.OK -> if (lastReport <= 0L) {
        Line(Tone.MUTED, s.get(R.string.server_line_waiting, host))
    } else {
        Line(Tone.OK, s.get(R.string.server_line_ok, ago(s, lastReport)))
    }
    ServerState.LATE -> Line(Tone.WARN, s.get(R.string.server_line_late, ago(s, lastReport)))
    ServerState.FAILING -> if (lastReport <= 0L) {
        Line(Tone.WARN, s.get(R.string.server_line_failing_never, host))
    } else {
        Line(Tone.WARN, s.get(R.string.server_line_failing, host, Words.forHowLong(s, lastReport, now)))
    }
}

/** The headline of the status board: the answer to "is everything running?". */
data class Verdict(val tone: Tone, val count: Int?, val title: String, val sub: String)

fun Board.verdict(s: Strings): Verdict {
    val n = watched.size
    val all = if (n == 1) s.get(R.string.verdict_one_running) else s.plural(R.plurals.verdict_all_running, n, n)
    return when {
        n == 0 -> Verdict(Tone.MUTED, null, s.get(R.string.verdict_none_title), s.get(R.string.verdict_none_sub))
        stopped.isNotEmpty() -> Verdict(
            Tone.BAD, stopped.size, s.plural(R.plurals.verdict_stopped_title, n, stopped.size, n),
            s.get(R.string.verdict_stopped_sub),
        )
        needsSetup.isNotEmpty() -> Verdict(
            Tone.INFO,
            needsSetup.size,
            if (needsSetup.size == 1) {
                s.get(R.string.verdict_setup_one_title, needsSetup.first().name)
            } else {
                s.plural(R.plurals.verdict_setup_title, n, needsSetup.size, n)
            },
            s.get(R.string.verdict_setup_sub),
        )
        unknown.isNotEmpty() -> Verdict(
            Tone.WARN, null, s.plural(R.plurals.verdict_unknown_title, n, running.size, n),
            s.plural(if (seesAll) R.plurals.verdict_unsure_sub else R.plurals.verdict_unknown_sub, unknown.size, unknown.size),
        )
        server == ServerState.FAILING || server == ServerState.NEEDS_HTTPS ->
            Verdict(Tone.WARN, null, all, s.get(R.string.verdict_server_sub))
        server == ServerState.LATE ->
            Verdict(Tone.WARN, null, all, s.get(R.string.verdict_late_sub, Words.forHowLong(s, lastReport, now)))
        else -> Verdict(Tone.OK, null, all, s.get(R.string.verdict_ok_sub))
    }
}

enum class TaskKind { STOPPED_APP, SERVER, NOTIFICATIONS, USAGE, BATTERY }

data class Task(val kind: TaskKind, val tone: Tone, val title: String, val body: String, val action: String, val slug: String? = null)

/**
 * Everything that needs the user, most urgent first: stopped apps (by name:
 * Android tells us when an app was last opened, never when it stopped), then
 * the server, then missing access, then battery. Battery optimisation only
 * delays reports, so without a server there is nothing to warn about.
 *
 * Both accesses missing is the blind screen, not a pair of tasks.
 */
fun Board.tasks(s: Strings): List<Task> {
    val out = mutableListOf<Task>()
    stopped.sortedBy { it.name }.forEach {
        out += Task(
            TaskKind.STOPPED_APP, Tone.BAD,
            s.get(R.string.task_stopped_title, it.name),
            s.get(R.string.task_stopped_body), s.get(R.string.action_open_app, it.name), it.slug,
        )
    }
    val check = s.get(R.string.action_check_connection)
    when (server) {
        ServerState.FAILING -> out += Task(
            TaskKind.SERVER, Tone.WARN, s.get(R.string.task_failing_title),
            if (lastReport <= 0L) {
                s.get(R.string.task_failing_body_never, host)
            } else {
                s.get(R.string.task_failing_body, host, Words.forHowLong(s, lastReport, now))
            },
            check,
        )
        ServerState.LATE -> out += Task(
            TaskKind.SERVER, Tone.WARN, s.get(R.string.task_late_title),
            s.get(R.string.task_late_body, Words.forHowLong(s, lastReport, now)),
            check,
        )
        ServerState.NEEDS_HTTPS -> out += Task(
            TaskKind.SERVER, Tone.WARN, s.get(R.string.task_https_title),
            s.get(R.string.task_https_body, host),
            s.get(R.string.action_fix_address),
        )
        else -> Unit
    }
    if (!blind && !notif) {
        out += Task(TaskKind.NOTIFICATIONS, Tone.BAD, s.get(R.string.task_notif_title), s.get(R.string.task_notif_body), s.get(R.string.action_turn_on))
    }
    if (!blind && !usage) {
        out += Task(TaskKind.USAGE, Tone.WARN, s.get(R.string.task_usage_title), s.get(R.string.task_usage_body), s.get(R.string.action_turn_on))
    }
    if (paired && !battery) {
        out += Task(
            TaskKind.BATTERY, Tone.WARN, s.get(R.string.task_battery_title),
            s.get(R.string.task_battery_body),
            s.get(R.string.action_open_battery),
        )
    }
    return out
}

/**
 * What the home screen shows above the app list.
 *
 * Two or more problems: the ordered list, so the user works top to bottom.
 * One stopped app: nothing extra, its row already carries the Open button.
 * One other problem: that one card on its own.
 */
fun Board.tasksToShow(s: Strings): List<Task> {
    val all = tasks(s)
    return when {
        all.size >= 2 -> all
        all.size == 1 && all[0].kind != TaskKind.STOPPED_APP -> all
        else -> emptyList()
    }
}

/** The earnings strip: label, value and whether the value is a real figure. */
data class EarningsLine(val label: String, val value: String, val isFigure: Boolean, val staleNote: String?)

fun Board.earningsLine(s: Strings): EarningsLine {
    val label = s.plural(R.plurals.earnings_label, windowDays, windowDays)
    return when (earningsMode) {
        EarningsPresentation.Mode.NEEDS_SERVER -> EarningsLine(label, s.get(R.string.earnings_needs_server), false, null)
        EarningsPresentation.Mode.NOTHING_READ -> EarningsLine(label, s.get(R.string.nothing_read_yet), false, null)
        EarningsPresentation.Mode.FIGURE ->
            EarningsLine(label, Words.money(s, total), true, if (stale) s.get(R.string.earnings_from, ago(s, earningsAsOf)) else null)
    }
}

/** Data use and last-opened time: only real readings, which need usage access and a detected app. */
fun Board.measuredUse(s: Strings, a: AppRow): Pair<String, String> =
    if (a.measured && usage) {
        Words.bytes(s, a.bytes24h) to ago(s, a.lastActive)
    } else {
        s.get(R.string.not_measured) to s.get(R.string.not_measured)
    }

/**
 * The footnotes under the earnings strip: one for figures that are a whole
 * account's balance, not this phone's, and one for providers with no reading.
 */
fun Board.footnotes(s: Strings): List<String> = buildList {
    if (earningsMode == EarningsPresentation.Mode.FIGURE && anyShared) add(s.get(R.string.shared_footnote))
    if (paired && withoutReading.isNotEmpty()) add(s.get(R.string.no_reading_note))
}

/** The value in the app detail's earnings row, starred when it is a whole account. */
fun Board.appEarnings(s: Strings, a: AppRow): String = when {
    !paired -> s.get(R.string.app_earnings_needs_server)
    !EarningsPresentation.showsPerAppEarnings(a.state) -> "—"
    a.usd == null -> s.get(R.string.nothing_read_yet)
    a.shared -> s.get(R.string.app_earnings_shared, Words.money(s, a.usd))
    else -> Words.money(s, a.usd)
}

/**
 * The figure at the end of a home row: what [appEarnings] says on the detail
 * screen, shortened to fit a row. [text] is what the row shows and [spoken] is
 * what TalkBack reads, because a bare "—" means nothing out loud.
 *
 * Null when no figure belongs on the row: no server (the strip under the rows
 * already asks for one), or an app whose state carries no figure. The row and
 * the detail screen use one rule, so they can never disagree.
 */
data class RowMoney(val text: String, val spoken: String, val isFigure: Boolean)

fun Board.rowMoney(s: Strings, a: AppRow): RowMoney? = when {
    !paired || !EarningsPresentation.showsPerAppEarnings(a.state) -> null
    // A missing reading is not zero. The footnote under the strip says so.
    a.usd == null -> RowMoney("—", s.get(R.string.nothing_read_yet), isFigure = false)
    // The star means nothing out loud, so a whole-account figure says so in words.
    a.shared -> RowMoney(appEarnings(s, a), s.get(R.string.row_figure_shared_spoken, Words.money(s, a.usd)), isFigure = true)
    else -> appEarnings(s, a).let { RowMoney(it, it, isFigure = true) }
}

/** The Server row at the top of Settings. */
fun Board.serverSetting(s: Strings): Line = when (server) {
    ServerState.NONE -> Line(Tone.MUTED, s.get(R.string.settings_server_none))
    ServerState.NEEDS_HTTPS -> Line(Tone.WARN, s.get(R.string.settings_server_needs_https))
    ServerState.FAILING -> Line(
        Tone.WARN,
        if (lastReport <= 0L) s.get(R.string.settings_server_failing_never) else s.get(R.string.settings_server_failing, ago(s, lastReport)),
    )
    ServerState.LATE -> Line(Tone.WARN, s.get(R.string.settings_server_late, ago(s, lastReport)))
    ServerState.OK -> if (lastReport <= 0L) {
        Line(Tone.MUTED, s.get(R.string.settings_server_waiting))
    } else {
        Line(Tone.OK, s.get(R.string.settings_server_ok, ago(s, lastReport)))
    }
}

// ---------------------------------------------------------------------------
// Pairing: what a connection test says.
// ---------------------------------------------------------------------------

enum class PairResult { NONE, TESTING, OK, KEY_REFUSED, UNREACHABLE, URL_REFUSED, REJECTED, NOT_CASHPILOT, SAVE_FAILED, PIN_INVALID, PIN_REFUSED }

fun pairResultOf(outcome: Heartbeat.Outcome): PairResult = when (outcome) {
    Heartbeat.Outcome.SENT -> PairResult.OK
    Heartbeat.Outcome.KEY_REFUSED -> PairResult.KEY_REFUSED
    Heartbeat.Outcome.UNREACHABLE -> PairResult.UNREACHABLE
    Heartbeat.Outcome.URL_REFUSED -> PairResult.URL_REFUSED
    Heartbeat.Outcome.REJECTED -> PairResult.REJECTED
    Heartbeat.Outcome.NOT_CASHPILOT -> PairResult.NOT_CASHPILOT
    Heartbeat.Outcome.NOT_CONFIGURED -> PairResult.NONE
    Heartbeat.Outcome.SAVE_FAILED -> PairResult.SAVE_FAILED
    Heartbeat.Outcome.PIN_INVALID -> PairResult.PIN_INVALID
    Heartbeat.Outcome.PIN_REFUSED -> PairResult.PIN_REFUSED
}

data class PairMessage(val tone: Tone, val title: String, val body: String)

/** What is wrong with a typed server key, or null when it is empty or usable. */
enum class UiKeyIssue { INVALID, NEEDS_HTTPS }

/**
 * The server key field's state. Empty is fine: the key is optional. A key that
 * is not 64 hex characters is [UiKeyIssue.INVALID]. A valid key with an address
 * that is not https:// is [UiKeyIssue.NEEDS_HTTPS], because the pin is checked
 * only in a TLS handshake.
 */
fun uiKeyIssue(url: String, uiKey: String): UiKeyIssue? = when {
    uiKey.isBlank() -> null
    FleetPin.parseEndpointId(uiKey) == null -> UiKeyIssue.INVALID
    url.isNotBlank() && !url.trim().startsWith("https://", ignoreCase = true) -> UiKeyIssue.NEEDS_HTTPS
    else -> null
}

fun pairMessage(s: Strings, result: PairResult, host: String, deviceName: String): PairMessage? = when (result) {
    PairResult.NONE -> null
    PairResult.TESTING -> PairMessage(Tone.MUTED, s.get(R.string.testing), s.get(R.string.pair_testing_body, host))
    PairResult.OK -> PairMessage(Tone.OK, s.get(R.string.pair_ok_title), s.get(R.string.pair_ok_body, deviceName))
    PairResult.KEY_REFUSED -> PairMessage(Tone.BAD, s.get(R.string.pair_key_refused_title), s.get(R.string.pair_key_refused_body))
    PairResult.UNREACHABLE -> PairMessage(Tone.BAD, s.get(R.string.pair_unreachable_title, host), s.get(R.string.pair_unreachable_body))
    PairResult.URL_REFUSED -> PairMessage(Tone.BAD, s.get(R.string.pair_url_refused_title), s.get(R.string.server_address_hint))
    PairResult.REJECTED -> PairMessage(Tone.BAD, s.get(R.string.pair_rejected_title), s.get(R.string.pair_rejected_body))
    PairResult.NOT_CASHPILOT -> PairMessage(Tone.BAD, s.get(R.string.pair_not_cashpilot_title, host), s.get(R.string.pair_not_cashpilot_body))
    PairResult.SAVE_FAILED -> PairMessage(Tone.BAD, s.get(R.string.pair_save_failed_title), s.get(R.string.pair_save_failed_body))
    PairResult.PIN_INVALID -> PairMessage(Tone.BAD, s.get(R.string.ui_key), s.get(R.string.ui_key_invalid))
    PairResult.PIN_REFUSED -> PairMessage(Tone.BAD, s.get(R.string.pair_pin_refused_title, host), s.get(R.string.pair_pin_refused_body))
}

// ---------------------------------------------------------------------------
// Supported apps screen: sections, deterministic sort, and row subtitles.
// ---------------------------------------------------------------------------

enum class SupportedSectionKind { INSTALLED, BANDWIDTH, DEPIN, SMS }

data class SupportedSection(val kind: SupportedSectionKind, val rows: List<AppRow>)

fun PayoutType.sortRank(): Int = when (this) {
    PayoutType.CASH -> 0
    PayoutType.CASH_AND_CRYPTO -> 1
    PayoutType.CRYPTO -> 2
    PayoutType.TOKEN_SEASONS -> 3
    PayoutType.POINTS_PRELAUNCH -> 4
    PayoutType.TESTNET_POINTS -> 5
}

/**
 * Groups rows for [SupportedAppsScreen], omitting empty sections.
 * When [all] is true and installed apps exist, an Installed section comes first.
 * Uninstalled apps are grouped by category and sorted cash/direct first, then by name.
 */
fun Board.supportedSections(all: Boolean): List<SupportedSection> = buildList {
    val rows = if (all) apps else notInstalled.ifEmpty { apps }
    if (all) {
        val installedRows = rows.filter { it.state != AppState.NOT_INSTALLED }
            .sortedBy { it.name.lowercase() }
        if (installedRows.isNotEmpty()) {
            add(SupportedSection(SupportedSectionKind.INSTALLED, installedRows))
        }
    }
    val remaining = if (all) rows.filter { it.state == AppState.NOT_INSTALLED } else rows
    val byCategory = remaining.groupBy { it.category }
    val order = listOf(
        AppCategory.BANDWIDTH to SupportedSectionKind.BANDWIDTH,
        AppCategory.DEPIN to SupportedSectionKind.DEPIN,
        AppCategory.SMS to SupportedSectionKind.SMS,
    )
    for ((cat, kind) in order) {
        val list = byCategory[cat].orEmpty()
            .sortedWith(compareBy<AppRow>({ it.payoutType.sortRank() }, { it.name.lowercase() }))
        if (list.isNotEmpty()) add(SupportedSection(kind, list))
    }
}

fun AppRow.supportedSubtitle(s: Strings): String {
    val payout = s.get(
        when (payoutType) {
            PayoutType.CASH -> R.string.payout_cash
            PayoutType.CASH_AND_CRYPTO -> R.string.payout_cash_and_crypto
            PayoutType.CRYPTO -> R.string.payout_crypto
            PayoutType.TOKEN_SEASONS -> R.string.payout_token_seasons
            PayoutType.POINTS_PRELAUNCH -> R.string.payout_points_prelaunch
            PayoutType.TESTNET_POINTS -> R.string.payout_testnet_points
        },
    )
    val source = s.get(
        when (installSource) {
            InstallSource.GOOGLE_PLAY -> R.string.source_google_play
            InstallSource.DIRECT_APK -> R.string.source_direct_apk
            InstallSource.PROVIDER_SITE -> R.string.source_provider_site
        },
    )
    return if (category == AppCategory.SMS) {
        s.get(R.string.supported_subtitle_sms, payout, s.get(R.string.supported_sim_required), source)
    } else {
        s.get(R.string.supported_subtitle, payout, source)
    }
}
