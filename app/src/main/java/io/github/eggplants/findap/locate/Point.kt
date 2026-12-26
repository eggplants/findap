package io.github.eggplants.findap.locate

import kotlin.math.hypot

/**
 * A place on the walk's own plane, in metres from where it started: [y] is the way the user faced
 * then, [x] is to their right.
 */
data class Point(val x: Double, val y: Double) {
    operator fun plus(other: Point) = Point(x + other.x, y + other.y)

    operator fun minus(other: Point) = Point(x - other.x, y - other.y)

    fun distanceTo(other: Point): Double = hypot(x - other.x, y - other.y)

    companion object {
        val ORIGIN = Point(0.0, 0.0)
    }
}
