package io.github.eggplants.findap.wifi

/**
 * One access point a scan heard. A network (SSID) may have several: one per band, and one per node
 * of a mesh, each with its own [bssid]; the hunt follows one BSSID.
 *
 * [timestampMicros] is when it was last heard, on the elapsedRealtime clock.
 */
data class AccessPoint(
    val bssid: String,
    val ssid: String,
    val frequencyMhz: Int,
    val rssi: Int,
    val timestampMicros: Long,
    val secured: Boolean,
) {
    val band: Band?
        get() = Band.of(frequencyMhz)

    val channel: Int?
        get() = channelOf(frequencyMhz)
}

enum class Band(val label: String) {
    GHZ_2_4("2.4 GHz"),
    GHZ_5("5 GHz"),
    GHZ_6("6 GHz"),
    GHZ_60("60 GHz");

    companion object {
        fun of(frequencyMhz: Int): Band? =
            when (frequencyMhz) {
                in 2400..2500 -> GHZ_2_4
                in 4900..5900 -> GHZ_5
                in 5925..7125 -> GHZ_6
                in 58_000..71_000 -> GHZ_60
                else -> null
            }
    }
}

/** The IEEE 802.11 channel number of a centre frequency, or null for one outside the bands. */
fun channelOf(frequencyMhz: Int): Int? =
    when (Band.of(frequencyMhz)) {
        Band.GHZ_2_4 -> if (frequencyMhz == 2484) 14 else (frequencyMhz - 2407) / 5
        Band.GHZ_5 -> (frequencyMhz - 5000) / 5
        // 5935 MHz is channel 2, the odd one out; the rest count from 5950.
        Band.GHZ_6 -> if (frequencyMhz == 5935) 2 else (frequencyMhz - 5950) / 5
        Band.GHZ_60 -> (frequencyMhz - 56_160) / 2160
        null -> null
    }

/** SSIDs as Android gives them: quoted when UTF-8, bare hex otherwise, "<unknown ssid>" if none. */
fun cleanSsid(raw: String?): String {
    if (raw == null || raw == "<unknown ssid>") return ""
    return raw.removeSurrounding("\"")
}
