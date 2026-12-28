package com.roaddyno.app.export

import android.content.Context
import android.net.Uri
import com.roaddyno.app.data.SpeedSampleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Writes the raw, unmodified samples of a session to a CSV file chosen by the user. */
class CsvExporter(private val context: Context) {

    suspend fun export(uri: Uri, samples: List<SpeedSampleEntity>) = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openOutputStream(uri, "w")
            ?: throw IOException("Nie można otworzyć wybranego pliku.")
        stream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.appendLine(
                "sample_index,timestamp_ns,elapsed_s,speed_mps,speed_kmh,has_speed," +
                    "speed_accuracy_mps,latitude,longitude,altitude_m,horizontal_accuracy_m," +
                    "bearing_deg,provider"
            )
            val first = samples.firstOrNull()?.timestampNs ?: 0L
            samples.forEachIndexed { index, entity ->
                val fields = listOf(
                    index.toString(),
                    entity.timestampNs.toString(),
                    "%.9f".format((entity.timestampNs - first) / 1e9),
                    entity.speedMps.toString(),
                    (entity.speedMps * 3.6).toString(),
                    entity.hasSpeed.toString(),
                    entity.speedAccuracyMps.csvNumber(),
                    entity.latitude.csvNumber(),
                    entity.longitude.csvNumber(),
                    entity.altitudeM.csvNumber(),
                    entity.horizontalAccuracyM.csvNumber(),
                    entity.bearingDeg.csvNumber(),
                    entity.provider.csvText(),
                )
                writer.appendLine(fields.joinToString(","))
            }
        }
    }

    private fun Double?.csvNumber(): String = this?.toString() ?: ""

    private fun String?.csvText(): String =
        this?.let { "\"${it.replace("\"", "\"\"")}\"" } ?: ""
}
