package com.cputoasters.moviebiker

import com.cputoasters.moviebiker.model.DimmingCalculator
import com.cputoasters.moviebiker.model.PulseZoneConfig
import com.cputoasters.moviebiker.model.PulseZoneStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class DimmingCalculatorTest {

    private val config = PulseZoneConfig(lowerBpm = 120, upperBpm = 155, fadeRangeBpm = 10)

    @Test
    fun insideRange_returnsNormalBrightness() {
        listOf(120, 138, 155).forEach { bpm ->
            val state = DimmingCalculator.calculate(bpm, config)
            assertEquals("Expected IN_RANGE for $bpm", PulseZoneStatus.IN_RANGE, state.status)
            assertEquals("Expected 0f darkness for $bpm", 0f, state.darkness, 0.0001f)
            assertEquals("Expected 0 delta for $bpm", 0, state.deltaBpm)
        }
    }

    @Test
    fun belowRange_scalesLinearlyToFullDarkAtTenBpm() {
        val oneBelow = DimmingCalculator.calculate(119, config)
        assertEquals(PulseZoneStatus.BELOW_RANGE, oneBelow.status)
        assertEquals(0.1f, oneBelow.darkness, 0.0001f)
        assertEquals(-1, oneBelow.deltaBpm)

        val fiveBelow = DimmingCalculator.calculate(115, config)
        assertEquals(PulseZoneStatus.BELOW_RANGE, fiveBelow.status)
        assertEquals(0.5f, fiveBelow.darkness, 0.0001f)
        assertEquals(-5, fiveBelow.deltaBpm)

        val tenBelow = DimmingCalculator.calculate(110, config)
        assertEquals(PulseZoneStatus.BELOW_RANGE, tenBelow.status)
        assertEquals(1.0f, tenBelow.darkness, 0.0001f)
        assertEquals(-10, tenBelow.deltaBpm)

        val twentyFiveBelow = DimmingCalculator.calculate(95, config)
        assertEquals(PulseZoneStatus.BELOW_RANGE, twentyFiveBelow.status)
        assertEquals(1.0f, twentyFiveBelow.darkness, 0.0001f)
        assertEquals(-25, twentyFiveBelow.deltaBpm)
    }

    @Test
    fun aboveRange_scalesLinearlyToFullDarkAtTenBpm() {
        val oneAbove = DimmingCalculator.calculate(156, config)
        assertEquals(PulseZoneStatus.ABOVE_RANGE, oneAbove.status)
        assertEquals(0.1f, oneAbove.darkness, 0.0001f)
        assertEquals(1, oneAbove.deltaBpm)

        val fiveAbove = DimmingCalculator.calculate(160, config)
        assertEquals(PulseZoneStatus.ABOVE_RANGE, fiveAbove.status)
        assertEquals(0.5f, fiveAbove.darkness, 0.0001f)
        assertEquals(5, fiveAbove.deltaBpm)

        val tenAbove = DimmingCalculator.calculate(165, config)
        assertEquals(PulseZoneStatus.ABOVE_RANGE, tenAbove.status)
        assertEquals(1.0f, tenAbove.darkness, 0.0001f)
        assertEquals(10, tenAbove.deltaBpm)

        val twentyFiveAbove = DimmingCalculator.calculate(180, config)
        assertEquals(PulseZoneStatus.ABOVE_RANGE, twentyFiveAbove.status)
        assertEquals(1.0f, twentyFiveAbove.darkness, 0.0001f)
        assertEquals(25, twentyFiveAbove.deltaBpm)
    }

    @Test
    fun nullOrZeroBpm_returnsNoSignalAndNoDimming() {
        listOf(null, 0, -5).forEach { bpm ->
            val state = DimmingCalculator.calculate(bpm, config)
            assertEquals(PulseZoneStatus.NO_SIGNAL, state.status)
            assertEquals(0f, state.darkness, 0.0001f)
            assertEquals(0, state.deltaBpm)
        }
    }

    @Test
    fun customFadeRange_scalesLinearly() {
        val customConfig = PulseZoneConfig(lowerBpm = 120, upperBpm = 155, fadeRangeBpm = 20)

        val tenBelow = DimmingCalculator.calculate(110, customConfig)
        assertEquals(PulseZoneStatus.BELOW_RANGE, tenBelow.status)
        assertEquals(0.5f, tenBelow.darkness, 0.0001f)

        val twentyBelow = DimmingCalculator.calculate(100, customConfig)
        assertEquals(PulseZoneStatus.BELOW_RANGE, twentyBelow.status)
        assertEquals(1.0f, twentyBelow.darkness, 0.0001f)

        val tenAbove = DimmingCalculator.calculate(165, customConfig)
        assertEquals(PulseZoneStatus.ABOVE_RANGE, tenAbove.status)
        assertEquals(0.5f, tenAbove.darkness, 0.0001f)

        val twentyAbove = DimmingCalculator.calculate(175, customConfig)
        assertEquals(PulseZoneStatus.ABOVE_RANGE, twentyAbove.status)
        assertEquals(1.0f, twentyAbove.darkness, 0.0001f)
    }
}
