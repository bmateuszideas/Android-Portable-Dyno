package com.roaddyno.app.dyno

import com.roaddyno.app.domain.model.SpeedSample
import kotlin.math.max

data class DynoPoint(
    val elapsedSeconds: Double,
    val speedKmh: Double,
    val rpm: Double?,
    val wheelTorqueNm: Double,
    val lossTorqueNm: Double?,
    val correctedTorqueNm: Double?,
    val wheelPowerKw: Double,
    val correctedPowerKw: Double?,
    val dinCorrectedTorqueNm: Double? = null,
    val dinCorrectedPowerKw: Double? = null,
)

data class DynoResult(
    val points: List<DynoPoint>,
    val peakWheelTorqueNm: Double,
    val peakCorrectedTorqueNm: Double?,
    val peakWheelPowerKw: Double,
    val peakCorrectedPowerKw: Double?,
    val sampleRateHz: Double,
    val din70020Factor: Double? = null,
    val peakCorrectedTorqueNmDin: Double? = null,
    val peakCorrectedPowerKwDin: Double? = null,
)

/**
 * Inertial road dyno, torque-first.
 *
 * Torque is the primary physical quantity measured here; power is derived from it:
 *   wheel force   F = m * a            (a = dv/dt from a time-windowed least-squares slope of v(t))
 *   wheel torque  M = F * r              (r = wheel radius)
 *   power         P = M * omega = M * v / r
 * Coast-down (clutch pressed) gives the loss torque at each speed; it is interpolated
 * only at matching speeds and added to the wheel torque. Raw samples are never modified.
 */
class DynoEngine {
    companion object {
        const val VERSION = "torque-first-1"
    }

    fun analyze(raw: List<SpeedSample>, config: RunConfiguration): DynoResult {
        config.validate()
        val radius = config.tyre!!.radiusM
        val mass = config.massKg
        val dinFactor = config.din70020Factor
        val dinMultiplier = dinFactor ?: 1.0

        val samples = raw
            .filter { it.hasSpeed && it.timestampNs > 0 && it.speedMps.isFinite() && it.speedMps >= 0 }
            .fold(mutableListOf<SpeedSample>()) { acc, s ->
                if (acc.isEmpty() || s.timestampNs > acc.last().timestampNs) acc.add(s)
                acc
            }
        require(samples.size >= 9) {
            "Za mało próbek: zapisz rozpędzenie i wybieg, następnie naciśnij STOP."
        }

        val n = samples.size
        val t = DoubleArray(n) { (samples[it].timestampNs - samples[0].timestampNs) / 1e9 }
        val v = DoubleArray(n) { samples[it].speedMps }
        val sortedIntervals = (1 until n).map { t[it] - t[it - 1] }.sorted()
        val medianDt = sortedIntervals[sortedIntervals.size / 2]

        val segment = findSingleRun(t, v)
        require((segment.start + 1..segment.end).none { t[it] - t[it - 1] > max(3.0 * medianDt, 3.0) }) {
            "Przerwa w zapisie przecina przejazd."
        }

        // Time-based smoothing window: the same duration at 1 Hz and at 20 Hz.
        val windowRadiusSec = max(0.3, medianDt * 3.0)

        val coastStart = (segment.peak + 1..segment.end).firstOrNull { t[it] - t[segment.peak] >= 2.0 }
        val coastLoss = if (coastStart != null && segment.end - coastStart >= 2 &&
            t[segment.end] - t[coastStart] >= 3.0
        ) {
            (coastStart..segment.end).mapNotNull { i ->
                val a = slope(t, v, i, coastStart, segment.end, windowRadiusSec) ?: return@mapNotNull null
                if (a < 0) v[i] to (-mass * a * radius) else null
            }.sortedBy { it.first }.distinctBy { it.first }
        } else emptyList()

        val points = (segment.start..segment.peak).mapNotNull { i ->
            val a = slope(t, v, i, segment.start, segment.peak, windowRadiusSec) ?: return@mapNotNull null
            if (a <= 0) return@mapNotNull null
            val wheelTorque = mass * a * radius
            val wheelPowerKw = wheelTorque * v[i] / radius / 1000.0
            val loss = interpolate(coastLoss, v[i])
            val correctedTorque = loss?.let { wheelTorque + it }
            val correctedPowerKw = correctedTorque?.let { it * v[i] / radius / 1000.0 }
            val rpm = config.calibration?.rpmAt(v[i] * 3.6)
            val dinTorque = correctedTorque?.let { Din70020.correct(it, dinMultiplier) }
            val dinPower = correctedPowerKw?.let { Din70020.correct(it, dinMultiplier) }
            DynoPoint(
                t[i], v[i] * 3.6, rpm, wheelTorque, loss, correctedTorque, wheelPowerKw, correctedPowerKw,
                dinTorque, dinPower,
            )
        }
        require(points.size >= 3) { "Rozpędzanie jest zbyt krótkie do obliczenia krzywej momentu." }

        return DynoResult(
            points = points,
            peakWheelTorqueNm = points.maxOf { it.wheelTorqueNm },
            peakCorrectedTorqueNm = points.mapNotNull { it.correctedTorqueNm }.maxOrNull(),
            peakWheelPowerKw = points.maxOf { it.wheelPowerKw },
            peakCorrectedPowerKw = points.mapNotNull { it.correctedPowerKw }.maxOrNull(),
            sampleRateHz = (n - 1) / t.last(),
            din70020Factor = dinFactor,
            peakCorrectedTorqueNmDin = points.mapNotNull { it.dinCorrectedTorqueNm }.maxOrNull(),
            peakCorrectedPowerKwDin = points.mapNotNull { it.dinCorrectedPowerKw }.maxOrNull(),
        )
    }

    private data class Segment(val start: Int, val peak: Int, val end: Int)

    /** One recording must contain exactly one pull: accelerate, then coast after the clutch. */
    private fun findSingleRun(t: DoubleArray, v: DoubleArray): Segment {
        val runs = mutableListOf<Segment>()
        var start = 0
        var peak = 0
        var low = 0
        var accelerating = false
        var coasting = false
        for (i in 1..v.lastIndex) {
            if (!accelerating && !coasting) {
                if (v[i] <= v[start]) start = i
                if (v[i] - v[start] >= 10.0 / 3.6 && t[i] - t[start] >= 2.0) {
                    accelerating = true
                    peak = (start..i).maxBy { v[it] }
                }
            } else if (accelerating) {
                if (v[i] >= v[peak]) peak = i
                if (v[peak] - v[i] >= 1.5 / 3.6 && t[i] - t[peak] >= 2.0) {
                    accelerating = false
                    coasting = true
                    low = (peak..i).minBy { v[it] }
                }
            } else {
                if (v[i] <= v[low]) low = i
                if (v[i] - v[low] >= 1.5 / 3.6 && t[i] - t[low] >= 1.0) {
                    runs += Segment(start, peak, low)
                    start = low
                    coasting = false
                    if (v[i] - v[start] >= 10.0 / 3.6 && t[i] - t[start] >= 2.0) {
                        accelerating = true
                        peak = (start..i).maxBy { v[it] }
                    }
                }
            }
        }
        if (accelerating) runs += Segment(start, peak, peak)
        if (coasting) runs += Segment(start, peak, low)
        require(runs.isNotEmpty()) { "Nie znaleziono rozpędzenia o co najmniej 10 km/h." }
        require(runs.size == 1) {
            "Zapis zawiera kilka rozpędzeń. Wykonaj jeden przejazd: START → rozpędzenie → wybieg → STOP."
        }
        return runs.single()
    }

    /** Least-squares slope of v(t) around index [i], clipped to [start, end]. Null when the window has < 3 points. */
    private fun slope(t: DoubleArray, v: DoubleArray, i: Int, start: Int, end: Int, radiusSec: Double): Double? {
        var from = i
        var to = i
        while (from > start && t[i] - t[from - 1] <= radiusSec * 1.05) from--
        while (to < end && t[to + 1] - t[i] <= radiusSec * 1.05) to++
        if (to - from < 2) return null
        val center = (from..to).sumOf { t[it] } / (to - from + 1)
        val denominator = (from..to).sumOf { (t[it] - center) * (t[it] - center) }
        return if (denominator > 0) (from..to).sumOf { (t[it] - center) * v[it] } / denominator else null
    }

    /** Linear interpolation of (speed, lossTorque) pairs; null outside the covered speed range. */
    private fun interpolate(loss: List<Pair<Double, Double>>, speed: Double): Double? {
        if (loss.size < 2 || speed < loss.first().first || speed > loss.last().first) return null
        val index = loss.binarySearchBy(speed) { it.first }
        if (index >= 0) return loss[index].second
        val upper = -index - 1
        if (upper == 0 || upper >= loss.size) return null
        val a = loss[upper - 1]
        val b = loss[upper]
        return a.second + (b.second - a.second) * (speed - a.first) / (b.first - a.first)
    }
}
