package com.cputoasters.moviebiker.ble

data class ParsedHeartRate(
    val bpm: Int,
    val sensorContactSupported: Boolean,
    val sensorContactDetected: Boolean,
)

object HeartRatePacketParser {
    fun parse(bytes: ByteArray): ParsedHeartRate? {
        if (bytes.size < 2) return null

        val flags = bytes[0].toInt() and 0xFF
        val isUint16 = (flags and 0x01) != 0

        val bpm = if (isUint16) {
            if (bytes.size < 3) return null
            (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
        } else {
            bytes[1].toInt() and 0xFF
        }

        val contactBits = (flags shr 1) and 0x03
        val sensorContactSupported = contactBits == 2 || contactBits == 3
        val sensorContactDetected = contactBits == 3

        return ParsedHeartRate(
            bpm = bpm,
            sensorContactSupported = sensorContactSupported,
            sensorContactDetected = sensorContactDetected,
        )
    }
}
