package com.roaddyno.app.export

import com.roaddyno.app.dyno.DynoEngine
import com.roaddyno.app.dyno.DynoResult
import com.roaddyno.app.dyno.RunConfiguration
import java.io.Writer

/**
 * Writes the derived dyno curve (torque/power per speed) as a separate CSV.
 * The raw-samples CSV is never replaced by this file.
 */
object DynoCsvWriter {

    fun write(writer: Writer, result: DynoResult, config: RunConfiguration) {
        writer.write(
            "algorithm,vehicle,mass_kg,gear,tyre_size,wheel_radius_m," +
                "elapsed_s,speed_kmh,rpm,wheel_torque_nm,loss_torque_nm,corrected_torque_nm," +
                "wheel_power_kw,corrected_power_kw\n"
        )
        for (point in result.points) {
            val fields = listOf(
                DynoEngine.VERSION,
                config.vehicleName,
                config.massKg,
                config.gear,
                config.tyreSize,
                config.tyre?.radiusM,
                point.elapsedSeconds,
                point.speedKmh,
                point.rpm,
                point.wheelTorqueNm,
                point.lossTorqueNm,
                point.correctedTorqueNm,
                point.wheelPowerKw,
                point.correctedPowerKw,
            )
            writer.write(fields.joinToString(",") { value ->
                "\"${(value?.toString() ?: "").replace("\"", "\"\"")}\""
            } + "\n")
        }
    }
}
