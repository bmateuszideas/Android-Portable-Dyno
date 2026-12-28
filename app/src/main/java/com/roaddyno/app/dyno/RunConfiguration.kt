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
    val ambientTemperatureC: Double? = null,
    val ambientPressureMbar: Double? = null,
) {
    val tyre: TyreGeometry?
        get() = tyreSize?.takeIf { it.isNotBlank() }?.let { TyreGeometry.parse(it) }

    /** DIN 70020 correction factor, available when both ambient values were entered. */
    val din70020Factor: Double?
        get() = if (ambientTemperatureC != null && ambientPressureMbar != null) {
            Din70020.correctionFactor(ambientPressureMbar, ambientTemperatureC)
        } else null

    fun validate(): RunConfiguration {
        require(massKg.isFinite() && massKg > 0) { "Podaj rzeczywistą masę pomiarową w kg." }
        require(gear == null || gear > 0) { "Podaj numer biegu." }
        require(tyreSize != null) { "Podaj rozmiar opony (potrzebny do promienia koła)." }
        tyre // throws on malformed size
        require(
            (ambientTemperatureC == null) == (ambientPressureMbar == null)
        ) { "Podaj oba warunki otoczenia: temperaturę i ciśnienie, albo oba zostaw puste." }
        if (ambientTemperatureC != null && ambientPressureMbar != null) {
            require(ambientTemperatureC in -60.0..60.0) { "Temperatura otoczenia poza zakresem [-60, 60] °C." }
            require(ambientPressureMbar in 300.0..1200.0) { "Ciśnienie poza zakresem [300, 1200] mbar." }
        }
        return this
    }
}
