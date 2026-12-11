package com.cashpilot.android.model

import kotlinx.serialization.Serializable

/**
 * A passive income app that CashPilot monitors on this device.
 * The slug matches the CashPilot service catalog (e.g. "honeygain", "earnapp").
 */
@Serializable
data class MonitoredApp(
    val slug: String,
    val packageName: String,
    val displayName: String,
    /** Web referral URL (opens browser, tracks referral, redirects to Play Store). Null = direct Play Store link. */
    val referralUrl: String? = null,
    /**
     * Where to get an app that has no referral link and is not on Google Play,
     * such as the provider's own APK page. Null = the Play Store page.
     */
    val downloadUrl: String? = null,
)

/**
 * The earning apps this build watches: the ones every build watches, plus
 * [FlavourApps.extra] from the build's flavour (src/sideload or src/play).
 *
 * A slug matches the file name of the app's entry in the CashPilot catalogue
 * (services/<folder>/<slug>.yml). KnownAppsTest checks the list against every
 * live catalogue entry that runs on Android, so a new Android earner there
 * fails the weekly drift run until it is added here or listed as left out.
 */
object KnownApps {
    /** Apps every build watches. Each one is on Google Play. */
    val everywhere = listOf(
        MonitoredApp("earnapp", "com.brd.earnapp.play", "EarnApp",
            referralUrl = "https://earnapp.com/i/TSMD9wSm"),
        MonitoredApp("mysterium", "network.mysterium.provider", "MystNodes",
            referralUrl = "https://mystnodes.co/?referral_code=do7v7YOoBBpbOstKQovX2pUvZYKia4ZhH3QIdNtE"),
        MonitoredApp("traffmonetizer", "com.traffmonetizer.client", "Traffmonetizer",
            referralUrl = "https://traffmonetizer.io/?aff=2111758"),
        MonitoredApp("bytelixir", "com.bytelixir.blapp", "Bytelixir",
            referralUrl = "https://bytelixir.com/r/OYEIRE0VSZBZ"),
        MonitoredApp("bytebenefit", "io.bytebenefit.app", "ByteBenefit",
            referralUrl = "https://bytebenefit.io/invited?ref=Brl4z3"),
        MonitoredApp("grass", "io.getgrass.www", "Grass",
            referralUrl = "https://app.grass.io/register?referralCode=kn8FNEPnUr2tMqE"),
        MonitoredApp("titan", "com.titan_network_vip.titan_app", "Titan Network",
            referralUrl = "https://edge.titannet.info/signup?inviteCode=2GKKJ495"),
        MonitoredApp("nodle", "io.nodle.cash", "Nodle Cash",
            referralUrl = "https://join.nodle.com/p/YDFoLA4iO08LI7igSskPjw"),
        MonitoredApp("wipter", "com.wipter.app", "Wipter",
            referralUrl = "https://wipter.com/register?via=FB1373FBDA"),
        MonitoredApp("nodepay", "ai.nodepay.mobileapp", "Nodepay",
            referralUrl = "https://nodepay.ai/ref/0wzzyznen64j9zx"),
        MonitoredApp("teneo", "teneo.node", "Teneo",
            referralUrl = "https://hub.teneo.pro/signup?ref=PSA3BHPJ"),
        MonitoredApp("trees-app", "com.trees.treesapp", "Trees App",
            referralUrl = "https://api.trees.app/invite/?invite_code=Q73XKFB3"),
    )

    val all = everywhere + FlavourApps.extra

    val byPackage = all.associateBy { it.packageName }
    val bySlug = all.associateBy { it.slug }

    /**
     * The apps version 1.1.0 watched, the last release before the flavours.
     * A user who saved settings on 1.1.0 has an enabled list that predates
     * every app added since; SettingsStore treats these as already seen, so
     * the new ones start enabled instead of silently off.
     */
    val watchedIn110 = setOf(
        "earnapp", "iproyal", "mysterium", "traffmonetizer", "bytelixir",
        "bytebenefit", "grass", "titan", "nodle", "wipter",
    )
}
