package io.github.eggplants.findap

import io.github.eggplants.findap.motion.StepDetector
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StepDetectorTest {
    /** Counts the steps in [seconds] of readings at 50 Hz, gravity on z plus [extra]. */
    private fun count(seconds: Int, extra: (Double) -> Double): Int {
        val detector = StepDetector()
        var steps = 0
        for (i in 0 until seconds * 50) {
            val t = i / 50.0
            val z = (9.81 + extra(t)).toFloat()
            if (detector.onSample((t * 1e9).toLong(), 0f, 0f, z)) steps++
        }
        return steps
    }

    @Test
    fun countsTwoStepsASecond() {
        val steps = count(10) { t -> 3 * sin(2 * PI * 2 * t) }
        assertTrue("$steps steps", steps in 19..20)
    }

    @Test
    fun ignoresAHandShaking() {
        val random = Random(2)
        assertEquals(0, count(10) { random.nextDouble(-0.3, 0.3) })
    }

    @Test
    fun doesNotCountFasterThanAPersonWalks() {
        // 6 Hz shaking, hard: at most one step every 280 ms.
        val steps = count(10) { t -> 4 * sin(2 * PI * 6 * t) }
        assertTrue("$steps steps", steps <= 36)
    }
}
