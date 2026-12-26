package io.github.eggplants.findap.motion

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Which way the user faces, in radians clockwise from the world's y axis, from a 3x3 rotation
 * matrix (row by row, device to world) as SensorManager.getRotationMatrixFromVector gives it.
 *
 * The phone may be held flat, with its top pointing ahead, or upright, with its back pointing
 * ahead, or anything between: both axes are projected onto the ground and added, so the one that
 * lies flatter counts more. Null when neither says anything (the phone held on its side).
 */
fun headingOf(r: FloatArray): Double? {
    // Column 1 is the device's y axis (its top) in the world, column 2 its z axis (out of the
    // screen); the back is -z.
    val east = (r[1] - r[2]).toDouble()
    val north = (r[4] - r[5]).toDouble()
    if (hypot(east, north) < 1e-3) return null
    return atan2(east, north)
}

/** [angle] in (-π, π]. */
fun normalizeAngle(angle: Double): Double {
    var a = angle % (2 * PI)
    if (a <= -PI) a += 2 * PI
    if (a > PI) a -= 2 * PI
    return a
}
