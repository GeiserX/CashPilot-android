package com.cashpilot.android.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.cashpilot.android.R
import kotlinx.serialization.Serializable

@Serializable
enum class AppCategory { BANDWIDTH, DEPIN, SMS }

/** Where a person gets the app. PROVIDER_SITE: no link reaches it without signing up on the provider's website first. */
@Serializable
enum class InstallSource { GOOGLE_PLAY, DIRECT_APK, PROVIDER_SITE }

@Serializable
enum class PayoutType { CASH, CASH_AND_CRYPTO, CRYPTO, TOKEN_SEASONS, POINTS_PRELAUNCH, TESTNET_POINTS }

/** One step the user must take inside another app before it earns. */
@Serializable
data class SetupStep(
    @StringRes val titleRes: Int,
    @StringRes val detailRes: Int? = null,
)

/**
 * Verified extra setup an app requires after install and sign-in before it
 * shares or earns. Stored as data on [MonitoredApp] so only apps with a
 * verified extra step carry one.
 */
@Serializable
data class AppSetupGuide(
    /** Short line shown before install on the supported apps list. */
    @StringRes val preInstallHintRes: Int,
    /** One line explaining why installing and signing in is not enough. */
    @StringRes val whyRes: Int,
    /** Ordered steps using the other app's own labels. */
    val steps: List<SetupStep>,
    /** Plain disclosure of what turning sharing on means for the user's connection. */
    @StringRes val disclosureRes: Int,
)

/**
 * A passive income app that CashPilot monitors on this device.
 * The slug matches the CashPilot service catalog (e.g. "honeygain", "earnapp").
 */
@Serializable
data class MonitoredApp(
    val slug: String,
    val packageName: String,
    val displayName: String,
    /** Web referral sign-up URL. Null when the provider has no referral programme. */
    val referralUrl: String? = null,
    /**
     * Direct APK or provider download page for apps distributed outside Google Play.
     * Null unless [installSource] is DIRECT_APK. May be set alongside [referralUrl].
     */
    val downloadUrl: String? = null,
    val category: AppCategory = AppCategory.BANDWIDTH,
    val installSource: InstallSource = InstallSource.GOOGLE_PLAY,
    val payoutType: PayoutType = PayoutType.CASH,
    @DrawableRes val logoRes: Int = 0,
    /** Other packages that count as this same app, such as its Google Play edition. */
    val extraPackages: List<String> = emptyList(),
    /** Verified extra setup steps required after install and sign-in, or null if none. */
    val setupGuide: AppSetupGuide? = null,
) {
    /** Every package that counts as this app, [packageName] first. */
    val packages: List<String> get() = listOf(packageName) + extraPackages
}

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
        MonitoredApp(
            slug = "trees-app",
            packageName = "com.trees.treesapp",
            displayName = "Trees App",
            referralUrl = "https://api.trees.app/invite/?invite_code=Q73XKFB3",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.CASH,
            logoRes = R.drawable.logo_trees_app,
        ),
        MonitoredApp(
            slug = "mysterium",
            packageName = "network.mysterium.provider",
            displayName = "MystNodes",
            referralUrl = "https://mystnodes.co/?referral_code=do7v7YOoBBpbOstKQovX2pUvZYKia4ZhH3QIdNtE",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.CRYPTO,
            logoRes = R.drawable.logo_mysterium,
        ),
        MonitoredApp(
            slug = "bytelixir",
            packageName = "com.bytelixir.blapp",
            displayName = "Bytelixir",
            referralUrl = "https://bytelixir.com/r/OYEIRE0VSZBZ",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.CRYPTO,
            logoRes = R.drawable.logo_bytelixir,
        ),
        MonitoredApp(
            slug = "wipter",
            packageName = "com.wipter.app",
            displayName = "Wipter",
            referralUrl = "https://wipter.com/register?via=FB1373FBDA",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.CRYPTO,
            logoRes = R.drawable.logo_wipter,
        ),
        MonitoredApp(
            slug = "urnetwork",
            packageName = "com.bringyour.network",
            displayName = "URnetwork",
            referralUrl = "https://ur.io/c?bonus=1Q3G19",
            category = AppCategory.BANDWIDTH,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.CRYPTO,
            logoRes = R.drawable.logo_urnetwork,
            setupGuide = AppSetupGuide(
                preInstallHintRes = R.string.setup_hint_urnetwork,
                whyRes = R.string.setup_why_urnetwork,
                steps = listOf(
                    SetupStep(R.string.setup_urnetwork_step1_title, R.string.setup_urnetwork_step1_detail),
                    SetupStep(R.string.setup_urnetwork_step2_title, R.string.setup_urnetwork_step2_detail),
                    SetupStep(R.string.setup_urnetwork_step3_title, R.string.setup_urnetwork_step3_detail),
                ),
                disclosureRes = R.string.setup_disclosure_urnetwork,
            ),
        ),
        MonitoredApp(
            slug = "nodle",
            packageName = "io.nodle.cash",
            displayName = "Nodle Cash",
            referralUrl = "https://join.nodle.com/p/YDFoLA4iO08LI7igSskPjw",
            category = AppCategory.DEPIN,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.CRYPTO,
            logoRes = R.drawable.logo_nodle,
        ),
        MonitoredApp(
            slug = "grass",
            packageName = "io.getgrass.www",
            displayName = "Grass",
            referralUrl = "https://app.grass.io/register?referralCode=kn8FNEPnUr2tMqE",
            category = AppCategory.DEPIN,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.TOKEN_SEASONS,
            logoRes = R.drawable.logo_grass,
        ),
        MonitoredApp(
            slug = "nodepay",
            packageName = "ai.nodepay.mobileapp",
            displayName = "Nodepay",
            referralUrl = "https://nodepay.ai/ref/0wzzyznen64j9zx",
            category = AppCategory.DEPIN,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.TOKEN_SEASONS,
            logoRes = R.drawable.logo_nodepay,
        ),
        MonitoredApp(
            slug = "teneo",
            packageName = "teneo.node",
            displayName = "Teneo",
            referralUrl = "https://hub.teneo.pro/signup?ref=PSA3BHPJ",
            category = AppCategory.DEPIN,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.POINTS_PRELAUNCH,
            logoRes = R.drawable.logo_teneo,
        ),
        MonitoredApp(
            slug = "titan",
            packageName = "com.titan_network_vip.titan_app",
            displayName = "Titan Network",
            referralUrl = "https://edge.titannet.info/signup?inviteCode=2GKKJ495",
            category = AppCategory.DEPIN,
            installSource = InstallSource.GOOGLE_PLAY,
            payoutType = PayoutType.POINTS_PRELAUNCH,
            logoRes = R.drawable.logo_titan,
        ),
    )

    val all = everywhere + FlavourApps.extra

    val byPackage = all.flatMap { app -> app.packages.map { it to app } }.toMap()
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
