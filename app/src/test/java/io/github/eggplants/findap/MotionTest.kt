package io.github.eggplants.findap

import io.github.eggplants.findap.locate.Point
import io.github.eggplants.findap.motion.Track
import io.github.eggplants.findap.motion.headingOf
import io.github.eggplants.findap.motion.normalizeAngle
import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotionTest {
    @Test
    fun headingOfAFlatPhoneIsWhereItsTopPoints() {
        val identity = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        assertEquals(0.0, headingOf(identity)!!, 1e-9)
    }

    @Test
    fun headingOfAnUprightPhoneIsWhereItsBackPoints() {
        // Top up, screen facing west: the back points east. Columns are the device's x, y, z.
        val facingEast = floatArrayOf(0f, 0f, -1f, -1f, 0f, 0f, 0f, 1f, 0f)
        assertEquals(PI / 2, headingOf(facingEast)!!, 1e-9)
    }

    @Test
    fun headingIsUnknownWhenTopAndBackCancel() {
        // Tipped 45 degrees forward past upright, top pointing down to the north and the back
        // down to the south: their ways along the ground cancel.
        val h = 0.70710677f
        val tipped = floatArrayOf(1f, 0f, 0f, 0f, h, h, 0f, -h, h)
        assertNull(headingOf(tipped))
    }

    @Test
    fun normalizesAngles() {
        assertEquals(-PI / 2, normalizeAngle(3 * PI / 2), 1e-9)
        assertEquals(PI, normalizeAngle(-PI), 1e-9)
        assertEquals(0.1, normalizeAngle(0.1 + 4 * PI), 1e-9)
    }

    @Test
    fun tracksStepsAndFindsWhereTheUserWas() {
        val track = Track(1_000)
        track.step(2_000, 0.0, 1.0)
        track.step(3_000, PI / 2, 1.0)
        assertEquals(2, track.steps)
        assertEquals(1.0, track.current.x, 1e-9)
        assertEquals(1.0, track.current.y, 1e-9)
        assertEquals(Point.ORIGIN, track.positionAt(500))
        assertEquals(Point.ORIGIN, track.positionAt(1_999))
        assertEquals(1.0, track.positionAt(2_000).y, 1e-9)
        assertEquals(0.0, track.positionAt(2_500).x, 1e-9)
        assertEquals(1.0, track.positionAt(9_000).x, 1e-9)
    }
}
