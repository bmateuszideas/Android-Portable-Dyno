package com.roaddyno.app.chart

/**
 * Pure chart math: axis ranges (nice rounded) and projection of data values to pixels.
 * No Android dependencies, so it is unit-testable on the JVM.
 */
object ChartGeometry {

    /** Rounds [value] up to a "nice" axis maximum: 1, 2, 2.5, 5 or 10 times a power of ten. */
    fun niceCeiling(value: Double): Double {
        require(value.isFinite() && value >= 0)
        if (value == 0.0) return 1.0
        val exponent = kotlin.math.floor(kotlin.math.log10(value)).toInt()
        var base = 1.0
        repeat(kotlin.math.abs(exponent)) { base *= 10.0 }
        if (exponent < 0) base = 1.0 / base
        val fraction = value / base
        val niceFraction = when {
            fraction <= 1.0 -> 1.0
            fraction <= 2.0 -> 2.0
            fraction <= 2.5 -> 2.5
            fraction <= 5.0 -> 5.0
            else -> 10.0
        }
        return niceFraction * base
    }

    data class Axis(val min: Double, val max: Double, val offsetPx: Float, val sizePx: Float) {
        fun project(value: Double): Float =
            (offsetPx + ((value - min) / (max - min)) * sizePx).toFloat()

        /** For Y axes: pixel 0 is at the top, so values grow downwards. */
        fun projectY(value: Double): Float =
            (offsetPx + sizePx - ((value - min) / (max - min)) * sizePx).toFloat()
    }

    /** X axis from 0 (or data minimum for RPM) to a nice ceiling of the data maximum. */
    fun xAxis(maxValue: Double, offsetPx: Float, sizePx: Float, startAtZero: Boolean = true): Axis {
        val min = if (startAtZero) 0.0 else maxValue * 0.0.coerceAtLeast(0.0)
        return Axis(min, niceCeiling(maxValue), offsetPx, sizePx)
    }

    /** Y axis from 0 to a nice ceiling of the data maximum. */
    fun yAxis(maxValue: Double, offsetPx: Float, sizePx: Float): Axis {
        return Axis(0.0, niceCeiling(maxValue), offsetPx, sizePx)
    }
}
