package com.cashpilot.android

/** Names that nothing on Google Play may show: not the Play build, not the store screenshots. */
object OffPlayNames {
    /** The apps only the sideload build watches. KnownAppsTest compares this with the real list. */
    val SIDELOAD_ONLY = setOf(
        "Honeygain", "EarnApp", "Earn.fm", "PacketStream", "ByteBenefit",
        "Traffmonetizer", "AntGain", "ProxyBase Markets", "Uprock",
    )

    /** Apps no build watches any more. */
    val DROPPED = setOf("IPRoyal", "Repocket", "Noderr", "Titan", "Nodepay")

    fun isIn(text: String): Boolean = (SIDELOAD_ONLY + DROPPED).any { text.contains(it, ignoreCase = true) }
}
