package com.roaddyno.app.dyno

import kotlin.math.PI

/**
 * Nominal tyre geometry parsed from the sidewall marking, e.g. "225/45 R17".
 * Used to derive the loaded wheel radius needed for torque/power conversion.
 */
data class TyreGeometry(
    val widthMm: Int,
    val aspectPercent: Int,
    val rimInches: Double,
) {
    init {
        require(widthMm > 0 && aspectPercent > 0 && rimInches.isFinite() && rimInches > 0)
    }

    val diameterM: Double
        get() = (rimInches * 25.4 + 2.0 * widthMm * aspectPercent / 100.0) / 1000.0

    val radiusM: Double
        get() = diameterM / 2.0

    val circumferenceM: Double
        get() = PI * diameterM

    fun wheelAngularVelocity(speedMps: Double): Double = speedMps / radiusM

    companion object {
        private val PATTERN = Regex(
            """^\s*(\d{3})\s*/\s*(\d{2,3})\s*[ZR]?\s*(\d{2}(?:[.,]\d+)?)\s*$""",
            RegexOption.IGNORE_CASE,
        )

        fun parse(text: String): TyreGeometry {
            val match = PATTERN.matchEntire(text)
                ?: throw IllegalArgumentException("Podaj rozmiar opony, np. 225/45 R17.")
            return TyreGeometry(
                widthMm = match.groupValues[1].toInt(),
                aspectPercent = match.groupValues[2].toInt(),
                rimInches = match.groupValues[3].replace(',', '.').toDouble(),
            )
        }
    }
}
