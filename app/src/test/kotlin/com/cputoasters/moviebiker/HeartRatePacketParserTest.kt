package com.cputoasters.moviebiker

import com.cputoasters.moviebiker.ble.HeartRatePacketParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartRatePacketParserTest {

    @Test
    fun uint8HeartRate_parsesCorrectly() {
        val parsed = HeartRatePacketParser.parse(byteArrayOf(0x00, 132.toByte()))
        assertNotNull(parsed)
        assertEquals(132, parsed!!.bpm)
        assertFalse(parsed.sensorContactSupported)
        assertFalse(parsed.sensorContactDetected)
    }

    @Test
    fun uint8HeartRate_sensorContactDetected() {
        val parsed = HeartRatePacketParser.parse(byteArrayOf(0x06, 145.toByte()))
        assertNotNull(parsed)
        assertEquals(145, parsed!!.bpm)
        assertTrue(parsed.sensorContactSupported)
        assertTrue(parsed.sensorContactDetected)
    }

    @Test
    fun uint8HeartRate_sensorContactNotDetected() {
        val parsed = HeartRatePacketParser.parse(byteArrayOf(0x04, 145.toByte()))
        assertNotNull(parsed)
        assertEquals(145, parsed!!.bpm)
        assertTrue(parsed.sensorContactSupported)
        assertFalse(parsed.sensorContactDetected)
    }

    @Test
    fun uint16HeartRate_parsesLittleEndian() {
        val parsed = HeartRatePacketParser.parse(byteArrayOf(0x01, 0x04, 0x01))
        assertNotNull(parsed)
        assertEquals(260, parsed!!.bpm)
    }

    @Test
    fun uint8HeartRate_withTrailingRrIntervals() {
        // flags 0x16 = contact supported + detected (0x06) + RR-interval present (0x10)
        val parsed = HeartRatePacketParser.parse(
            byteArrayOf(0x16, 128.toByte(), 0xE8.toByte(), 0x01)
        )
        assertNotNull(parsed)
        assertEquals(128, parsed!!.bpm)
        assertTrue(parsed.sensorContactSupported)
        assertTrue(parsed.sensorContactDetected)
    }

    @Test
    fun emptyOrTruncatedPackets_returnNull() {
        assertNull(HeartRatePacketParser.parse(byteArrayOf()))
        assertNull(HeartRatePacketParser.parse(byteArrayOf(0x00)))
        assertNull(HeartRatePacketParser.parse(byteArrayOf(0x01, 0x04)))
    }
}
