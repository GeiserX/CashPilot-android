package com.cashpilot.android.ui

/**
 * The decisions the dashboard makes about an app, as pure functions.
 *
 * These live outside [MainViewModel] for two reasons.
 *
 * The first is testability without Android. [MainViewModel] is an
 * `AndroidViewModel` and needs an `Application`, so its logic could only be
 * covered by copying it into the test — which `AppStateResolutionTest` did,
 * commenting "this is the exact same when-expression used in production". A
 * copy cannot fail when production changes, so it verified the copy, not the
 * app. These functions are called by both now.
 *
 * The second is that ordering is a product decision worth stating explicitly
 * rather than leaving to an enum's declaration order — see [attentionRank].
 */
object AppPresentation {

    /**
     * Which state an app is in, given what the detectors could establish.
     *
     * Order matters: a package that is not installed cannot be running, and an
     * app the user switched off should not be reported as stopped — "stopped"
     * is a problem, "disabled" is a choice.
     *
     * `running == null` means the detectors could not tell, and it resolves to
     * [AppState.UNKNOWN] -- NOT to STOPPED.
     *
     * An earlier version mapped it to STOPPED and argued that silence about a
     * possibly-dead app was the worse failure. That reasoning was wrong once the
     * cause was traced: null arises when the permissions are denied, so every
     * app on such a device reported STOPPED and the screen stated as fact that
     * they had all died. The two need different answers because they need
     * different ACTIONS -- restart the app versus grant the permission.
     */
    fun resolveState(
        installed: Boolean,
        enabled: Boolean,
        running: Boolean?,
        needsSetup: Boolean = false,
    ): AppState = when {
        !installed -> AppState.NOT_INSTALLED
        !enabled -> AppState.DISABLED
        needsSetup -> AppState.NEEDS_SETUP
        running == true -> AppState.RUNNING
        running == false -> AppState.STOPPED
        else -> AppState.UNKNOWN
    }

    /**
     * Sort key for the dashboard: lower sorts first. **Problems lead.**
     *
     * The dashboard previously sorted by `AppState.ordinal`, which is the order
     * the enum happens to be declared in — RUNNING first. So the apps that were
     * fine occupied the top of the screen and the ones that had STOPPED were
     * pushed underneath them. On a two-column grid with eleven apps, a stopped
     * earner could sit below the fold on a phone, which is the one thing the
     * user opened the app to find out.
     *
     * Ranked by what the user can act on:
     *
     * | | | |
     * |---|---|---|
     * | 0 | [AppState.STOPPED]       | should be earning and is not — act now  |
     * | 1 | [AppState.UNKNOWN]       | cannot see it — grant the permission     |
     * | 2 | [AppState.RUNNING]       | working; confirmation is worth seeing    |
     * | 3 | [AppState.DISABLED]      | switched off deliberately                |
     * | 4 | [AppState.NOT_INSTALLED] | not on this device at all                |
     *
     * Deliberately NOT derived from the enum, so that reordering or inserting a
     * state cannot silently rearrange the screen. A new state must be given a
     * rank here, and [rankIsTotal] fails if one is forgotten.
     */
    fun attentionRank(state: AppState): Int = when (state) {
        AppState.STOPPED -> 0
        // Second: an app whose extra earning switch has not been marked done
        // will not earn even if Android sees it open or carrying VPN traffic.
        AppState.NEEDS_SETUP -> 1
        // Third: an unknown app MIGHT be fine, while a stopped or unconfigured
        // one needs the user's attention first.
        AppState.UNKNOWN -> 2
        AppState.RUNNING -> 3
        AppState.DISABLED -> 4
        AppState.NOT_INSTALLED -> 5
    }

    /**
     * Every state has a distinct rank. Guards against a new [AppState] being
     * given a duplicate rank, which would make the ordering depend on the
     * sort's stability rather than on this table.
     */
    fun rankIsTotal(): Boolean =
        AppState.entries.map(::attentionRank).toSet().size == AppState.entries.size

    /**
     * The dashboard order: problems first, then alphabetically within a rank.
     *
     * The secondary key matters more than it looks — without it, apps in the
     * same state come back in whatever order the detectors happened to return,
     * so the grid reshuffles under the user's thumb on every 30-second refresh.
     */
    fun sortForDashboard(apps: List<AppDisplayInfo>): List<AppDisplayInfo> =
        apps.sortedWith(compareBy({ attentionRank(it.state) }, { it.app.displayName.lowercase() }))

    /**
     * The header counts, derived from the same list the grid shows.
     *
     * Pure and here, rather than inline in [MainViewModel], for the reason that
     * keeps recurring: the ViewModel needs an Application, so a test cannot
     * drive it and instead RE-IMPLEMENTS the counting. A copy cannot fail when
     * production changes -- a control that removed the UNKNOWN tally from the
     * ViewModel left such a test perfectly green.
     *
     * Every state must land in exactly one bucket. When they do not, apps go
     * missing from the header entirely: that is how a device where nothing could
     * be seen reported "0 running, 0 stopped" and read as "nothing is earning".
     */
    fun summarise(apps: List<AppDisplayInfo>): FleetSummary = FleetSummary(
        running = apps.count { it.state == AppState.RUNNING },
        stopped = apps.count { it.state == AppState.STOPPED },
        notInstalled = apps.count { it.state == AppState.NOT_INSTALLED },
        disabled = apps.count { it.state == AppState.DISABLED },
        totalTx = apps.mapNotNull { it.status?.netTx24h }.sum(),
        totalRx = apps.mapNotNull { it.status?.netRx24h }.sum(),
        unknown = apps.count { it.state == AppState.UNKNOWN },
        needsSetup = apps.count { it.state == AppState.NEEDS_SETUP },
    )
}
