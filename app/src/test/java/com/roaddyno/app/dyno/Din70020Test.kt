package com.roaddyno.app.dyno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Din70020Test {

    @Test
    fun referenceAtmosphereGivesFactorOne() {
        // DIN 70020 reference: 1013 mbar, 20 °C, dry air
        assertEquals(1.0, Din70020.correctionFactor(1013.0, 20.0), 1e-12)
        assertEquals(1.0, Din70020.correctionFactor(1013.25, 20.0), 2.5e-4)
    }

    @Test
    fun lowerPressureIncreasesFactor() {
        // Lower ambient pressure -> engine makes less power -> norm value is higher (k > 1)
        val k = Din70020.correctionFactor(900.0, 20.0)
        assertEquals(1013.0 / 900.0, k, 1e-9)
    }

    @Test
    fun colderAirDecreasesFactor() {
        // Colder, denser air -> measured power already higher -> k < 1; exponent 0.5 per DIN 70020
        val k = Din70020.correctionFactor(1013.0, 5.0)
        val expected = kotlin.math.sqrt(278.15 / 293.0) // (T/T0)^0.5 per DIN 70020
        assertEquals(expected, k, 1e-9)
        org.junit.Assert.assertTrue(k < 1.0)
    }

    @Test
    fun hotDayIncreasesFactor() {
        val k = Din70020.correctionFactor(1013.0, 35.0)
        org.junit.Assert.assertTrue(k > 1.0)
        assertEquals((308.15 / 293.0).let { kotlin.math.sqrt(it) }, k, 1e-9)
    }

    @Test
    fun correctMultipliesByFactor() {
        assertEquals(150.0, Din70020.correct(100.0, 1.5), 1e-9)
    }

    @Test
    fun rejectsInvalidAmbientValues() {
        try {
            Din70020.correctionFactor(0.0, 20.0)
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
        try {
            Din70020.correctionFactor(1013.0, -300.0)
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }
}
