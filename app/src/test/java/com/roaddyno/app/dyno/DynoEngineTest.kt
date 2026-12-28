package com.roaddyno.app.dyno

import com.roaddyno.app.domain.model.SpeedSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DynoEngineTest {

    private val tyre = TyreGeometry.parse("225/45 R17") // radius = 0.31715 m
    private val mass = 1500.0
    private val calibration = RpmCalibration(
        listOf(
            RpmCalibrationPoint(1000.0, 30.0),
            RpmCalibrationPoint(2000.0, 60.0),
            RpmCalibrationPoint(3000.0, 90.0),
        )
    )

    /** Synthetic run at 20 Hz: pull 5 -> 25 m/s at a = +2 m/s^2, then coast at a = -1 m/s^2. */
    private fun syntheticRun(): List<SpeedSample> {
        val dt = 0.05
        val samples = mutableListOf<SpeedSample>()
        var t = 0.0
        while (t <= 15.5 + 1e-9) {
            val v = if (t <= 10.0) 5.0 + 2.0 * t else 25.0 - 1.0 * (t - 10.0)
            samples += SpeedSample(timestampNs = (t * 1e9).toLong(), speedMps = v)
            t += dt
        }
        return samples
    }

    private fun config() = RunConfiguration(
        vehicleName = "Test",
        massKg = mass,
        gear = 3,
        tyreSize = "225/45 R17",
        calibration = calibration,
    )

    @Test
    fun wheelTorqueEqualsMassTimesAccelerationTimesRadius() {
        val result = DynoEngine().analyze(syntheticRun(), config())
        val expectedTorque = mass * 2.0 * tyre.radiusM // 951.45 Nm
        assertEquals(expectedTorque, result.peakWheelTorqueNm, expectedTorque * 0.05)
    }

    @Test
    fun powerIsDerivedFromTorqueAndAngularVelocity() {
        val result = DynoEngine().analyze(syntheticRun(), config())
        for (point in result.points) {
            val expectedPowerW = point.wheelTorqueNm * (point.speedKmh / 3.6) / tyre.radiusM
            assertEquals(expectedPowerW / 1000.0, point.wheelPowerKw, expectedPowerW / 1000.0 * 1e-6 + 1e-9)
        }
    }

    @Test
    fun coastDownAddsLossTorqueAtMatchingSpeeds() {
        val result = DynoEngine().analyze(syntheticRun(), config())
        // At 20 m/s (72 km/h) the coast loss torque is m * 1.0 * r = 475.7 Nm.
        val point = result.points.minBy { kotlin.math.abs(it.speedKmh - 72.0) }
        assertTrue(kotlin.math.abs(point.speedKmh - 72.0) < 2.0)
        assertNotNull(point.lossTorqueNm)
        val expectedLoss = mass * 1.0 * tyre.radiusM
        assertEquals(expectedLoss, point.lossTorqueNm!!, expectedLoss * 0.05)
        assertEquals(point.wheelTorqueNm + point.lossTorqueNm!!, point.correctedTorqueNm!!, 1e-6)
    }

    @Test
    fun lossIsNullOutsideCoastSpeedRange() {
        val result = DynoEngine().analyze(syntheticRun(), config())
        val lowSpeedPoint = result.points.minBy { it.speedKmh }
        assertNull(lowSpeedPoint.lossTorqueNm)
        assertNull(lowSpeedPoint.correctedTorqueNm)
        assertNull(lowSpeedPoint.correctedPowerKw)
    }

    @Test
    fun rpmComesFromGearCalibration() {
        val result = DynoEngine().analyze(syntheticRun(), config())
        val point = result.points.minBy { kotlin.math.abs(it.speedKmh - 72.0) }
        assertNotNull(point.rpm)
        assertEquals(calibration.rpmPerKmh * 72.0, point.rpm!!, calibration.rpmPerKmh * 2.0)
    }

    @Test
    fun rejectsTooFewSamples() {
        try {
            DynoEngine().analyze(syntheticRun().take(5), config())
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }

    @Test
    fun rejectsRecordingWithTwoPulls() {
        val oneRun = syntheticRun()
        val twoRuns = oneRun + oneRun.map { it.copy(timestampNs = it.timestampNs + 60_000_000_000L) }
        try {
            DynoEngine().analyze(twoRuns, config())
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }

    @Test
    fun din70020CorrectionAppliedToCorrectedValues() {
        val cfg = config().copy(ambientTemperatureC = 5.0, ambientPressureMbar = 1013.0)
        val result = DynoEngine().analyze(syntheticRun(), cfg)
        val k = Din70020.correctionFactor(1013.0, 5.0)
        assertNotNull(result.din70020Factor)
        assertEquals(k, result.din70020Factor!!, 1e-12)
        assertTrue(k < 1.0) // cold air: measured power is already high, norm factor < 1
        val point = result.points.first { it.correctedTorqueNm != null }
        assertEquals(point.correctedTorqueNm!! * k, point.dinCorrectedTorqueNm!!, 1e-6)
        assertEquals(result.peakCorrectedTorqueNm!! * k, result.peakCorrectedTorqueNmDin!!, 1e-6)
        assertEquals(result.peakCorrectedPowerKw!! * k, result.peakCorrectedPowerKwDin!!, 1e-6)
    }

    @Test
    fun noAmbientDataMeansNoDinCorrection() {
        val result = DynoEngine().analyze(syntheticRun(), config())
        assertNull(result.din70020Factor)
        assertNull(result.peakCorrectedTorqueNmDin)
        assertNull(result.peakCorrectedPowerKwDin)
    }

    @Test
    fun rejectsInvalidMass() {
        try {
            DynoEngine().analyze(syntheticRun(), config().copy(massKg = -1.0))
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }
}
