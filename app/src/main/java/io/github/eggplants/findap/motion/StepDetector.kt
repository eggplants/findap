package io.github.eggplants.findap.motion

import kotlin.math.sqrt

/**
 * Counts steps from the accelerometer, without the step detector sensor and the
 * ACTIVITY_RECOGNITION permission it needs. A step is a peak of the acceleration's magnitude above
 * its slowly moving mean (gravity): it is counted when the smoothed magnitude rises [thresholdUp]
 * above the mean, and the next one only after it fell back below [thresholdDown] and
 * [minIntervalNanos] passed.
 */
class StepDetector(
    private val thresholdUp: Double = 1.2,
    private val thresholdDown: Double = 0.3,
    private val minIntervalNanos: Long = 280_000_000L,
) {
    private var mean = Double.NaN
    private var smooth = 0.0
    private var armed = true
    private var lastStep: Long? = null

    /** Feeds one reading in m/s²; true when it completes a step. */
    fun onSample(timeNanos: Long, x: Float, y: Float, z: Float): Boolean {
        val magnitude = sqrt((x * x + y * y + z * z).toDouble())
        if (mean.isNaN()) {
            mean = magnitude
            smooth = magnitude
            return false
        }
        // About a second to follow gravity and a few readings to smooth, at 50 Hz.
        mean += (magnitude - mean) * 0.02
        smooth += (magnitude - smooth) * 0.35
        val signal = smooth - mean
        if (!armed) {
            if (signal < thresholdDown) armed = true
            return false
        }
        val last = lastStep
        if (signal > thresholdUp && (last == null || timeNanos - last >= minIntervalNanos)) {
            armed = false
            lastStep = timeNanos
            return true
        }
        return false
    }
}
