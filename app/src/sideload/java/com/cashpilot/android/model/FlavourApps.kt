package com.cashpilot.android.model

import com.cashpilot.android.R

/**
 * Apps only the sideload build (GitHub Releases, F-Droid) watches. None of
 * them can sit in a Google Play listing: they ship direct APKs outside Google
 * Play or are removed by Play Protect. EarnApp gives its APK only after
 * sign-up, and the Uprock site sends Android to a Google Play listing that
 * no longer exists, so those two have no download link.
 *
 * The play flavour's FlavourApps has an empty list, and the package queries
 * for these apps live in src/sideload/AndroidManifest.xml.
 */
object FlavourApps {
    val extra = listOf(
        MonitoredApp(
            slug = "honeygain",
            packageName = "com.honeygain.make.money",
            displayName = "Honeygain",
            referralUrl = "https://dashboard.honeygain.com/ref/SERGIB4014",
            downloadUrl = "https://download.honeygain.com/android-app/honeygain_app.apk",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.DIRECT_APK,
            payoutType = PayoutType.CASH_AND_CRYPTO,
            logoRes = R.drawable.logo_honeygain,
        ),
        MonitoredApp(
            slug = "earnapp",
            packageName = "com.brd.earnapp",
            displayName = "EarnApp",
            referralUrl = "https://earnapp.com/i/TSMD9wSm",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.PROVIDER_SITE,
            payoutType = PayoutType.CASH,
            logoRes = R.drawable.logo_earnapp,
            // The Google Play edition, the only one 1.2.0 watched. Phones still run it.
            extraPackages = listOf("com.brd.earnapp.play"),
        ),
        MonitoredApp(
            slug = "earnfm",
            packageName = "com.earn_fm.app",
            displayName = "Earn.fm",
            referralUrl = "https://earn.fm/ref/GEISYB91",
            downloadUrl = "https://sdk-cdn.earn.fm/earnfm-release.apk",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.DIRECT_APK,
            payoutType = PayoutType.CASH_AND_CRYPTO,
            logoRes = R.drawable.logo_earnfm,
        ),
        MonitoredApp(
            slug = "packetstream",
            packageName = "io.packetstream.packeter",
            displayName = "PacketStream",
            referralUrl = "https://packetstream.io/?psr=7xgZ",
            downloadUrl = "https://client-dl.packetstream.io/dist/android/packeter-latest.apk",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.DIRECT_APK,
            payoutType = PayoutType.CASH,
            logoRes = R.drawable.logo_packetstream,
        ),
        MonitoredApp(
            slug = "bytebenefit",
            packageName = "io.bytebenefit.app",
            displayName = "ByteBenefit",
            referralUrl = "https://bytebenefit.io/invited?ref=Brl4z3",
            downloadUrl = "https://app.bytebenefit.io/download/latest-android-build",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.DIRECT_APK,
            payoutType = PayoutType.CASH_AND_CRYPTO,
            logoRes = R.drawable.logo_bytebenefit,
        ),
        MonitoredApp(
            slug = "traffmonetizer",
            packageName = "com.traffmonetizer.client",
            displayName = "Traffmonetizer",
            referralUrl = "https://traffmonetizer.io/?aff=2111758",
            // The Android link on the provider's own dashboard, app.traffmonetizer.io.
            // Its public downloads page lists only Windows and Docker.
            downloadUrl = "https://data.traffmonetizer.io/downloads/android/app-production-release.apk",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.DIRECT_APK,
            payoutType = PayoutType.CASH_AND_CRYPTO,
            logoRes = R.drawable.logo_traffmonetizer,
        ),
        MonitoredApp(
            slug = "antgain",
            packageName = "com.antgain.mobile",
            displayName = "AntGain",
            referralUrl = "https://link.antgain.app/L3R06636",
            downloadUrl = "https://antgain.app/download",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.DIRECT_APK,
            payoutType = PayoutType.CASH_AND_CRYPTO,
            logoRes = R.drawable.logo_antgain,
        ),
        MonitoredApp(
            slug = "proxybase-xyz",
            packageName = "xyz.proxybase.desktop",
            displayName = "ProxyBase Markets",
            referralUrl = "https://proxybase.xyz/console?ref=cashpilot",
            downloadUrl = "https://github.com/proxybasehq/proxybase-gui/releases/latest",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.DIRECT_APK,
            payoutType = PayoutType.CRYPTO,
            logoRes = R.drawable.logo_proxybase_xyz,
            setupGuide = AppSetupGuide(
                preInstallHintRes = R.string.setup_hint_proxybase,
                whyRes = R.string.setup_why_proxybase,
                steps = listOf(
                    SetupStep(R.string.setup_proxybase_step1_title, R.string.setup_proxybase_step1_detail),
                    SetupStep(R.string.setup_proxybase_step2_title, R.string.setup_proxybase_step2_detail),
                ),
                disclosureRes = R.string.setup_disclosure_proxybase,
            ),
        ),
        MonitoredApp(
            slug = "uprock",
            packageName = "com.uprock.mining",
            displayName = "Uprock",
            referralUrl = "https://link.uprock.com/i/33e8492e",
            category = AppCategory.DEPIN,
            installSource = InstallSource.PROVIDER_SITE,
            payoutType = PayoutType.CRYPTO,
            logoRes = R.drawable.logo_uprock,
        ),
    )
}
