package com.cputoasters.moviebiker.data

import android.content.Context
import androidx.core.content.edit
import com.cputoasters.moviebiker.model.PulseZoneConfig

class PulsePreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun loadZoneConfig(): PulseZoneConfig {
        val lower = prefs.getInt(KEY_LOWER_BPM, PulseZoneConfig.DEFAULT_LOWER_BPM)
            .coerceIn(PulseZoneConfig.MIN_LOWER_BPM, PulseZoneConfig.MAX_LOWER_BPM)
        val upper = prefs.getInt(KEY_UPPER_BPM, PulseZoneConfig.DEFAULT_UPPER_BPM)
            .coerceIn(
                (lower + PulseZoneConfig.MIN_RANGE_GAP).coerceAtMost(PulseZoneConfig.MAX_UPPER_BPM),
                PulseZoneConfig.MAX_UPPER_BPM,
            )
        val fadeRange = prefs.getInt(KEY_FADE_RANGE_BPM, PulseZoneConfig.DEFAULT_FADE_RANGE_BPM)
            .coerceIn(PulseZoneConfig.MIN_FADE_RANGE_BPM, PulseZoneConfig.MAX_FADE_RANGE_BPM)
        val showCue = prefs.getBoolean(KEY_SHOW_OVERLAY_CUE, true)
        return PulseZoneConfig(
            lowerBpm = lower,
            upperBpm = upper,
            fadeRangeBpm = fadeRange,
            showOverlayCue = showCue,
        )
    }

    fun saveZoneConfig(config: PulseZoneConfig) {
        prefs.edit {
            putInt(KEY_LOWER_BPM, config.lowerBpm)
            putInt(KEY_UPPER_BPM, config.upperBpm)
            putInt(KEY_FADE_RANGE_BPM, config.fadeRangeBpm)
            putBoolean(KEY_SHOW_OVERLAY_CUE, config.showOverlayCue)
        }
    }

    fun loadSavedSensorAddress(): String? = prefs.getString(KEY_SAVED_SENSOR_ADDRESS, null)

    fun loadSavedSensorName(): String? = prefs.getString(KEY_SAVED_SENSOR_NAME, null)

    fun saveSensor(name: String, address: String) {
        prefs.edit {
            putString(KEY_SAVED_SENSOR_NAME, name)
            putString(KEY_SAVED_SENSOR_ADDRESS, address)
        }
    }

    companion object {
        private const val PREFS_NAME = "moviebiker_prefs"
        private const val KEY_LOWER_BPM = "lower_bpm"
        private const val KEY_UPPER_BPM = "upper_bpm"
        private const val KEY_FADE_RANGE_BPM = "fade_range_bpm"
        private const val KEY_SHOW_OVERLAY_CUE = "show_overlay_cue"
        private const val KEY_SAVED_SENSOR_ADDRESS = "saved_sensor_address"
        private const val KEY_SAVED_SENSOR_NAME = "saved_sensor_name"
    }
}
