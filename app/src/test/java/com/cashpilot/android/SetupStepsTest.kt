package com.cashpilot.android

import com.cashpilot.android.board.English
import com.cashpilot.android.board.Situations
import com.cashpilot.android.board.Situations.NOW
import com.cashpilot.android.model.AppStatus
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.Settings
import com.cashpilot.android.service.Detection
import com.cashpilot.android.service.Heartbeat
import com.cashpilot.android.ui.AppDisplayInfo
import com.cashpilot.android.ui.AppPresentation
import com.cashpilot.android.ui.AppState
import com.cashpilot.android.ui.EarningsPresentation
import com.cashpilot.android.ui.board.LOW_UPLOAD_HINT_AFTER_MS
import com.cashpilot.android.ui.board.Tone
import com.cashpilot.android.ui.board.rowLine
import com.cashpilot.android.ui.board.showsLowUploadHint
import com.cashpilot.android.ui.board.tone
import com.cashpilot.android.ui.board.verdict
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * State logic, persistence, heartbeat, and UI presentation for apps that
 * require verified extra in-app setup steps after install and sign-in.
 */
class SetupStepsTest {

    @Test
    fun `an installed app with unfinished setup never shows as plain running`() {
        // Opening URnetwork once or using it as a VPN triggers running == true.
        // While setup is not marked Done, resolveState must return NEEDS_SETUP.
        assertEquals(
            AppState.NEEDS_SETUP,
            AppPresentation.resolveState(installed = true, enabled = true, running = true, needsSetup = true),
        )
        assertEquals(
            AppState.NEEDS_SETUP,
            AppPresentation.resolveState(installed = true, enabled = true, running = false, needsSetup = true),
        )
        assertEquals(
            AppState.NEEDS_SETUP,
            AppPresentation.resolveState(installed = true, enabled = true, running = null, needsSetup = true),
        )
        // Not installed and disabled still win over NEEDS_SETUP.
        assertEquals(
            AppState.NOT_INSTALLED,
            AppPresentation.resolveState(installed = false, enabled = true, running = true, needsSetup = true),
        )
        assertEquals(
            AppState.DISABLED,
            AppPresentation.resolveState(installed = true, enabled = false, running = true, needsSetup = true),
        )
    }

    @Test
    fun `apps without a setup guide are unchanged`() {
        val trees = KnownApps.bySlug.getValue("trees-app")
        assertNull(trees.setupGuide)
        val settings = Settings()
        val needsSetup = trees.setupGuide != null && !settings.isSetupDone(trees.slug)
        assertFalse(needsSetup)
        assertEquals(
            AppState.RUNNING,
            AppPresentation.resolveState(installed = true, enabled = true, running = true, needsSetup = needsSetup),
        )
    }

    @Test
    fun `marking Done and undoing transitions between NEEDS_SETUP and live detection`() {
        val urnetwork = KnownApps.bySlug.getValue("urnetwork")
        assertNotNull(urnetwork.setupGuide)

        val initial = Settings()
        assertFalse(initial.isSetupDone("urnetwork"))
        assertEquals(
            AppState.NEEDS_SETUP,
            AppPresentation.resolveState(true, true, running = true, needsSetup = !initial.isSetupDone("urnetwork")),
        )

        val afterDone = initial.withSetupDone("urnetwork", NOW)
        assertTrue(afterDone.isSetupDone("urnetwork"))
        assertEquals(
            AppState.RUNNING,
            AppPresentation.resolveState(true, true, running = true, needsSetup = !afterDone.isSetupDone("urnetwork")),
        )

        val afterUndo = afterDone.withoutSetupDone("urnetwork")
        assertFalse(afterUndo.isSetupDone("urnetwork"))
        assertEquals(
            AppState.NEEDS_SETUP,
            AppPresentation.resolveState(true, true, running = true, needsSetup = !afterUndo.isSetupDone("urnetwork")),
        )
    }

    @Test
    fun `uninstall clears the Done mark so a later reinstall shows setup steps again`() {
        val afterDone = Settings().withSetupDone("urnetwork", NOW)
        assertTrue(afterDone.isSetupDone("urnetwork"))

        // User uninstalls URnetwork (only trees-app remains installed).
        val afterUninstall = afterDone.pruneUninstalledSetup(setOf("trees-app"))
        assertFalse(afterUninstall.isSetupDone("urnetwork"))

        // User later reinstalls URnetwork: setup is needed again.
        assertEquals(
            AppState.NEEDS_SETUP,
            AppPresentation.resolveState(true, true, running = true, needsSetup = !afterUninstall.isSetupDone("urnetwork")),
        )

        // Uninstall + reinstall with no refresh in between: firstInstallTime > doneAt still clears the mark.
        val afterReinstallWithoutScan = afterDone.pruneUninstalledSetup(
            installedSlugs = setOf("trees-app", "urnetwork"),
            firstInstallTimes = mapOf("urnetwork" to NOW + 60_000L),
        )
        assertFalse(afterReinstallWithoutScan.isSetupDone("urnetwork"))
    }

    @Test
    fun `upgrade from 1_3_2 has no stored setupDoneAt so already-installed URnetwork shows setup once`() {
        val decoded = Settings.decodeSetupDone(null)
        assertTrue(decoded.isEmpty())
        val upgraded = Settings(setupCompleted = true, setupDoneAt = decoded)
        assertFalse(upgraded.isSetupDone("urnetwork"))
        assertEquals(
            AppState.NEEDS_SETUP,
            AppPresentation.resolveState(true, true, running = true, needsSetup = !upgraded.isSetupDone("urnetwork")),
        )
    }

    @Test
    fun `setupDoneAt round-trips through DataStore encoding and ignores malformed entries`() {
        val original = mapOf("urnetwork" to 1700000000000L, "proxybase-xyz" to 1700000005000L)
        val encoded = Settings.encodeSetupDone(original)
        assertEquals(original, Settings.decodeSetupDone(encoded))
        assertEquals(original, Settings.decodeSetupDone(encoded + setOf("bad", ":123", "slug:notanumber", "slug:0")))
    }

    @Test
    fun `NEEDS_SETUP uses calm INFO tone, sorts after STOPPED and before RUNNING, and leads verdict when nothing is stopped`() {
        assertEquals(Tone.INFO, AppState.NEEDS_SETUP.tone())
        assertTrue(AppPresentation.attentionRank(AppState.STOPPED) < AppPresentation.attentionRank(AppState.NEEDS_SETUP))
        assertTrue(AppPresentation.attentionRank(AppState.NEEDS_SETUP) < AppPresentation.attentionRank(AppState.RUNNING))
        assertFalse(EarningsPresentation.showsPerAppEarnings(AppState.NEEDS_SETUP))

        val board = Situations.withSetupNeeded
        val ur = board.watched.first { it.slug == "urnetwork" }
        assertEquals(AppState.NEEDS_SETUP, ur.state)
        assertEquals("3 steps left", ur.rowLine(English, NOW))

        val verdict = board.verdict(English)
        assertEquals(Tone.INFO, verdict.tone)
        assertEquals(1, verdict.count)
        assertEquals("Finish setup for URnetwork", verdict.title)
    }

    @Test
    fun `low upload hint shows only after 24h post-Done with usage access and under 1 KB uploaded`() {
        val urnetwork = KnownApps.bySlug.getValue("urnetwork")
        val lowTxStatus = AppStatus("urnetwork", running = true, notificationActive = true, netTx24h = 512L, netRx24h = 50_000L)
        val highTxStatus = AppStatus("urnetwork", running = true, notificationActive = true, netTx24h = 50_000L, netRx24h = 50_000L)

        fun boardFor(status: AppStatus, doneAt: Long?, usage: Boolean = true): com.cashpilot.android.ui.board.Board {
            val settings = if (doneAt != null) Settings(setupCompleted = true).withSetupDone("urnetwork", doneAt) else Settings(setupCompleted = true)
            val display = listOf(
                AppDisplayInfo(
                    app = urnetwork,
                    state = AppPresentation.resolveState(true, true, status.running, needsSetup = !settings.isSetupDone("urnetwork")),
                    status = status,
                ),
            )
            return Situations.board(display, settings = settings, usage = usage)
        }

        // 25 hours after Done, < 1 KB uploaded -> hint shown.
        val bShow = boardFor(lowTxStatus, NOW - LOW_UPLOAD_HINT_AFTER_MS - 3_600_000L)
        assertTrue(bShow.showsLowUploadHint(bShow.watched.single()))

        // Only 2 hours after Done -> too early, no hint.
        val bEarly = boardFor(lowTxStatus, NOW - 2 * 3_600_000L)
        assertFalse(bEarly.showsLowUploadHint(bEarly.watched.single()))

        // Over 1 KB uploaded -> no hint.
        val bTraffic = boardFor(highTxStatus, NOW - LOW_UPLOAD_HINT_AFTER_MS - 3_600_000L)
        assertFalse(bTraffic.showsLowUploadHint(bTraffic.watched.single()))

        // Usage access off -> not measured, no hint.
        val bNoUsage = boardFor(lowTxStatus, NOW - LOW_UPLOAD_HINT_AFTER_MS - 3_600_000L, usage = false)
        assertFalse(bNoUsage.showsLowUploadHint(bNoUsage.watched.single()))
    }

    @Test
    fun `heartbeat reports unfinished setup as unknown instead of running without changing wire format`() {
        val detected = listOf(
            AppStatus("urnetwork", running = true, notificationActive = true, netTx24h = 5000L, netRx24h = 5000L),
            AppStatus("trees-app", running = true, notificationActive = true, netTx24h = 5000L, netRx24h = 5000L),
        )
        val notDone = Heartbeat.appsForReport(detected, Settings())
        assertNull(notDone.first { it.slug == "urnetwork" }.running)
        assertEquals("unknown", Detection.wireStatus(notDone.first { it.slug == "urnetwork" }.running))
        assertEquals(true, notDone.first { it.slug == "trees-app" }.running)

        val done = Heartbeat.appsForReport(detected, Settings().withSetupDone("urnetwork", NOW))
        assertEquals(true, done.first { it.slug == "urnetwork" }.running)
        assertEquals("running", Detection.wireStatus(done.first { it.slug == "urnetwork" }.running))
    }
}
