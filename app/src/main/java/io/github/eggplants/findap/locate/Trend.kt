package io.github.eggplants.findap.locate

enum class Trend {
    WARMER,
    COLDER,
    STEADY,
}

/**
 * Whether the signal grew stronger: the mean of the last [window] readings against the mean of the
 * [window] before them, with [thresholdDb] of slack for RSSI's wandering. Null until there are two
 * windows of readings.
 */
fun trendOf(rssis: List<Int>, window: Int = 3, thresholdDb: Double = 3.0): Trend? {
    if (rssis.size < 2 * window) return null
    val recent = rssis.takeLast(window).average()
    val before = rssis.dropLast(window).takeLast(window).average()
    return when {
        recent - before >= thresholdDb -> Trend.WARMER
        before - recent >= thresholdDb -> Trend.COLDER
        else -> Trend.STEADY
    }
}
