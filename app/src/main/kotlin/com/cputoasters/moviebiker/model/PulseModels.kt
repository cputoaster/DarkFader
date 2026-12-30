package com.cputoasters.moviebiker.model

data class PulseZoneConfig(
    val lowerBpm: Int = DEFAULT_LOWER_BPM,
    val upperBpm: Int = DEFAULT_UPPER_BPM,
    val fadeRangeBpm: Int = DEFAULT_FADE_RANGE_BPM,
    val showOverlayCue: Boolean = true,
) {
    companion object {
        const val MIN_LOWER_BPM = 40
        const val MAX_LOWER_BPM = 215
        const val MIN_UPPER_BPM = 45
        const val MAX_UPPER_BPM = 220
        const val MIN_RANGE_GAP = 5
        const val MIN_FADE_RANGE_BPM = 1
        const val MAX_FADE_RANGE_BPM = 30
        const val DEFAULT_LOWER_BPM = 120
        const val DEFAULT_UPPER_BPM = 155
        const val DEFAULT_FADE_RANGE_BPM = 10
    }
}

enum class PulseZoneStatus {
    BELOW_RANGE,
    IN_RANGE,
    ABOVE_RANGE,
    NO_SIGNAL,
}

data class DimmingState(
    val darkness: Float,
    val status: PulseZoneStatus,
    val deltaBpm: Int,
)

object DimmingCalculator {
    fun calculate(bpm: Int?, config: PulseZoneConfig): DimmingState {
        if (bpm == null || bpm <= 0) {
            return DimmingState(
                darkness = 0f,
                status = PulseZoneStatus.NO_SIGNAL,
                deltaBpm = 0,
            )
        }
        val fadeRange = config.fadeRangeBpm.coerceAtLeast(1).toFloat()
        return when {
            bpm in config.lowerBpm..config.upperBpm -> DimmingState(
                darkness = 0f,
                status = PulseZoneStatus.IN_RANGE,
                deltaBpm = 0,
            )
            bpm < config.lowerBpm -> {
                val delta = config.lowerBpm - bpm
                DimmingState(
                    darkness = (delta / fadeRange).coerceIn(0f, 1f),
                    status = PulseZoneStatus.BELOW_RANGE,
                    deltaBpm = -delta,
                )
            }
            else -> {
                val delta = bpm - config.upperBpm
                DimmingState(
                    darkness = (delta / fadeRange).coerceIn(0f, 1f),
                    status = PulseZoneStatus.ABOVE_RANGE,
                    deltaBpm = delta,
                )
            }
        }
    }
}

data class ScannedSensor(
    val name: String,
    val address: String,
    val rssi: Int,
    val isKnownHrBrand: Boolean,
    val advertisesHeartRate: Boolean,
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Scanning : ConnectionState
    data class Connecting(val name: String, val address: String) : ConnectionState
    data class Connected(
        val name: String,
        val address: String,
        val batteryPercent: Int? = null,
    ) : ConnectionState
    data class Error(val message: String) : ConnectionState
}

data class AppUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val liveBpm: Int? = null,
    val effectiveBpm: Int? = null,
    val sensorContactDetected: Boolean? = null,
    val zoneConfig: PulseZoneConfig = PulseZoneConfig(),
    val dimmingState: DimmingState = DimmingCalculator.calculate(null, PulseZoneConfig()),
    val isDimmerRunning: Boolean = false,
    val isSimulationMode: Boolean = false,
    val simulatedBpm: Int = 135,
    val scannedSensors: List<ScannedSensor> = emptyList(),
    val showAllBleDevices: Boolean = false,
    val savedSensorName: String? = null,
    val savedSensorAddress: String? = null,
)
