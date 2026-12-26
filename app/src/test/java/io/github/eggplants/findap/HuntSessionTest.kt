package io.github.eggplants.findap

import io.github.eggplants.findap.locate.HuntSession
import io.github.eggplants.findap.locate.Trend
import io.github.eggplants.findap.locate.trendOf
import io.github.eggplants.findap.wifi.AccessPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HuntSessionTest {
    private fun ap(rssi: Int, micros: Long, bssid: String = "aa:bb:cc:dd:ee:ff") =
        AccessPoint(bssid, "home", 2412, rssi, micros, secured = true)

    @Test
    fun countsAReadingOnceAndOnlyAfterTheStart() {
        val session = HuntSession("AA:BB:CC:DD:EE:FF", startNanos = 10_000_000)
        // Heard before the search started: shown, not counted.
        assertFalse(session.onScan(listOf(ap(-60, 5_000))))
        assertEquals(-60, session.latest?.rssi)
        assertTrue(session.onScan(listOf(ap(-55, 20_000))))
        // The cache again.
        assertFalse(session.onScan(listOf(ap(-55, 20_000))))
        assertFalse(session.onScan(listOf(ap(-40, 30_000, bssid = "11:22:33:44:55:66"))))
        assertEquals(1, session.measurements.size)
    }

    @Test
    fun placesAReadingWhereTheUserWasWhenItWasHeard() {
        val session = HuntSession("aa:bb:cc:dd:ee:ff", startNanos = 0)
        session.onStep(1_000_000_000, 1.0)
        session.onStep(3_000_000_000, 1.0)
        // Heard at 2 s, reported after the second step.
        session.onScan(listOf(ap(-50, 2_000_000)))
        assertEquals(1.0, session.measurements.single().position.y, 1e-9)
    }

    @Test
    fun headingIsRelativeToTheFirst() {
        val session = HuntSession("aa:bb:cc:dd:ee:ff", startNanos = 0)
        session.onHeading(1.0)
        assertEquals(0.0, session.heading, 1e-9)
        assertTrue(session.onHeading(1.5))
        assertEquals(0.5, session.heading, 1e-9)
        assertFalse(session.onHeading(1.51))
    }

    @Test
    fun connectedReadingsComeAtMostEveryTwoSeconds() {
        val session = HuntSession("aa:bb:cc:dd:ee:ff", startNanos = 0)
        assertTrue(session.onConnectedRssi(-50, 1_000_000_000))
        assertFalse(session.onConnectedRssi(-50, 2_000_000_000))
        assertTrue(session.onConnectedRssi(-48, 3_000_000_000))
    }

    @Test
    fun trends() {
        assertNull(trendOf(listOf(-60, -60, -60, -60, -60)))
        assertEquals(Trend.WARMER, trendOf(listOf(-70, -70, -70, -60, -62, -61)))
        assertEquals(Trend.COLDER, trendOf(listOf(-50, -50, -50, -60, -62, -61)))
        assertEquals(Trend.STEADY, trendOf(listOf(-50, -51, -50, -52, -50, -51)))
    }
}
