package com.roaddyno.app.dyno

import org.junit.Assert.assertEquals
import org.junit.Test

class RpmCalibrationTest {

    @Test
    fun averageRatioFromThreePoints() {
        val calibration = RpmCalibration(
            listOf(
                RpmCalibrationPoint(1000.0, 30.0),
                RpmCalibrationPoint(2000.0, 60.0),
                RpmCalibrationPoint(3000.0, 90.0),
            )
        )
        assertEquals(1000.0 / 30.0, calibration.rpmPerKmh, 1e-9)
        assertEquals(0.0, calibration.maxDeviationPercent, 1e-9)
    }

    @Test
    fun rpmAtUsesAverageRatio() {
        val calibration = RpmCalibration(
            listOf(
                RpmCalibrationPoint(1000.0, 30.0),
                RpmCalibrationPoint(2000.0, 61.0),
                RpmCalibrationPoint(3000.0, 90.0),
            )
        )
        val k = calibration.rpmPerKmh
        val expected = (1000.0 / 30.0 + 2000.0 / 61.0 + 3000.0 / 90.0) / 3.0
        assertEquals(expected, k, 1e-9)
        assertEquals(k * 72.0, calibration.rpmAt(72.0), 1e-9)
    }

    @Test
    fun deviationReflectsNoisyPoints() {
        val calibration = RpmCalibration(
            listOf(
                RpmCalibrationPoint(1000.0, 30.0),
                RpmCalibrationPoint(2000.0, 70.0),
                RpmCalibrationPoint(3000.0, 90.0),
            )
        )
        org.junit.Assert.assertTrue(calibration.maxDeviationPercent > 5.0)
    }

    @Test
    fun requiresAtLeastTwoDistinctPoints() {
        try {
            RpmCalibration(listOf(RpmCalibrationPoint(1000.0, 30.0)))
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
        try {
            RpmCalibration(
                listOf(
                    RpmCalibrationPoint(1000.0, 30.0),
                    RpmCalibrationPoint(1000.0, 31.0),
                )
            )
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }
}
