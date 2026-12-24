package com.cashpilot.android.board

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.cashpilot.android.board.Situations.NOW
import com.cashpilot.android.model.InstallSource
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.ui.AppState
import com.cashpilot.android.ui.board.AppDetailScreen
import com.cashpilot.android.ui.board.AppRow
import com.cashpilot.android.ui.board.BoardActions
import com.cashpilot.android.ui.board.Demo
import com.cashpilot.android.ui.board.HomeScreen
import com.cashpilot.android.ui.board.PairResult
import com.cashpilot.android.ui.board.ServerForm
import com.cashpilot.android.ui.board.SettingsActions
import com.cashpilot.android.ui.board.SettingsScreen
import com.cashpilot.android.ui.board.SupportedAppsScreen
import com.cashpilot.android.ui.board.downloadUris
import com.cashpilot.android.ui.board.signUpUris
import com.cashpilot.android.ui.theme.CashPilotTheme
import java.lang.reflect.Modifier
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Verifies the two-button Sign up + Download link contract across every screen:
 *
 *  - An uninstalled provider with a referral URL exposes a Sign up button (opening
 *    its exact referral URL) and a Download button (opening the store or official
 *    download page directly).
 *  - An uninstalled provider without a referral URL exposes only a Download button.
 *  - No screen duplicates signUp or downloadApp for the same provider.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = PHONE)
class ReferralLinksTest {

    @get:Rule
    val rule = createComposeRule()

    private class Screen(val name: String, val content: @Composable () -> Unit)

    /** Every action call, as (action name, argument). */
    private val calls = mutableListOf<Pair<String, Any?>>()

    /** Records each call under the name of the property it was passed as. */
    private inner class Recorder : () -> Unit, (Any?) -> Unit {
        var name = "?"
        override fun invoke() { calls += name to null }
        override fun invoke(p1: Any?) { calls += name to p1 }
    }

    /** [T] with every callback replaced by a [Recorder]. */
    private inline fun <reified T : Any> recording(): T {
        val ctor = T::class.java.declaredConstructors.filterNot { it.isSynthetic }.maxBy { it.parameterCount }
        for (type in ctor.parameterTypes) {
            assertTrue(
                "${T::class.simpleName} has a ${type.name} action: teach ReferralLinksTest to record it",
                type == Function0::class.java || type == Function1::class.java,
            )
        }
        val recorders = List(ctor.parameterCount) { Recorder() }
        val made = ctor.newInstance(*recorders.toTypedArray()) as T
        for (f in T::class.java.declaredFields) {
            if (Modifier.isStatic(f.modifiers)) continue
            f.isAccessible = true
            (f.get(made) as? Recorder)?.name = f.name
        }
        assertTrue("could not name every ${T::class.simpleName} action", recorders.none { it.name == "?" })
        return made
    }

    /** The registrable domain of a URL: "app.grass.io" -> "grass.io". */
    private fun domain(url: String): String = URI(url).host.split('.').takeLast(2).joinToString(".")

    /** The provider a call takes the user to, or null when it is not a link to a provider. */
    private fun providerOf(call: Pair<String, Any?>): String? = when (val arg = call.second) {
        // Open starts an app that is already installed: not a link to the provider's site or store page.
        is AppRow -> if (call.first == "openApp") null else arg.slug
        is String -> if (!arg.contains("://")) null else KnownApps.all.firstOrNull { app ->
            arg.contains(app.packageName) ||
                arg.contains(app.slug, ignoreCase = true) ||
                (app.referralUrl != null && arg.contains(domain(app.referralUrl!!), ignoreCase = true))
        }?.slug
        else -> null
    }

    private fun screens(a: BoardActions, st: SettingsActions): List<Screen> = buildList {
        val form = ServerForm("https://cashpilot.home.example", "", "", PairResult.NONE)
        val boards = Situations.four + mapOf("empty" to Situations.empty, "demo" to Demo.board(NOW))
        for ((s, b) in boards) {
            add(Screen("home_$s") { HomeScreen(b, a) })
            add(Screen("supported_$s") { SupportedAppsScreen(b, a) {} })
            add(Screen("supported_all_$s") { SupportedAppsScreen(b, a, all = true) {} })
            add(Screen("settings_$s") { SettingsScreen(b, form, "1.0.0", "Google Pixel 8", "", a, st, supportLinks = true) {} })
            for (row in b.apps) add(Screen("detail_${s}_${row.slug}") { AppDetailScreen(row, b, a) {} })
        }
    }

    /** One click that took the user to a provider. */
    private data class Link(val screen: String, val node: Int, val action: String, val arg: Any?, val provider: String) {
        override fun toString() = "$screen node $node: $action($arg)"
    }

    /** Every provider link on every screen. */
    private fun allLinks(): List<Link> {
        val all = screens(recording<BoardActions>(), recording<SettingsActions>())
        var shown by mutableIntStateOf(0)
        rule.setContent { CashPilotTheme(darkTheme = true) { all[shown].content() } }
        return all.indices.flatMap { i ->
            rule.runOnIdle { shown = i }
            rule.waitForIdle()
            val count = rule.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().size
            (0 until count).flatMap { n ->
                calls.clear()
                rule.onAllNodes(hasClickAction(), useUnmergedTree = true)[n].performSemanticsAction(SemanticsActions.OnClick)
                rule.waitForIdle()
                calls.mapNotNull { call -> providerOf(call)?.let { Link(all[i].name, n, call.first, call.second, it) } }
            }
        }
    }

    @Test
    fun everyProviderExposesExactlyTheExpectedSignUpAndDownloadActions() {
        val links = allLinks()

        // No duplicate action of the same kind for the same provider on a screen.
        val doubled = links.groupBy { Triple(it.screen, it.provider, it.action) }
            .filter { (_, l) -> l.map { it.node }.distinct().size > 1 }
        assertTrue(
            "A provider has duplicate actions of the same kind on one screen:\n" + doubled.values.joinToString("\n"),
            doubled.isEmpty(),
        )

        // Every provider link is either signUp (with matching referralUrl) or downloadApp.
        val bad = links.filter { l ->
            val app = KnownApps.bySlug[l.provider] ?: return@filter true
            when (l.action) {
                "signUp" -> app.referralUrl == null || (l.arg as? AppRow)?.referralUrl != app.referralUrl
                "downloadApp" -> (l.arg as? AppRow)?.packageName != app.packageName
                else -> true
            }
        }
        assertTrue("Unexpected provider action:\n" + bad.joinToString("\n"), bad.isEmpty())

        // With nothing installed, every provider with a referral has signUp, and every one
        // that can be had without signing up has downloadApp.
        val emptyLinks = links.filter { it.screen == "supported_all_empty" }
        val signUps = emptyLinks.filter { it.action == "signUp" }.map { it.provider }.sorted()
        val downloads = emptyLinks.filter { it.action == "downloadApp" }.map { it.provider }.sorted()
        assertEquals(KnownApps.all.filter { it.referralUrl != null }.map { it.slug }.sorted(), signUps)
        assertEquals(KnownApps.all.filter { it.installSource != InstallSource.PROVIDER_SITE }.map { it.slug }.sorted(), downloads)
    }

    private fun row(referral: String?, download: String? = null) =
        AppRow("x", "X", "com.example.x", AppState.NOT_INSTALLED, null, 0, null, false, referral, download)

    @Test
    fun signUpAndDownloadResolveToExpectedUris() {
        for (app in KnownApps.all) {
            val r = row(app.referralUrl, app.downloadUrl).copy(slug = app.slug, packageName = app.packageName, installSource = app.installSource)
            // Nothing after the sign-up page: a failed Sign up must not open a store or start a download.
            assertEquals(app.slug, listOfNotNull(app.referralUrl), signUpUris(r))
            val expectedDownload = when (app.installSource) {
                InstallSource.GOOGLE_PLAY -> "market://details?id=${app.packageName}"
                InstallSource.DIRECT_APK -> app.downloadUrl
                InstallSource.PROVIDER_SITE -> null
            }
            assertEquals(app.slug, expectedDownload, downloadUris(r).firstOrNull())
        }
        assertEquals("market://details?id=com.example.x", downloadUris(row(null, null)).first())
        assertEquals("https://example.com/app.apk", downloadUris(row("https://ref.example", "https://example.com/app.apk")).first())
        assertEquals("https://ref.example", signUpUris(row("https://ref.example", "https://example.com/app.apk")).first())
    }
}
