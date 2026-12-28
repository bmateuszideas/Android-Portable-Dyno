package com.roaddyno.app.measurement

import com.roaddyno.app.domain.model.SpeedSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SamplingStatisticsTest {

    private fun sampleAt(ns: Long, speed: Double = 10.0) = SpeedSample(timestampNs = ns, speedMps = speed)

    @Test
    fun steadyCadenceGivesExpectedRate() {
        val calc = SamplingStatisticsCalculator()
        var stats = SamplingStatistics()
        for (i in 0..20) {
            stats = calc.accept(sampleAt(i * 50_000_000L)) // 20 Hz
        }
        assertEquals(21, stats.sampleCount)
        assertEquals(20.0, stats.averageRateHz!!, 0.5)
        assertEquals(50.0, stats.medianDeltaMs!!, 1e-9)
        assertEquals(0, stats.gapCount)
    }

    @Test
    fun singleGapIsDetected() {
        val calc = SamplingStatisticsCalculator()
        var stats = SamplingStatistics()
        for (i in 0..10) stats = calc.accept(sampleAt(i * 50_000_000L))
        stats = calc.accept(sampleAt(10 * 50_000_000L + 200_000_000L)) // 200 ms gap = 4x median
        assertEquals(1, stats.gapCount)
    }

    @Test
    fun emptyCalculatorReturnsNulls() {
        val stats = SamplingStatisticsCalculator().snapshot()
        assertEquals(0, stats.sampleCount)
        assertNull(stats.currentRateHz)
        assertNull(stats.averageRateHz)
        assertNull(stats.medianDeltaMs)
    }

    @Test
    fun nonIncreasingTimestampsAreIgnoredForRate() {
        val calc = SamplingStatisticsCalculator()
        calc.accept(sampleAt(1_000_000_000L))
        val stats = calc.accept(sampleAt(500_000_000L)) // out of order
        assertEquals(2, stats.sampleCount)
        assertNull(stats.averageRateHz)
    }
}
