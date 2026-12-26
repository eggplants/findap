package io.github.eggplants.findap

import io.github.eggplants.findap.wifi.Band
import io.github.eggplants.findap.wifi.channelOf
import io.github.eggplants.findap.wifi.cleanSsid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccessPointTest {
    @Test
    fun channels() {
        assertEquals(1, channelOf(2412))
        assertEquals(13, channelOf(2472))
        assertEquals(14, channelOf(2484))
        assertEquals(36, channelOf(5180))
        assertEquals(165, channelOf(5825))
        assertEquals(1, channelOf(5955))
        assertEquals(2, channelOf(5935))
        assertEquals(233, channelOf(7115))
        assertNull(channelOf(900))
    }

    @Test
    fun bands() {
        assertEquals(Band.GHZ_2_4, Band.of(2437))
        assertEquals(Band.GHZ_5, Band.of(5500))
        assertEquals(Band.GHZ_6, Band.of(6115))
        assertNull(Band.of(100))
    }

    @Test
    fun ssids() {
        assertEquals("home", cleanSsid("\"home\""))
        assertEquals("", cleanSsid("<unknown ssid>"))
        assertEquals("", cleanSsid(null))
        assertEquals("e3818f", cleanSsid("e3818f"))
    }
}
