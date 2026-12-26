package io.github.eggplants.findap.motion

import io.github.eggplants.findap.locate.Point
import kotlin.math.cos
import kotlin.math.sin

/** A place the walk reached, and when (elapsedRealtimeNanos). */
data class TimedPoint(val timeNanos: Long, val point: Point)

/** The walk by dead reckoning: every step moves the user its length the way they face. */
class Track(startNanos: Long) {
    private val points = mutableListOf(TimedPoint(startNanos, Point.ORIGIN))

    val path: List<TimedPoint>
        get() = points.toList()

    val current: Point
        get() = points.last().point

    val steps: Int
        get() = points.size - 1

    /** One step of [length] metres at [heading] (radians clockwise from the walk's y axis). */
    fun step(timeNanos: Long, heading: Double, length: Double) {
        points +=
            TimedPoint(timeNanos, current + Point(length * sin(heading), length * cos(heading)))
    }

    /**
     * Where the user was at [timeNanos]: the place of the last step before it, since a scan's
     * timestamp says when the access point was heard, which may be well before the results came.
     */
    fun positionAt(timeNanos: Long): Point {
        val i = points.binarySearchBy(timeNanos) { it.timeNanos }
        val index = if (i >= 0) i else (-i - 2).coerceAtLeast(0)
        return points[index].point
    }
}
