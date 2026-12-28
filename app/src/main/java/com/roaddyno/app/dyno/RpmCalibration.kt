package com.roaddyno.app.dyno

import kotlin.math.abs

/** One calibration point: the GPS speed observed while the engine holds [rpm]. */
data class RpmCalibrationPoint(val rpm: Double, val speedKmh: Double) {
    init {
        require(rpm.isFinite() && rpm > 0)
        require(speedKmh.isFinite() && speedKmh > 0)
    }
}

/**
 * Gear-ratio calibration on a fixed gear: the user holds 1000, 2000 and 3000 RPM
 * and confirms the GPS speed at each point. The measurement ratio is the average
 * of the per-point ratios RPM = k * speed.
 */
class RpmCalibration(val points: List<RpmCalibrationPoint>) {
    init {
        require(points.size >= 2) { "Kalibracja wymaga co najmniej dwóch punktów RPM." }
        require(points.map { it.rpm }.distinct().size == points.size) {
            "Punkty kalibracji muszą mieć różne obroty."
        }
    }

    /** Average gear ratio expressed as RPM per km/h. */
    val rpmPerKmh: Double
        get() = points.map { it.rpm / it.speedKmh }.average()

    /** Largest relative deviation of a single point from the average ratio, in percent. */
    val maxDeviationPercent: Double
        get() {
            val k = rpmPerKmh
            return points.maxOf { 100.0 * abs(it.rpm / it.speedKmh - k) / k }
        }

    fun rpmAt(speedKmh: Double): Double = rpmPerKmh * speedKmh

    companion object {
        val DEFAULT_RPM_POINTS = listOf(1000.0, 2000.0, 3000.0)
    }
}
