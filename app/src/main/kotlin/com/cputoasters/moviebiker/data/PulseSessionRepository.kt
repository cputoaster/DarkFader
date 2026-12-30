package com.cputoasters.moviebiker.data

import android.content.Context
import com.cputoasters.moviebiker.ble.BleHeartRateManager
import com.cputoasters.moviebiker.model.AppUiState
import com.cputoasters.moviebiker.model.ConnectionState
import com.cputoasters.moviebiker.model.DimmingCalculator
import com.cputoasters.moviebiker.model.PulseZoneConfig
import com.cputoasters.moviebiker.model.ScannedSensor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PulseSessionRepository(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val preferences = PulsePreferences(context)
    private val bleManager = BleHeartRateManager(context)

    private val zoneConfigFlow = MutableStateFlow(preferences.loadZoneConfig())
    private val isDimmerRunningFlow = MutableStateFlow(false)
    private val isSimulationModeFlow = MutableStateFlow(false)
    private val simulatedBpmFlow = MutableStateFlow(
        ((zoneConfigFlow.value.lowerBpm + zoneConfigFlow.value.upperBpm) / 2)
    )
    private val showAllBleDevicesFlow = MutableStateFlow(false)
    private val savedSensorFlow = MutableStateFlow(
        preferences.loadSavedSensorName() to preferences.loadSavedSensorAddress()
    )

    private data class ExtraUiState(
        val isDimmerRunning: Boolean,
        val isSimulationMode: Boolean,
        val simulatedBpm: Int,
        val showAllBleDevices: Boolean,
        val savedSensor: Pair<String?, String?>,
    )

    private val extraUiFlow = combine(
        isDimmerRunningFlow,
        isSimulationModeFlow,
        simulatedBpmFlow,
        showAllBleDevicesFlow,
        savedSensorFlow,
    ) { running, simMode, simBpm, showAll, savedSensor ->
        ExtraUiState(
            isDimmerRunning = running,
            isSimulationMode = simMode,
            simulatedBpm = simBpm,
            showAllBleDevices = showAll,
            savedSensor = savedSensor,
        )
    }

    val uiState: StateFlow<AppUiState> = combine(
        bleManager.connectionState,
        bleManager.liveBpm,
        bleManager.sensorContactDetected,
        bleManager.scannedSensors,
        combine(zoneConfigFlow, extraUiFlow) { zone, extra -> zone to extra },
    ) { connection, liveBpm, contact, sensors, (zone, extra) ->
        val effectiveBpm = if (extra.isSimulationMode) extra.simulatedBpm else liveBpm
        val dimmingState = DimmingCalculator.calculate(effectiveBpm, zone)
        AppUiState(
            connectionState = connection,
            liveBpm = liveBpm,
            effectiveBpm = effectiveBpm,
            sensorContactDetected = if (extra.isSimulationMode) null else contact,
            zoneConfig = zone,
            dimmingState = dimmingState,
            isDimmerRunning = extra.isDimmerRunning,
            isSimulationMode = extra.isSimulationMode,
            simulatedBpm = extra.simulatedBpm,
            scannedSensors = sensors,
            showAllBleDevices = extra.showAllBleDevices,
            savedSensorName = extra.savedSensor.first,
            savedSensorAddress = extra.savedSensor.second,
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = AppUiState(
            zoneConfig = zoneConfigFlow.value,
            simulatedBpm = simulatedBpmFlow.value,
            savedSensorName = savedSensorFlow.value.first,
            savedSensorAddress = savedSensorFlow.value.second,
        ),
    )

    init {
        scope.launch {
            bleManager.connectionState.collect { state ->
                if (state is ConnectionState.Connected) {
                    preferences.saveSensor(state.name, state.address)
                    savedSensorFlow.value = state.name to state.address
                }
            }
        }
    }

    fun startScan() = bleManager.startScan()

    fun stopScan() = bleManager.stopScan()

    fun connect(sensor: ScannedSensor) {
        bleManager.connect(sensor.address, sensor.name)
    }

    fun reconnectSavedSensor() {
        val (name, address) = savedSensorFlow.value
        if (!address.isNullOrBlank()) {
            bleManager.connect(address, name ?: "Heart Rate Sensor")
        }
    }

    fun disconnect() = bleManager.disconnect()

    fun setDimmerRunning(running: Boolean) {
        isDimmerRunningFlow.value = running
    }

    fun setShowAllBleDevices(showAll: Boolean) {
        showAllBleDevicesFlow.value = showAll
    }

    fun setSimulationMode(enabled: Boolean) {
        isSimulationModeFlow.value = enabled
        if (enabled) {
            val z = zoneConfigFlow.value
            val mid = (z.lowerBpm + z.upperBpm) / 2
            simulatedBpmFlow.value = simulatedBpmFlow.value.coerceIn(
                (z.lowerBpm - 20).coerceAtLeast(30),
                (z.upperBpm + 20).coerceAtMost(220),
            ).let { if (it <= 0) mid else it }
        }
    }

    fun setSimulatedBpm(bpm: Int) {
        simulatedBpmFlow.value = bpm.coerceIn(30, 220)
    }

    fun updateLowerBpm(newLower: Int) {
        val current = zoneConfigFlow.value
        val clampedLower = newLower.coerceIn(
            PulseZoneConfig.MIN_LOWER_BPM,
            PulseZoneConfig.MAX_LOWER_BPM,
        )
        val adjustedUpper = maxOf(
            current.upperBpm,
            (clampedLower + PulseZoneConfig.MIN_RANGE_GAP).coerceAtMost(PulseZoneConfig.MAX_UPPER_BPM),
        )
        updateZoneConfig(current.copy(lowerBpm = clampedLower, upperBpm = adjustedUpper))
    }

    fun updateUpperBpm(newUpper: Int) {
        val current = zoneConfigFlow.value
        val clampedUpper = newUpper.coerceIn(
            PulseZoneConfig.MIN_UPPER_BPM,
            PulseZoneConfig.MAX_UPPER_BPM,
        )
        val adjustedLower = minOf(
            current.lowerBpm,
            (clampedUpper - PulseZoneConfig.MIN_RANGE_GAP).coerceAtLeast(PulseZoneConfig.MIN_LOWER_BPM),
        )
        updateZoneConfig(current.copy(lowerBpm = adjustedLower, upperBpm = clampedUpper))
    }

    fun updateBounds(lowerBpm: Int, upperBpm: Int) {
        val current = zoneConfigFlow.value
        val clampedLower = lowerBpm.coerceIn(
            PulseZoneConfig.MIN_LOWER_BPM,
            PulseZoneConfig.MAX_LOWER_BPM,
        )
        val clampedUpper = upperBpm.coerceIn(
            (clampedLower + PulseZoneConfig.MIN_RANGE_GAP).coerceAtMost(PulseZoneConfig.MAX_UPPER_BPM),
            PulseZoneConfig.MAX_UPPER_BPM,
        )
        updateZoneConfig(current.copy(lowerBpm = clampedLower, upperBpm = clampedUpper))
    }

    fun updateFadeRangeBpm(newFadeRange: Int) {
        val clamped = newFadeRange.coerceIn(
            PulseZoneConfig.MIN_FADE_RANGE_BPM,
            PulseZoneConfig.MAX_FADE_RANGE_BPM,
        )
        updateZoneConfig(zoneConfigFlow.value.copy(fadeRangeBpm = clamped))
    }

    fun setShowOverlayCue(show: Boolean) {
        updateZoneConfig(zoneConfigFlow.value.copy(showOverlayCue = show))
    }

    private fun updateZoneConfig(updated: PulseZoneConfig) {
        zoneConfigFlow.value = updated
        preferences.saveZoneConfig(updated)
    }
}
