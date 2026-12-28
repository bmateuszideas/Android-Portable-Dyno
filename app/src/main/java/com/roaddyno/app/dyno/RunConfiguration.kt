package com.roaddyno.app.dyno

/**
 * Inputs of one measurement run, stored together with the recording.
 * [massKg] is the actual measured mass of the vehicle (car + driver + load).
 * [gear] is the gear used for the pull. [tyreSize] gives the wheel radius.
 * [calibration] converts speed to engine RPM via the fixed gear ratio.
 */
data class RunConfiguration(
    val vehicleName: String = "",
    val massKg: Double,
    val gear: Int? = null,
    val tyreSize: String? = null,
    val calibration: RpmCalibration? = null,
) {
    val tyre: TyreGeometry?
        get() = tyreSize?.takeIf { it.isNotBlank() }?.let { TyreGeometry.parse(it) }

    fun validate(): RunConfiguration {
        require(massKg.isFinite() && massKg > 0) { "Podaj rzeczywistą masę pomiarową w kg." }
        require(gear == null || gear > 0) { "Podaj numer biegu." }
        require(tyreSize != null) { "Podaj rozmiar opony (potrzebny do promienia koła)." }
        tyre // throws on malformed size
        return this
    }
}
