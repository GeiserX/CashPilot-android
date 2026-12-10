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
import com.cashpilot.android.ui.board.installUris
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
 * One link per provider. A provider with a referral link is offered that link
 * and nothing else: no second "plain", "direct" or store link to the same
 * provider anywhere on the same screen. A provider with no referral link keeps
 * its one store link.
 *
 * Every screen that shows providers is drawn in every situation, every
 * clickable node on it is clicked, and each click is traced to the provider it
 * opens. The actions are recorded by reflection, so an action added later is
 * traced too, without editing this test.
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
    fun aProviderWithAReferralLinkIsOfferedOnlyThatLink() {
        val links = allLinks()

        // At most one link per provider on a screen.
        val doubled = links.groupBy { it.screen to it.provider }.filter { (_, l) -> l.map { it.node }.distinct().size > 1 }
        assertTrue(
            "A provider is offered more than one link on one screen:\n" + doubled.values.joinToString("\n"),
            doubled.isEmpty(),
        )

        // A provider with a referral link is only ever opened through it: Get, with the referral link.
        val plain = links.filter { l ->
            val referral = KnownApps.bySlug[l.provider]?.referralUrl ?: return@filter false
            !(l.action == "install" && (l.arg as? AppRow)?.referralUrl == referral)
        }
        assertTrue("A plain link to a provider that has a referral link:\n" + plain.joinToString("\n"), plain.isEmpty())

        // Both checks pass on screens with no links at all, so prove the clicks
        // reach the links: with nothing installed, every provider has its one Get.
        val get = links.filter { it.screen == "supported_all_empty" }
        assertEquals(KnownApps.all.map { it.slug }.sorted(), get.map { it.provider }.sorted())
        assertTrue(get.toString(), get.all { it.action == "install" })
    }

    private fun row(referral: String?) =
        AppRow("x", "X", "com.example.x", AppState.NOT_INSTALLED, null, 0, null, false, referral)

    @Test
    fun getOpensTheReferralLinkWhenThereIsOne() {
        for (app in KnownApps.all.filter { it.referralUrl != null }) {
            val r = row(app.referralUrl).copy(slug = app.slug, packageName = app.packageName)
            assertEquals(app.slug, app.referralUrl, installUris(r).first())
        }
        assertEquals("market://details?id=com.example.x", installUris(row(null)).first())
    }
}
