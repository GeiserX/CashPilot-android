package com.cashpilot.android

import com.cashpilot.android.model.InstallSource
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.MonitoredApp
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class KnownAppsTest {

    @Test
    fun `all apps have unique slugs`() {
        val slugs = KnownApps.all.map { it.slug }
        assertEquals(slugs.size, slugs.toSet().size, "Duplicate slugs found")
    }

    @Test
    fun `all apps have unique package names`() {
        val packages = KnownApps.all.flatMap { it.packages }
        assertEquals(packages.size, packages.toSet().size, "Duplicate package names found")
    }

    @Test
    fun `byPackage map contains all entries`() {
        assertEquals(KnownApps.all.sumOf { it.packages.size }, KnownApps.byPackage.size)
    }

    @Test
    fun `bySlug map contains all entries`() {
        assertEquals(KnownApps.all.size, KnownApps.bySlug.size)
    }

    @Test
    fun `byPackage lookup returns correct app`() {
        val app = KnownApps.byPackage["com.trees.treesapp"]
        assertNotNull(app)
        assertEquals("trees-app", app!!.slug)
        assertEquals("Trees App", app.displayName)
        if (BuildConfig.FLAVOR == "sideload") {
            val earnapp = KnownApps.byPackage["com.brd.earnapp"]
            assertNotNull(earnapp)
            assertEquals("earnapp", earnapp!!.slug)
            assertEquals("EarnApp", earnapp.displayName)
        }
    }

    @Test
    fun `each build watches exactly its own apps`() {
        val slugs = KnownApps.all.map { it.slug }.toSet()
        when (BuildConfig.FLAVOR) {
            "play" -> {
                assertEquals(emptySet<String>(), slugs intersect SIDELOAD_ONLY)
                assertEquals(8, KnownApps.all.size)
            }
            "sideload" -> {
                assertEquals(SIDELOAD_ONLY, slugs intersect SIDELOAD_ONLY)
                assertEquals(17, KnownApps.all.size)
            }
            else -> fail("unknown flavour ${BuildConfig.FLAVOR}")
        }
        // IPRoyal Pawns and Repocket ended bandwidth sharing in 2026.
        assertFalse("iproyal" in slugs)
        assertFalse("repocket" in slugs)
        // Dropped in 1.3.2.
        assertFalse("noderr" in slugs)
    }

    @Test
    fun `an app left out on purpose does not come back`() {
        val back = LEFT_OUT.filter { KnownApps.byPackage.containsKey(it.packageName) || KnownApps.bySlug.containsKey(it.slug) }
        assertTrue(back.isEmpty(), back.joinToString("\n") { "${it.slug} (${it.packageName}) is in KnownApps again. ${it.reason} Read ${it.record} before you add it." })
    }

    @Test
    fun `the sideload-only apps are not in the list every build gets`() {
        assertEquals(emptySet<String>(), KnownApps.everywhere.map { it.slug }.toSet() intersect SIDELOAD_ONLY)
    }

    @Test
    fun `the list of names kept off Google Play has every sideload-only app`() {
        if (BuildConfig.FLAVOR != "sideload") return
        assertEquals((KnownApps.all - KnownApps.everywhere.toSet()).map { it.displayName }.toSet(), OffPlayNames.SIDELOAD_ONLY)
    }

    @Test
    fun `no text the Play build ships names an app it does not watch`() {
        val files = listOf("src/main/res", "src/play/res").map(::File).filter { it.isDirectory }.flatMap { res ->
            res.listFiles().orEmpty().filter { it.name.startsWith("values") }
                .flatMap { dir -> dir.listFiles().orEmpty().filter { it.extension == "xml" } }
        }
        // The parser leaves the comments out, so they may name any app.
        val texts = files.flatMap { file ->
            val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement.childNodes
            (0 until nodes.length).map { nodes.item(it) }.filterIsInstance<Element>()
                .map { "${file.parentFile.name}/${file.name} ${it.getAttribute("name")}" to it.textContent }
        }
        assertTrue(texts.count { it.first.endsWith(" no_apps_body") } == 20, "expected the text of 20 languages, so not everything was checked")
        val bad = texts.filter { OffPlayNames.isIn(it.second) }
        assertTrue(bad.isEmpty(), "text for every build that names an app Google Play leaves out:\n" + bad.joinToString("\n") { "${it.first}: ${it.second.trim()}" })
    }

    @Test
    fun `install source, download url, referral url and logo invariants hold`() {
        KnownApps.all.forEach { app ->
            assertTrue(app.logoRes != 0, "${app.slug}: missing official logo drawable")
            if (app.referralUrl != null) {
                assertTrue(app.referralUrl.startsWith("https://"), "${app.slug}: referralUrl must be https")
            }
            when (app.installSource) {
                InstallSource.DIRECT_APK -> {
                    assertNotNull(app.downloadUrl, "${app.slug}: direct APK app must have a downloadUrl")
                    assertTrue(app.downloadUrl!!.startsWith("https://"), "${app.slug}: downloadUrl must be https")
                }
                InstallSource.PROVIDER_SITE -> {
                    assertNull(app.downloadUrl, "${app.slug}: an app got only by signing up should have null downloadUrl")
                    assertNotNull(app.referralUrl, "${app.slug}: without a sign-up link this app would offer nothing")
                }
                InstallSource.GOOGLE_PLAY -> {
                    assertNull(app.downloadUrl, "${app.slug}: Google Play app should have null downloadUrl")
                }
            }
        }
    }

    @Test
    fun `all apps have non-empty slug and packageName`() {
        KnownApps.all.forEach { app ->
            assertTrue(app.slug.isNotBlank(), "App has blank slug: $app")
            assertTrue(app.packageName.isNotBlank(), "App has blank packageName: $app")
            assertTrue(app.displayName.isNotBlank(), "App has blank displayName: $app")
        }
    }

    @Test
    fun `teneo has referral url`() {
        assertEquals("https://hub.teneo.pro/signup?ref=PSA3BHPJ", KnownApps.bySlug["teneo"]!!.referralUrl)
    }

    @Test
    fun `mysterium has referral url`() {
        val app = KnownApps.bySlug["mysterium"]
        assertNotNull(app)
        assertNotNull(app!!.referralUrl)
        assertTrue(app.referralUrl!!.startsWith("https://"))
    }

    @Test
    fun `nodle has referral url`() {
        assertEquals("https://join.nodle.com/p/YDFoLA4iO08LI7igSskPjw", KnownApps.bySlug["nodle"]!!.referralUrl)
    }

    @Test
    fun `wipter has referral url`() {
        assertEquals("https://wipter.com/register?via=FB1373FBDA", KnownApps.bySlug["wipter"]!!.referralUrl)
    }

    /**
     * The referral links in KnownApps are copied by hand from the CashPilot web
     * catalog, and a copy drifts: Wipter's code reached the catalog after the
     * last sync, and 1.0.1 shipped without it. This reads each app's catalog
     * entry from the web repository's main branch and fails when the phone's
     * link differs.
     *
     * The rule follows the catalog's own meaning of `referral.code`. An entry
     * with a code has a signup_url that carries it, so the phone must open
     * exactly that URL. An entry without a code has no referral, so the phone
     * opens the store page (referralUrl null).
     *
     * It needs the network, as Robolectric's first jar download does. A failed
     * fetch fails the test and says it is a fetch failure, not drift: a drift
     * check that passes when it cannot read the catalog checks nothing.
     *
     * It runs only with CATALOG_DRIFT=1, which .github/workflows/catalog-drift.yml
     * sets on a schedule and on each push to main, never on a pull request. A
     * referral change on the web side must not turn an unrelated PR here red,
     * as Desktop's catalog-drift.yml never runs on PRs either.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "CATALOG_DRIFT", matches = "1")
    fun `every referral url matches the web catalog`() {
        val drift = KnownApps.all.mapNotNull { app ->
            val entry = catalog[app.slug]
                ?: return@mapNotNull "${app.slug}: no services/<folder>/${app.slug}.yml in the catalog. A slug must match the catalog's file name."
            val block = entry.lines()
                .dropWhile { !it.startsWith("referral:") }
                .drop(1)
                .takeWhile { it.isBlank() || it.startsWith(" ") }
            fun field(key: String) = block.firstNotNullOfOrNull {
                Regex("""^  $key:\s*"?([^"\s]+)""").find(it)?.groupValues?.get(1)
            }
            val signupUrl = field("signup_url")
            assertNotNull(signupUrl, "${app.slug} has no referral.signup_url. The catalog layout changed; fix this test.")
            val expected = if (field("code") != null) signupUrl else null
            if (app.referralUrl == expected) null else "${app.slug}: the phone opens ${app.referralUrl}, the catalog says $expected"
        }
        assertTrue(drift.isEmpty(), "Referral links differ from the web catalog. Update MonitoredApp.kt:\n" + drift.joinToString("\n"))
    }

    /**
     * Every live catalogue entry that runs on Android must be watched by the
     * sideload build, and by the play build unless it is in [SIDELOAD_ONLY].
     * "Live" is `status: active` or `status: beta`; `platforms:` must list
     * `android`. So a provider the catalogue adds for Android, or one it marks
     * dead, fails the weekly drift run until this app follows. The reverse
     * holds too: an app watched here that the catalogue no longer lists as a
     * live Android earner fails.
     *
     * Same switch as the referral check: CATALOG_DRIFT=1 only.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "CATALOG_DRIFT", matches = "1")
    fun `the app watches every live Android earner in the catalog`() {
        val live = catalog.filter { (_, entry) ->
            val top = entry.lines()
            val status = top.firstNotNullOfOrNull { Regex("""^status:\s*"?(\w+)""").find(it)?.groupValues?.get(1) }
            val platforms = top.firstNotNullOfOrNull { Regex("""^platforms:\s*\[([^\]]*)]""").find(it)?.groupValues?.get(1) }
                ?.split(",")?.map { it.trim() }.orEmpty()
            status in setOf("active", "beta") && "android" in platforms
        }.keys
        assertTrue(live.size >= 10, "Only ${live.size} live Android entries found; the catalog layout changed, fix this test.")
        val expected = if (BuildConfig.FLAVOR == "play") live - SIDELOAD_ONLY else live
        val watched = KnownApps.all.map { it.slug }.toSet()
        assertEquals(
            expected.sorted(),
            watched.sorted(),
            "The ${BuildConfig.FLAVOR} build should watch exactly the live Android earners in the catalog. " +
                "Missing: ${expected - watched}. Not live on Android in the catalog: ${watched - expected}.",
        )
    }

    @Test
    fun `monitored app data class equality`() {
        val a = MonitoredApp("test", "com.test", "Test App")
        val b = MonitoredApp("test", "com.test", "Test App")
        assertEquals(a, b)
    }

    @Test
    fun `monitored app with different referral urls are not equal`() {
        val a = MonitoredApp("test", "com.test", "Test", referralUrl = "https://a.com")
        val b = MonitoredApp("test", "com.test", "Test", referralUrl = "https://b.com")
        assertNotEquals(a, b)
    }

    private companion object {
        /** Read once for both drift checks. */
        val catalog by lazy { WebCatalog().read() }

        /**
         * The catalogue's live Android earners the play build leaves out because
         * they distribute direct APKs outside Google Play or are removed by
         * Play Protect.
         */
        val SIDELOAD_ONLY = setOf(
            "honeygain", "earnapp", "earnfm", "packetstream", "bytebenefit",
            "traffmonetizer", "antgain", "proxybase-xyz", "uprock",
        )

        class LeftOut(val slug: String, val packageName: String, val reason: String, val record: String)

        /** Services whose Android app no build watches, on purpose. The record has the reasons and the sources. */
        val LEFT_OUT = listOf(
            LeftOut(
                slug = "titan",
                packageName = "com.titan_network_vip.titan_app",
                reason = "Titan's own guide opens its Android app only for China, and we found no evidence that it pays elsewhere.",
                record = "https://github.com/GeiserX/CashPilot/blob/main/docs/discontinued-services.md#titan-network-on-android",
            ),
            LeftOut(
                slug = "nodepay",
                packageName = "ai.nodepay.mobileapp",
                reason = "The Nodepay Android app no longer earns on the phone: it only sends you to the website.",
                record = "https://github.com/GeiserX/CashPilot/blob/main/docs/guides/nodepay.md",
            ),
        )
    }
}
