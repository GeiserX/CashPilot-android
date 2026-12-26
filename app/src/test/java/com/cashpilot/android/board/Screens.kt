package com.cashpilot.android.board

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import android.content.res.Configuration
import android.view.View
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.cashpilot.android.board.Situations.NOW
import com.cashpilot.android.ui.AppState
import com.cashpilot.android.ui.board.Access
import com.cashpilot.android.ui.board.AppDetailScreen
import com.cashpilot.android.ui.board.Board
import com.cashpilot.android.ui.board.BoardActions
import com.cashpilot.android.ui.board.Demo
import com.cashpilot.android.ui.board.DemoFrame
import com.cashpilot.android.ui.board.DisclosureScreen
import com.cashpilot.android.ui.board.ReportDisclosureScreen
import com.cashpilot.android.ui.board.HomeScreen
import com.cashpilot.android.ui.board.LanguageScreen
import com.cashpilot.android.ui.board.OnboardPermissions
import com.cashpilot.android.ui.board.OnboardServer
import com.cashpilot.android.ui.board.OnboardWelcome
import com.cashpilot.android.ui.board.PairResult
import com.cashpilot.android.ui.board.ServerForm
import com.cashpilot.android.ui.board.SettingsActions
import com.cashpilot.android.ui.board.SettingsScreen
import com.cashpilot.android.ui.board.SupportedAppsScreen
import com.cashpilot.android.ui.theme.CashPilotTheme

/** A phone-sized canvas: 411 x 891 dp at xhdpi (822 x 1782 px). */
const val PHONE = "w411dp-h891dp-xhdpi"

/** One screen to photograph and to check for accessibility. [locale] null is the default, English. */
class Shot(val name: String, val dark: Boolean, val fontScale: Float = 1f, val locale: String? = null, val content: @Composable () -> Unit) {
    val file get() = "src/test/screenshots/screens/$name.png"
}

@Composable
fun Themed(shot: Shot) {
    InLocale(shot.locale) {
        CashPilotTheme(darkTheme = shot.dark) {
            if (shot.fontScale == 1f) {
                shot.content()
            } else {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, shot.fontScale)) { shot.content() }
            }
        }
    }
}

/**
 * The screens as a phone set to [tag] draws them: that language's strings,
 * and right to left for Arabic. The same resources the app reads, through a
 * context with that locale, so a missing translation shows as English here too.
 */
@Composable
fun InLocale(tag: String?, content: @Composable () -> Unit) {
    if (tag == null) return content()
    val base = LocalContext.current
    val config = Configuration(LocalConfiguration.current).apply { setLocale(Locale.forLanguageTag(tag)) }
    val context = base.createConfigurationContext(config)
    val direction = if (config.layoutDirection == View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(
        LocalContext provides context,
        LocalConfiguration provides config,
        LocalLayoutDirection provides direction,
        content = content,
    )
}

/**
 * Every screen of the app, in each situation it can be in, dark and light.
 * The same list drives the goldens and the accessibility checks, so a screen
 * cannot be photographed without also being checked.
 */
/** The languages every screen check also runs in. */
val LOCALE_SHOTS = listOf("ar", "de", "ja", "es")

object Screens {
    private const val VERSION = "1.0.0"
    private const val DEVICE = "Google Pixel 8 (a1b2c3d4)"
    private val none = BoardActions()

    /** The row a user is most likely to tap: a stopped app, else the shared one, else the first. */
    private fun detailRow(b: Board) =
        b.watched.firstOrNull { it.state == AppState.STOPPED }
            ?: b.watched.firstOrNull { it.shared }
            ?: b.watched.first()

    private fun form(b: Board, result: PairResult = PairResult.NONE) =
        if (b.paired) ServerForm("https://cashpilot.home.example", "example-fleet-k-7b9a", "example-fleet-k-7b9a", result) else ServerForm("", "", "", result)

    private fun both(name: String, content: @Composable () -> Unit) =
        listOf(Shot("${name}_dark", true, content = content), Shot("${name}_light", false, content = content))

    val all: List<Shot> = buildList {
        for ((s, b) in Situations.four) {
            addAll(both("home_$s") { HomeScreen(b, none) })
            addAll(both("detail_$s") { AppDetailScreen(detailRow(b), b, none) {} })
            addAll(both("settings_$s") { SettingsScreen(b, form(b), VERSION, DEVICE, "", none, SettingsActions()) {} })
            addAll(both("supported_$s") { SupportedAppsScreen(b, none) {} })
            addAll(both("supported_all_$s") { SupportedAppsScreen(b, none, all = true) {} })
            addAll(both("onboard_2_permissions_$s") { OnboardPermissions(b.notif, b.usage, b.battery, {}, {}, {}) {} })
        }
        addAll(both("onboard_1_welcome") { OnboardWelcome {} })
        for (r in listOf(PairResult.NONE, PairResult.OK, PairResult.KEY_REFUSED, PairResult.UNREACHABLE, PairResult.URL_REFUSED)) {
            val url = when (r) {
                PairResult.NONE -> ""
                PairResult.URL_REFUSED -> "http://192.168.1.10:8080"
                else -> "https://cashpilot.home.example"
            }
            val key = if (url.isEmpty()) "" else "example-fleet-k-7b9a"
            addAll(both("onboard_3_server_${r.name.lowercase()}") { OnboardServer(url, key, {}, {}, r, DEVICE, {}, {}, {}) })
        }
        addAll(both("disclose_notifications") { DisclosureScreen(Access.NOTIFICATIONS, {}, {}) })
        addAll(both("disclose_usage") { DisclosureScreen(Access.USAGE, {}, {}) })
        addAll(both("report_disclosure_https") { ReportDisclosureScreen("https://cashpilot.home.example", {}, {}) })
        addAll(both("home_no_apps") { HomeScreen(Situations.empty, none) })
        addAll(both("home_no_apps_paired") { HomeScreen(Situations.emptyPaired, none) })
        addAll(both("home_demo") { DemoFrame({}) { HomeScreen(Demo.board(NOW), none) } })
        addAll(both("language_system") { LanguageScreen("", {}) {} })
        addAll(both("language_picked") { LanguageScreen("es", {}) {} })
        addAll(both("home_setup") { HomeScreen(Situations.withSetupNeeded, none) })
        addAll(both("detail_setup") { AppDetailScreen(Situations.withSetupNeeded.watched.first { it.slug == "urnetwork" }, Situations.withSetupNeeded, none) {} })
        addAll(both("detail_setup_done") { AppDetailScreen(Situations.withSetupDone.watched.first { it.slug == "urnetwork" }, Situations.withSetupDone, none) {} })
        add(Shot("detail_setup_ar_dark", true, locale = "ar") { AppDetailScreen(Situations.withSetupNeeded.watched.first { it.slug == "urnetwork" }, Situations.withSetupNeeded, none) {} })
        add(Shot("font130_detail_setup_dark", true, 1.3f) { AppDetailScreen(Situations.withSetupNeeded.watched.first { it.slug == "urnetwork" }, Situations.withSetupNeeded, none) {} })
        // Each language in use: Arabic for right to left, German for long
        // words, Japanese for text with no spaces, Spanish as the plan's sample.
        for (tag in LOCALE_SHOTS) {
            add(Shot("home_problems_${tag}_dark", true, locale = tag) { HomeScreen(Situations.problems, none) })
            add(Shot("settings_healthy_${tag}_light", false, locale = tag) { SettingsScreen(Situations.healthy, form(Situations.healthy), VERSION, DEVICE, "", none, SettingsActions()) {} })
            add(Shot("supported_healthy_${tag}_dark", true, locale = tag) { SupportedAppsScreen(Situations.healthy, none) {} })
            add(Shot("onboard_2_permissions_${tag}_dark", true, locale = tag) { OnboardPermissions(false, false, false, {}, {}, {}) {} })
            add(Shot("disclose_notifications_${tag}_light", false, locale = tag) { DisclosureScreen(Access.NOTIFICATIONS, {}, {}) })
            add(Shot("report_disclosure_${tag}_dark", true, locale = tag) { ReportDisclosureScreen("https://cashpilot.local:8443/fleet", {}, {}) })
        }
        // Font scale 1.3: the screens with the most text, so a layout that only
        // fits at the default size shows up here first.
        add(Shot("font130_home_problems_dark", true, 1.3f) { HomeScreen(Situations.problems, none) })
        add(Shot("font130_onboard_2_permissions_dark", true, 1.3f) { OnboardPermissions(false, false, false, {}, {}, {}) {} })
        add(Shot("font130_report_disclosure_dark", true, 1.3f) { ReportDisclosureScreen("https://cashpilot.local:8443/fleet", {}, {}) })
        add(Shot("font130_settings_healthy_light", false, 1.3f) { SettingsScreen(Situations.healthy, form(Situations.healthy), VERSION, DEVICE, "", none, SettingsActions()) {} })
        add(Shot("font130_supported_healthy_dark", true, 1.3f) { SupportedAppsScreen(Situations.healthy, none) {} })
        add(Shot("font130_supported_all_healthy_light", false, 1.3f) { SupportedAppsScreen(Situations.healthy, none, all = true) {} })
        // Every kind of offer above the fold, then on a 320 dp wide phone in
        // Polish, whose labels do not fit in one row. The outer Box lets the
        // inner one be narrower than the canvas.
        addAll(both("supported_offers") { SupportedAppsScreen(Situations.offers, none) {} })
        add(Shot("font130_narrow_supported_offers_pl_light", false, 1.3f, "pl") {
            Box { Box(Modifier.width(320.dp)) { SupportedAppsScreen(Situations.offers, none) {} } }
        })
    }
}
