package io.github.eggplants.findap.locate

import io.github.eggplants.findap.motion.Track
import io.github.eggplants.findap.motion.normalizeAngle
import io.github.eggplants.findap.wifi.AccessPoint
import kotlin.math.abs

/** A reading of the target's signal, where and when it was taken. */
data class Measurement(val timeNanos: Long, val position: Point, val rssi: Int)

/**
 * One search for the access point [bssid]: the walk and the readings along it. Times are
 * elapsedRealtimeNanos, the clock scan results and sensor events share. [latest] may carry over
 * what an earlier session last heard, to show until a scan hears it again.
 */
class HuntSession(
    val bssid: String,
    private val startNanos: Long,
    latest: AccessPoint? = null,
) {
    val track = Track(startNanos)

    private val readings = mutableListOf<Measurement>()
    val measurements: List<Measurement>
        get() = readings.toList()

    /** The latest the target was heard, counted or not, for the signal display. */
    var latest: AccessPoint? = latest
        private set

    /** Which way the user faces, relative to the way they faced at the start. */
    var heading = 0.0
        private set

    private var headingOrigin: Double? = null
    private var lastScanMicros = Long.MIN_VALUE
    private var lastConnectedNanos: Long? = null

    /** Takes a heading from the sensors; true when it moved enough to redraw. */
    fun onHeading(absolute: Double): Boolean {
        val origin = headingOrigin ?: absolute.also { headingOrigin = it }
        val relative = normalizeAngle(absolute - origin)
        if (abs(normalizeAngle(relative - heading)) < HEADING_REDRAW) return false
        heading = relative
        return true
    }

    fun onStep(timeNanos: Long, length: Double) = track.step(timeNanos, heading, length)

    /**
     * Takes a scan's results; true when they hold a new reading of the target. getScanResults()
     * answers with its cache, so a result counts only when it was heard after the last one, and
     * only from the start of the search on, since where the user was before is unknown.
     */
    fun onScan(results: List<AccessPoint>): Boolean {
        val ap = results.firstOrNull { it.bssid.equals(bssid, ignoreCase = true) } ?: return false
        if (latest == null || ap.timestampMicros >= latest!!.timestampMicros) latest = ap
        if (ap.timestampMicros <= lastScanMicros) return false
        val timeNanos = ap.timestampMicros * 1000
        if (timeNanos < startNanos) return false
        lastScanMicros = ap.timestampMicros
        readings += Measurement(timeNanos, track.positionAt(timeNanos), ap.rssi)
        return true
    }

    /** Takes the RSSI of the connection, when the target is the access point connected to. */
    fun onConnectedRssi(rssi: Int, timeNanos: Long): Boolean {
        val last = lastConnectedNanos
        if (last != null && timeNanos - last < CONNECTED_INTERVAL_NANOS) return false
        lastConnectedNanos = timeNanos
        latest = latest?.copy(rssi = rssi, timestampMicros = timeNanos / 1000)
        readings += Measurement(timeNanos, track.current, rssi)
        return true
    }

    fun samples(): List<Sample> =
        readings.takeLast(MAX_SAMPLES).map { Sample(it.position, it.rssi.toDouble()) }

    companion object {
        /** About 2 degrees. */
        private const val HEADING_REDRAW = 0.035
        const val CONNECTED_INTERVAL_NANOS = 2_000_000_000L

        /** The fit's cost grows with the readings; the oldest ones go first. */
        const val MAX_SAMPLES = 300
    }
}
