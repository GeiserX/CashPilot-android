package com.cashpilot.android.board

import com.cashpilot.android.BuildConfig
import com.cashpilot.android.R
import com.cashpilot.android.board.Situations.NOW
import com.cashpilot.android.model.AppCategory
import com.cashpilot.android.model.AppStatus
import com.cashpilot.android.model.InstallSource
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.Settings
import com.cashpilot.android.model.WorkerHeartbeatResponse
import com.cashpilot.android.service.Heartbeat
import com.cashpilot.android.ui.AppState
import com.cashpilot.android.ui.EarningsPresentation
import com.cashpilot.android.ui.board.Board
import com.cashpilot.android.ui.board.Demo
import com.cashpilot.android.ui.board.PairResult
import com.cashpilot.android.ui.board.ServerState
import com.cashpilot.android.ui.board.SupportedSectionKind
import com.cashpilot.android.ui.board.TaskKind
import com.cashpilot.android.ui.board.Tone
import com.cashpilot.android.ui.board.Words
import com.cashpilot.android.ui.board.appEarnings
import com.cashpilot.android.ui.board.earningsLine
import com.cashpilot.android.ui.board.footnotes
import com.cashpilot.android.ui.board.measuredUse
import com.cashpilot.android.ui.board.pairMessage
import com.cashpilot.android.ui.board.pairResultOf
import com.cashpilot.android.ui.board.rowLine
import com.cashpilot.android.ui.board.rowMoney
import com.cashpilot.android.ui.board.serverLine
import com.cashpilot.android.ui.board.serverSetting
import com.cashpilot.android.ui.board.sortRank
import com.cashpilot.android.ui.board.supportedSections
import com.cashpilot.android.ui.board.supportedSubtitle
import com.cashpilot.android.ui.board.tasks
import com.cashpilot.android.ui.board.tasksToShow
import com.cashpilot.android.ui.board.verdict
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * The state-to-UI mapping: what the status board says for each situation.
 * Every assertion here is a sentence or colour a user reads.
 */
class BoardTest {

    // ---- Server line --------------------------------------------------------

    @Test
    fun `no server is a calm, muted line, never an error`() {
        val line = Situations.standalone.serverLine(English)
        assertEquals(Tone.MUTED, line.tone)
        assertEquals("No server · everything stays on this phone", line.text)
    }

    @Test
    fun `a URL with no key is not a pairing`() {
        val b = Situations.board(Situations.apps(emptyMap(), emptySet()), settings = Settings(serverUrl = "https://x.example"))
        assertEquals(ServerState.NONE, b.server)
    }

    @Test
    fun `a working server says how old the last report is and how often they go`() {
        assertEquals("Last report 6 min ago · sent every 15 min", Situations.healthy.serverLine(English).text)
        assertEquals(Tone.OK, Situations.healthy.serverLine(English).tone)
    }

    @Test
    fun `paired with no report yet is waiting, not failing`() {
        val b = Situations.board(Situations.apps(emptyMap(), emptySet()), lastHeartbeat = 0)
        assertEquals("Paired with cashpilot.home.example · waiting for the first report", b.serverLine(English).text)
        assertEquals(Tone.MUTED, b.serverLine(English).tone)
    }

    @Test
    fun `a failing server says for how long`() {
        assertEquals("No report has reached cashpilot.home.example for 25 min", Situations.problems.serverLine(English).text)
        assertEquals(Tone.WARN, Situations.problems.serverLine(English).tone)
    }

    @Test
    fun `http to a public host is named as the reason nothing is sent`() {
        val b = Situations.board(
            Situations.apps(emptyMap(), emptySet()),
            settings = Settings(serverUrl = "http://8.8.8.8:8080", apiKey = "k", setupCompleted = true),
            failed = true,
        )
        assertEquals(ServerState.NEEDS_HTTPS, b.server)
        assertTrue(b.serverLine(English).text.contains("https://"))
        assertEquals(TaskKind.SERVER, b.tasks(English).single().kind)
    }

    @Test
    fun `a saved LAN HTTP address explains how to switch to HTTPS`() {
        val b = Situations.board(
            Situations.apps(emptyMap(), emptySet()),
            settings = Settings(serverUrl = "http://192.168.1.10:8080", apiKey = "k", setupCompleted = true),
        )
        assertEquals(ServerState.NEEDS_HTTPS, b.server)
        assertTrue(b.serverLine(English).text.contains("https://"))
        assertEquals(
            "CashPilot Club requires HTTPS on every network, including your own. " +
                "For 192.168.1.10, use the fleet port with its server key or an HTTPS proxy.",
            b.tasks(English).single().body,
        )
    }

    // ---- Verdict ------------------------------------------------------------

    @Test
    fun `stopped apps lead the verdict, in red, with their count`() {
        val v = Situations.problems.verdict(English)
        assertEquals(Tone.BAD, v.tone)
        assertEquals(2, v.count)
        assertEquals("2 of 6 apps stopped", v.title)
    }

    @Test
    fun `a healthy phone is a calm verdict`() {
        val v = Situations.healthy.verdict(English)
        assertEquals(Tone.OK, v.tone)
        assertEquals("All 6 apps running", v.title)
        assertEquals("Nothing needs you right now.", v.sub)
    }

    @Test
    fun `unknown apps are never counted as running`() {
        // One access missing: some apps resolve UNKNOWN. "All running" would be a claim nobody measured.
        val apps = Situations.apps(
            mapOf("trees-app" to Situations.running("trees-app", 1, 1), "grass" to null),
            setOf("trees-app", "grass"),
        )
        val v = Situations.board(apps, usage = false).verdict(English)
        assertEquals("1 of 2 apps running", v.title)
        assertEquals(Tone.WARN, v.tone)
    }

    @Test
    fun `everything running but the server failing is not a green verdict`() {
        val b = Situations.board(Situations.apps(mapOf("trees-app" to Situations.running("trees-app", 1, 1)), setOf("trees-app")), failed = true)
        val v = b.verdict(English)
        assertEquals(Tone.WARN, v.tone)
        assertEquals("Your app is running", v.title)
    }

    // ---- Tasks (the ordered list) -------------------------------------------

    @Test
    fun `tasks come in order - stopped apps by name, then server, then battery`() {
        val t = Situations.problems.tasks(English)
        assertEquals(
            listOf(TaskKind.STOPPED_APP, TaskKind.STOPPED_APP, TaskKind.SERVER, TaskKind.BATTERY),
            t.map { it.kind },
        )
        // Android knows when an app was last opened, not when it stopped, so no
        // task claims a stop time and none is ranked by one.
        assertEquals("grass", t[0].slug)
        assertEquals("teneo", t[1].slug)
        assertEquals("Teneo stopped", t[1].title)
    }

    @Test
    fun `every installed app switched off reads as nothing watched, never all running`() {
        val installed = setOf("trees-app", "grass")
        val b = Situations.board(Situations.apps(emptyMap(), installed, disabled = installed))
        assertTrue(b.watched.isEmpty())
        val v = b.verdict(English)
        assertEquals("No apps watched", v.title)
        assertEquals(Tone.MUTED, v.tone)
    }

    @Test
    fun `two or more problems show the list`() {
        assertEquals(4, Situations.problems.tasksToShow(English).size)
    }

    @Test
    fun `a single stopped app shows no list, its row carries the Open button`() {
        assertEquals(1, Situations.standalone.tasks(English).size)
        assertTrue(Situations.standalone.tasksToShow(English).isEmpty())
    }

    @Test
    fun `a single non-app problem is shown on its own`() {
        val b = Situations.board(Situations.apps(mapOf("trees-app" to Situations.running("trees-app", 1, 1)), setOf("trees-app")), battery = false)
        assertEquals(listOf(TaskKind.BATTERY), b.tasksToShow(English).map { it.kind })
    }

    @Test
    fun `battery optimisation is no problem without a server, and is one again with it`() {
        val apps = Situations.apps(mapOf("trees-app" to Situations.running("trees-app", 1, 1)), setOf("trees-app"))
        val alone = Situations.board(apps, settings = Settings(setupCompleted = true), lastHeartbeat = 0, battery = false)
        assertEquals("No server · everything stays on this phone", alone.serverLine(English).text)
        assertEquals(emptyList<TaskKind>(), alone.tasks(English).map { it.kind })
        assertEquals(listOf(TaskKind.BATTERY), Situations.board(apps, battery = false).tasks(English).map { it.kind })
    }

    @Test
    fun `with both accesses on, an unknown app is not blamed on a missing access`() {
        val apps = Situations.apps(
            mapOf("trees-app" to Situations.running("trees-app", 1, 1), "grass" to AppStatus("grass", running = null)),
            setOf("trees-app", "grass"),
        )
        val v = Situations.board(apps).verdict(English)
        assertEquals("1 of 2 apps running", v.title)
        assertEquals("1 app gives no clear sign. Open it to be sure.", v.sub)
        assertEquals("CashPilot Club can't see the other 1 until its access is back on.", Situations.board(apps, notif = false).verdict(English).sub)
    }

    @Test
    fun `a force-stopped app is shown without either access, next to the two access tasks`() {
        val apps = Situations.apps(
            mapOf("trees-app" to AppStatus("trees-app", running = false), "grass" to AppStatus("grass", running = null)),
            setOf("trees-app", "grass"),
        )
        val b = Situations.board(apps, notif = false, usage = false)
        assertFalse(b.blind)
        assertEquals("1 of 2 apps stopped", b.verdict(English).title)
        assertEquals(listOf(TaskKind.STOPPED_APP, TaskKind.NOTIFICATIONS, TaskKind.USAGE), b.tasks(English).map { it.kind })
    }

    @Test
    fun `both accesses missing is the blind screen, not two tasks`() {
        assertTrue(Situations.blind.blind)
        assertTrue(Situations.blind.tasks(English).none { it.kind == TaskKind.NOTIFICATIONS || it.kind == TaskKind.USAGE })
    }

    @Test
    fun `one access missing is a task`() {
        val b = Situations.board(Situations.apps(emptyMap(), setOf("trees-app")), notif = false)
        assertEquals(listOf(TaskKind.NOTIFICATIONS), b.tasks(English).map { it.kind })
    }

    @Test
    fun `a healthy phone has nothing to do`() {
        assertTrue(Situations.healthy.tasks(English).isEmpty())
    }

    // ---- Rows -----------------------------------------------------------------

    @Test
    fun `the board lists only installed, watched apps, problems first`() {
        val b = Situations.problems
        assertEquals(6, b.watched.size)
        assertEquals(AppState.STOPPED, b.watched.first().state)
        assertEquals(KnownApps.all.size - 6, b.notInstalled.size)
    }

    @Test
    fun `data use is labelled as the last 24 hours, not today`() {
        val trees = Situations.healthy.watched.first { it.slug == "trees-app" }
        assertEquals("Running · 450.0 MB in 24 h", trees.rowLine(English, NOW))
    }

    @Test
    fun `a stopped row says when it was last opened`() {
        val grass = Situations.problems.watched.first { it.slug == "grass" }
        assertEquals("Stopped · last opened 3 h ago", grass.rowLine(English, NOW))
    }

    @Test
    fun `referral URLs reach the screen byte for byte`() {
        Situations.healthy.apps.forEach { row ->
            assertEquals(KnownApps.bySlug.getValue(row.slug).referralUrl, row.referralUrl, row.slug)
        }
        Demo.board(NOW).apps.forEach { row ->
            assertEquals(KnownApps.bySlug.getValue(row.slug).referralUrl, row.referralUrl, row.slug)
        }
    }

    // ---- Earnings ---------------------------------------------------------------

    @Test
    fun `no server asks for one instead of showing a number`() {
        val e = Situations.standalone.earningsLine(English)
        assertFalse(e.isFigure)
        assertEquals("Add a server to see figures", e.value)
    }

    @Test
    fun `paired but never read is not zero`() {
        val b = Situations.board(Situations.apps(emptyMap(), setOf("trees-app")), earnings = null)
        assertEquals(EarningsPresentation.Mode.NOTHING_READ, b.earningsMode)
        assertEquals("Nothing read yet", b.earningsLine(English).value)
    }

    @Test
    fun `a fresh figure is shown plainly`() {
        val e = Situations.healthy.earningsLine(English)
        assertTrue(e.isFigure)
        assertEquals("$15.38", e.value)
        assertNull(e.staleNote)
    }

    @Test
    fun `an old figure says how old`() {
        assertEquals("From 7 h ago", Situations.problems.earningsLine(English).staleNote)
    }

    @Test
    fun `one footnote for whole-account balances, and one for missing readings`() {
        assertEquals(listOf(English.strings["shared_footnote"], English.strings["no_reading_note"]), Situations.healthy.footnotes(English))
        assertTrue(Situations.standalone.footnotes(English).isEmpty())
    }

    @Test
    fun `a whole-account figure is starred in the detail`() {
        val b = Situations.healthy
        assertEquals("$6.40 *", b.appEarnings(English, b.apps.first { it.slug == "mysterium" }))
        assertEquals("$4.12", b.appEarnings(English, b.apps.first { it.slug == "trees-app" }))
        assertEquals("Nothing read yet", b.appEarnings(English, b.apps.first { it.slug == "grass" }))
    }

    @Test
    fun `an app that is not installed shows no figure`() {
        val b = Situations.healthy
        assertEquals("—", b.appEarnings(English, b.apps.first { it.state == AppState.NOT_INSTALLED }))
        assertNull(b.rowMoney(English, b.apps.first { it.state == AppState.NOT_INSTALLED }))
    }

    @Test
    fun `each home row carries the same figure as its detail screen`() {
        val b = Situations.healthy
        for (a in b.watched) {
            val money = b.rowMoney(English, a)
            assertNotNull(money, a.slug)
            if (a.usd == null) {
                assertEquals("—", money!!.text)
                assertEquals("Nothing read yet", money.spoken)
                assertFalse(money.isFigure)
            } else {
                assertEquals(b.appEarnings(English, a), money!!.text)
                assertEquals(if (a.shared) "${Words.money(English, a.usd)} for the whole account" else money.text, money.spoken)
                assertTrue(money.isFigure)
            }
        }
        assertEquals("$6.40 *", b.rowMoney(English, b.apps.first { it.slug == "mysterium" })!!.text)
        assertEquals("$4.12", b.rowMoney(English, b.apps.first { it.slug == "trees-app" })!!.text)
    }

    @Test
    fun `a stopped app keeps its figure on the row`() {
        val b = Situations.problems
        assertEquals("$1.05", b.rowMoney(English, b.apps.first { it.slug == "teneo" })!!.text)
    }

    @Test
    fun `no server, no figure on any row`() {
        val b = Situations.standalone
        assertTrue(b.watched.isNotEmpty())
        assertTrue(b.watched.all { b.rowMoney(English, it) == null })
    }

    @Test
    fun `an app the phone cannot see keeps the figure the server sent`() {
        // Earnings arrived, but this phone has no reading for trees-app, so it
        // reads UNKNOWN. The figure is the account's and still true.
        // Notification access off: the phone cannot see trees-app run, yet the
        // board is not blind, so the rows are on screen.
        val b = Situations.board(
            Situations.apps(mapOf("wipter" to Situations.running("wipter", 655, 41)), setOf("trees-app", "wipter")),
            notif = false,
        )
        val trees = b.apps.first { it.slug == "trees-app" }
        assertEquals(AppState.UNKNOWN, trees.state)
        assertEquals("$4.12", b.appEarnings(English, trees))
        assertEquals("$4.12", b.rowMoney(English, trees)!!.text)
        assertFalse(b.blind)
    }

    // ---- Settings and pairing -------------------------------------------------

    @Test
    fun `the API key is masked to its last four characters`() {
        assertEquals("•••• •••• 9a7b", Words.maskKey(English, "example-key-9a7b"))
        assertEquals("••••", Words.maskKey(English, "short"))
        assertEquals("Not set", Words.maskKey(English, ""))
    }

    @Test
    fun `the settings server row uses the 15-minute wording`() {
        assertEquals("Reports every 15 min · last report 6 min ago", Situations.healthy.serverSetting(English).text)
    }

    @Test
    fun `each send outcome maps to its own pairing message`() {
        assertEquals(PairResult.OK, pairResultOf(Heartbeat.Outcome.SENT))
        assertEquals(PairResult.KEY_REFUSED, pairResultOf(Heartbeat.Outcome.KEY_REFUSED))
        assertEquals(PairResult.UNREACHABLE, pairResultOf(Heartbeat.Outcome.UNREACHABLE))
        assertEquals(PairResult.URL_REFUSED, pairResultOf(Heartbeat.Outcome.URL_REFUSED))
        assertEquals(PairResult.REJECTED, pairResultOf(Heartbeat.Outcome.REJECTED))
        assertEquals(PairResult.NOT_CASHPILOT, pairResultOf(Heartbeat.Outcome.NOT_CASHPILOT))
        val titles = PairResult.entries.mapNotNull { pairMessage(English, it, "h", "Phone")?.title }
        assertEquals(titles.size, titles.toSet().size, "two results share a message: $titles")
    }

    @Test
    fun `pairing refusal uses the same address examples as onboarding`() {
        val refusal = pairMessage(English, PairResult.URL_REFUSED, "example.com", "Phone")
        assertEquals(English.get(R.string.server_address_hint), refusal?.body)
    }

    @Test
    fun `only a CashPilot answer counts as accepted, not any 200`() {
        assertTrue(Heartbeat.acceptedBy(WorkerHeartbeatResponse(status = "ok", workerId = 7)))
        assertFalse(Heartbeat.acceptedBy(WorkerHeartbeatResponse())) // a 200 whose JSON is something else
        assertFalse(Heartbeat.acceptedBy(WorkerHeartbeatResponse(status = "ok"))) // some other endpoint's ok: nothing registered
        assertFalse(Heartbeat.acceptedBy(null)) // a login page: not JSON at all
    }

    @Test
    fun `a new server address drops the phone's own key, so it never goes to another host`() {
        val enrolled = Settings(serverUrl = "https://a.example", apiKey = "fleet", workerKey = "issued-by-a")
        assertEquals("issued-by-a", enrolled.withServerUrl("https://a.example ").workerKey)
        // The same server written another way keeps it; a path in another case does not.
        assertEquals("issued-by-a", enrolled.withServerUrl("https://a.example/").workerKey)
        assertEquals("issued-by-a", enrolled.withServerUrl("HTTPS://A.example").workerKey)
        val proxied = enrolled.copy(serverUrl = "https://a.example/Fleet")
        assertEquals("", proxied.withServerUrl("https://a.example/fleet").workerKey)
        val moved = enrolled.withServerUrl("https://b.example")
        assertEquals("", moved.workerKey)
        assertEquals("fleet", moved.activeKey)
    }

    @Test
    fun `a report overdue by more than an hour is late, not fine`() {
        val late = Situations.board(Situations.apps(emptyMap(), setOf("trees-app")), lastHeartbeat = NOW - 2 * 60 * 60 * 1000L)
        assertEquals(ServerState.LATE, late.server)
        assertEquals(Tone.WARN, late.serverLine(English).tone)
        assertEquals("Last report 2 h ago · reports are late", late.serverLine(English).text)
        assertTrue(late.tasks(English).any { it.kind == TaskKind.SERVER && it.title == "Reports are late" })
        val onTime = Situations.board(Situations.apps(emptyMap(), setOf("trees-app")), lastHeartbeat = NOW - 50 * 60 * 1000L)
        assertEquals(ServerState.OK, onTime.server)
    }

    @Test
    fun `no reading shows as not measured, never 0 B or never`() {
        val b = Situations.board(Situations.apps(emptyMap(), setOf("trees-app", "grass"), disabled = setOf("grass")))
        val grass = b.apps.first { it.slug == "grass" }
        assertEquals("Not measured" to "Not measured", b.measuredUse(English, grass))
        val blindUsage = Situations.board(Situations.apps(mapOf("trees-app" to Situations.running("trees-app", 1, 1)), setOf("trees-app")), usage = false)
        assertEquals("Not measured" to "Not measured", blindUsage.measuredUse(English, blindUsage.apps.first { it.slug == "trees-app" }))
        val trees = Situations.healthy.apps.first { it.slug == "trees-app" }
        assertEquals("450.0 MB", Situations.healthy.measuredUse(English, trees).first)
    }

    @Test
    fun `a new shared key drops the phone's own key, the same key keeps it`() {
        val enrolled = Settings(serverUrl = "https://s.example", apiKey = "old", workerKey = "issued")
        assertEquals("issued", enrolled.withApiKey("old").workerKey)
        val changed = enrolled.withApiKey("new")
        assertEquals("", changed.workerKey)
        assertEquals("new", changed.activeKey)
    }

    @Test
    fun `401 and 403 are a refused key, anything else is a rejection`() {
        assertEquals(Heartbeat.Outcome.KEY_REFUSED, Heartbeat.outcomeOf(401))
        assertEquals(Heartbeat.Outcome.KEY_REFUSED, Heartbeat.outcomeOf(403))
        assertEquals(Heartbeat.Outcome.REJECTED, Heartbeat.outcomeOf(500))
        assertEquals(Heartbeat.Outcome.REJECTED, Heartbeat.outcomeOf(404))
    }

    // ---- Words ------------------------------------------------------------------

    @Test
    fun `ages read in plain words`() {
        assertEquals("never", Words.ago(English, 0, NOW))
        assertEquals("just now", Words.ago(English, NOW - 30_000, NOW))
        assertEquals("25 min ago", Words.ago(English, NOW - 25 * 60_000, NOW))
        assertEquals("3 h ago", Words.ago(English, NOW - 3 * 3_600_000, NOW))
        assertEquals("yesterday", Words.ago(English, NOW - 26 * 3_600_000, NOW))
        assertEquals("4 days ago", Words.ago(English, NOW - 4 * 86_400_000L, NOW))
        assertEquals("for 25 min", Words.forHowLong(English, NOW - 25 * 60_000, NOW))
    }

    @Test
    fun `the welcome screen counts the rest of the supported apps`() {
        // Honeygain and EarnApp lead where the build watches them; the play build does not.
        val named = if (BuildConfig.FLAVOR == "play") "Grass, MystNodes, Bytelixir, Wipter" else "Honeygain, EarnApp, Grass, MystNodes"
        assertEquals("$named and ${KnownApps.all.size - 4} more", Words.supportedSample(English))
    }

    // ---- Supported apps sections & subtitles ---------------------------------

    @Test
    fun `supported sections group installed first when all is true and omit empty sections`() {
        val allSections = Situations.healthy.supportedSections(all = true)
        assertEquals(SupportedSectionKind.INSTALLED, allSections.first().kind)
        assertEquals(6, allSections.first().rows.size)
        // No watched app is in the SMS category today, so neither build has an SMS section.
        assertEquals(
            listOf(SupportedSectionKind.INSTALLED, SupportedSectionKind.BANDWIDTH, SupportedSectionKind.DEPIN),
            allSections.map { it.kind },
        )
        assertEquals(KnownApps.all.size, allSections.sumOf { it.rows.size })

        // When all == false, no Installed section appears and only not-installed apps are shown.
        val missingSections = Situations.healthy.supportedSections(all = false)
        assertFalse(missingSections.any { it.kind == SupportedSectionKind.INSTALLED })
        assertEquals(KnownApps.all.size - 6, missingSections.sumOf { it.rows.size })

        // When nothing is installed, Installed section is omitted even when all == true.
        val emptySections = Situations.empty.supportedSections(all = true)
        assertFalse(emptySections.any { it.kind == SupportedSectionKind.INSTALLED })
    }

    @Test
    fun `uninstalled sections sort by payout rank then name`() {
        val sections = Situations.empty.supportedSections(all = false)
        for (sec in sections) {
            val sorted = sec.rows.sortedWith(compareBy({ it.payoutType.sortRank() }, { it.name.lowercase() }))
            assertEquals(sorted.map { it.slug }, sec.rows.map { it.slug }, sec.kind.name)
        }
    }

    @Test
    fun `supported subtitles describe payout, SIM requirement for SMS, and install source`() {
        val empty = Situations.empty
        val trees = empty.apps.first { it.slug == "trees-app" }
        assertEquals("Cash · Google Play", trees.supportedSubtitle(English))
        val grass = empty.apps.first { it.slug == "grass" }
        assertEquals("Crypto (season rewards) · Google Play", grass.supportedSubtitle(English))
        if (BuildConfig.FLAVOR == "sideload") {
            val honeygain = empty.apps.first { it.slug == "honeygain" }
            assertEquals("Cash & crypto · Direct APK", honeygain.supportedSubtitle(English))
            val earnapp = empty.apps.first { it.slug == "earnapp" }
            assertEquals("Cash · Provider's website", earnapp.supportedSubtitle(English))
        }
        // No watched app is in the SMS category today; the SMS wording still has to hold for one.
        val sms = trees.copy(category = AppCategory.SMS, installSource = InstallSource.DIRECT_APK)
        assertEquals("Cash · SIM required · Direct APK", sms.supportedSubtitle(English))
    }

    private val incomePromise = Regex("""(?i)earn up to|guarantee|make money|passive income of|\bget paid\b|free money""")

    private fun incomeCopySources(listings: File): Sequence<File> {
        val listingNames = setOf("title.txt", "short_description.txt", "full_description.txt")
        return File("src/main/java/com/cashpilot/android/ui").walkTopDown().filter { it.isFile && it.extension == "kt" } +
            File("src/main/res").walkTopDown().filter { it.isFile && it.name == "strings.xml" } +
            listings.walkTopDown().filter { it.isFile && it.name in listingNames }
    }

    private fun incomePromises(sources: Sequence<File>): List<String> =
        sources.flatMap { file -> incomePromise.findAll(file.readText()).map { "${file.path}: ${it.value}" } }.toList()

    @Test
    fun `neither screens nor store listings promise income`() {
        // The store listing and the screens describe what the app watches,
        // never what anyone will earn.
        val sources = incomeCopySources(File("../fastlane/metadata/android"))
        assertTrue(sources.any { it.name == "strings.xml" }, "strings.xml not scanned")
        assertTrue(sources.any { it.name == "full_description.txt" }, "store listing not scanned")
        val offenders = incomePromises(sources)
        assertTrue(offenders.isEmpty(), "income promises in screens or store listings: $offenders")
    }

    @Test
    fun `the income-promise check rejects a promise in a store listing`(@TempDir listings: File) {
        val listing = listings.resolve("en-US/full_description.txt")
        listing.parentFile.mkdirs()
        listing.writeText("Earn up to \$50")
        assertTrue(incomePromises(incomeCopySources(listings)).contains("${listing.path}: Earn up to"))
    }
}
