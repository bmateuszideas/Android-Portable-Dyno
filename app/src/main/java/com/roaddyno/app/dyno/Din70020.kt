package com.roaddyno.app.dyno

import kotlin.math.pow

/**
 * DIN 70020 — correction of measured net engine power to the standard reference
 * atmosphere of the norm:
 *   - reference pressure p0 = 1013 mbar (1013.25 mbar = 750 mmHg)
 *   - reference temperature T0 = 293 K (20 °C)
 *   - dry air (0 % relative humidity) — DIN 70020 does NOT include a humidity term
 *
 * Correction factor:
 *   k = (p0 / p) * (T / T0)^0.5
 *   P_norm = k * P_measured   (same factor for torque)
 *
 * where p [mbar] and T [K] are the ambient conditions during the measurement.
 */
object Din70020 {

    const val REFERENCE_PRESSURE_MBAR = 1013.0
    const val REFERENCE_TEMPERATURE_K = 293.0 // 20 °C
    private const val TEMPERATURE_EXPONENT = 0.5

    /**
     * DIN 70020 correction factor k for the given ambient conditions.
     * k = 1.0 exactly at the reference atmosphere (1013 mbar, 20 °C).
     */
    fun correctionFactor(pressureMbar: Double, temperatureCelsius: Double): Double {
        require(pressureMbar.isFinite() && pressureMbar > 0) { "Ciśnienie musi być dodatnie [mbar]." }
        require(temperatureCelsius.isFinite() && temperatureCelsius > -273.0) { "Nieprawidłowa temperatura." }
        // Per the norm formula: T [K] = 273 + t [°C], reference T0 = 293 K (20 °C).
        val tK = temperatureCelsius + 273.0
        return (REFERENCE_PRESSURE_MBAR / pressureMbar) * (tK / REFERENCE_TEMPERATURE_K).pow(TEMPERATURE_EXPONENT)
    }

    /** Corrected (norm) value: measured * k. */
    fun correct(measured: Double, factor: Double): Double = measured * factor
}
