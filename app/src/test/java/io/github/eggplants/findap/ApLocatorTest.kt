package io.github.eggplants.findap

import io.github.eggplants.findap.locate.ApLocator
import io.github.eggplants.findap.locate.LocateResult
import io.github.eggplants.findap.locate.Point
import io.github.eggplants.findap.locate.Sample
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApLocatorTest {
    private fun rssiAt(ap: Point, p: Point, txPower: Double, exponent: Double): Double {
        val d = sqrt(p.distanceTo(ap).let { it * it } + 1.0)
        return txPower - 10 * exponent * log10(d)
    }

    /** An L: 8 m ahead, then 6 m to the right, a reading every half metre. */
    private val walk: List<Point> =
        (0..16).map { Point(0.0, it * 0.5) } + (1..12).map { Point(it * 0.5, 8.0) }

    @Test
    fun findsTheAccessPointWithoutNoise() {
        for (ap in listOf(Point(4.0, 3.0), Point(-3.0, 12.0))) {
            val samples = walk.map { Sample(it, rssiAt(ap, it, -40.0, 3.0)) }
            val e = (ApLocator.locate(samples) as LocateResult.Found).estimate
            assertTrue("${e.position}", e.position.distanceTo(ap) < 0.3)
            assertEquals(3.0, e.exponent, 0.1)
            assertEquals(-40.0, e.txPower, 0.5)
        }
    }

    @Test
    fun findsTheAccessPointWithNoise() {
        // Near the walk: beyond its ends, ±3 dB of noise moves the estimate by metres.
        val ap = Point(4.0, 10.0)
        val random = Random(1)
        val samples = walk.map {
            Sample(it, rssiAt(ap, it, -35.0, 2.5) + random.nextDouble(-3.0, 3.0))
        }
        val e = (ApLocator.locate(samples) as LocateResult.Found).estimate
        assertTrue("${e.position}", e.position.distanceTo(ap) < 2.5)
        assertTrue("spread ${e.spread}", e.spread > 0)
    }

    @Test
    fun theLikeliestCellIsNearTheEstimate() {
        val ap = Point(5.0, 5.0)
        val samples = walk.map { Sample(it, rssiAt(ap, it, -40.0, 3.0)) }
        val e = (ApLocator.locate(samples) as LocateResult.Found).estimate
        val g = e.grid
        var best = 0 to 0
        for (row in 0 until g.rows) {
            for (column in 0 until g.columns) {
                if (g[column, row] > g[best.first, best.second]) best = column to row
            }
        }
        assertEquals(1f, g[best.first, best.second], 1e-6f)
        assertTrue(g.center(best.first, best.second).distanceTo(e.position) <= g.step * 1.5)
    }

    @Test
    fun needsEnoughReadings() {
        val samples = walk.take(4).mapIndexed { i, p -> Sample(p, -50.0 - 3 * i) }
        val result = ApLocator.locate(samples) as LocateResult.NeedMore
        assertEquals(LocateResult.Reason.FEW_READINGS, result.reason)
        assertEquals(4, result.samples)
        assertEquals(1.5, result.extent, 1e-9)
    }

    @Test
    fun needsReadingsSpreadOut() {
        // Standing still: many readings, all in one place.
        val samples = List(20) { Sample(Point(0.2, 0.1), -50.0 - it) }
        val result = ApLocator.locate(samples) as LocateResult.NeedMore
        assertEquals(LocateResult.Reason.SMALL_AREA, result.reason)
    }

    @Test
    fun needsTheSignalToChange() {
        // A walk that never got nearer or farther: any place far enough fits.
        val samples = walk.mapIndexed { i, p -> Sample(p, -50.0 + (i % 3)) }
        val result = ApLocator.locate(samples) as LocateResult.NeedMore
        assertEquals(LocateResult.Reason.FLAT_SIGNAL, result.reason)
        assertEquals(2.0, result.rssiRange, 1e-9)
    }

    @Test
    fun needsMoreThanAStraightLine() {
        // 10 m straight on, the access point 4 m to the side: its mirror image fits as well.
        val ap = Point(4.0, 5.0)
        val line = (0..20).map { Point(0.0, it * 0.5) }
        val samples = line.map { Sample(it, rssiAt(ap, it, -40.0, 3.0)) }
        val result = ApLocator.locate(samples) as LocateResult.NeedMore
        assertEquals(LocateResult.Reason.STRAIGHT_LINE, result.reason)
        assertEquals(1.40, ApLocator.width(walk.map { Sample(it, 0.0) }), 0.01)
    }
}
