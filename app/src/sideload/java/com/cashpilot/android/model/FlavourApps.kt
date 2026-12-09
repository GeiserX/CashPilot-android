package com.cashpilot.android.model

/**
 * Apps only the sideload build (GitHub Releases, F-Droid) watches. None of
 * them can sit in a Google Play listing: Honeygain, Repocket, PacketStream and
 * Noderr ship their Android app outside Play, and Play Protect removes Uprock's.
 * The play flavour's FlavourApps has an empty list, and the package queries
 * for these apps live in src/sideload/AndroidManifest.xml.
 *
 * Package names come from each provider's own APK: PacketStream's
 * dist/android/version.json and `aapt2 dump badging` of its APK and Noderr's,
 * the APKMirror listing for Honeygain and Repocket, and an installed Uprock.
 */
object FlavourApps {
    val extra = listOf(
        MonitoredApp("honeygain", "com.honeygain.make.money", "Honeygain",
            referralUrl = "https://dashboard.honeygain.com/ref/SERGIB4014"),
        MonitoredApp("repocket", "com.app.repocket", "Repocket",
            referralUrl = "https://link.repocket.com/b1zM"),
        MonitoredApp("packetstream", "io.packetstream.packeter", "PacketStream",
            referralUrl = "https://packetstream.io/?psr=7xgZ"),
        MonitoredApp("noderr", "com.noderr.micronode", "Noderr",
            downloadUrl = "https://micronodes.noderr.xyz/"),
        MonitoredApp("uprock", "com.uprock.mining", "Uprock",
            referralUrl = "https://link.uprock.com/i/33e8492e"),
    )
}
