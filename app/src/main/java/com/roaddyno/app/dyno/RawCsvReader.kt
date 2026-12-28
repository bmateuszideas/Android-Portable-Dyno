package com.roaddyno.app.dyno

import com.roaddyno.app.domain.model.SpeedSample
import java.io.Reader

/**
 * Reads back a raw-samples CSV produced by the exporter.
 * Only raw columns are read; derived columns are ignored.
 */
object RawCsvReader {

    fun read(reader: Reader): List<SpeedSample> = reader.buffered().useLines { lines ->
        val iterator = lines.iterator()
        require(iterator.hasNext()) { "Pusty plik CSV." }
        val header = split(iterator.next()).map { it.trim().removePrefix("﻿") }
        val timestamp = header.indexOf("timestamp_ns")
        val speed = header.indexOf("speed_mps")
        require(timestamp >= 0 && speed >= 0) { "CSV wymaga kolumn timestamp_ns i speed_mps." }
        val accuracy = header.indexOf("speed_accuracy_mps")
        val hasSpeed = header.indexOf("has_speed")
        val latitude = header.indexOf("latitude")
        val longitude = header.indexOf("longitude")
        val altitude = header.indexOf("altitude_m")
        val hAccuracy = header.indexOf("horizontal_accuracy_m")
        val bearing = header.indexOf("bearing_deg")
        val provider = header.indexOf("provider")

        iterator.asSequence().filter { it.isNotBlank() }.mapIndexed { index, line ->
            val cells = split(line)
            fun cell(at: Int): String? = if (at >= 0) cells.getOrNull(at)?.trim()?.takeIf { it.isNotBlank() } else null
            SpeedSample(
                timestampNs = cell(timestamp)?.toLongOrNull()
                    ?: throw IllegalArgumentException("Nieprawidłowy timestamp w wierszu ${index + 2}."),
                speedMps = cell(speed)?.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Nieprawidłowa prędkość w wierszu ${index + 2}."),
                speedAccuracyMps = cell(accuracy)?.toDoubleOrNull(),
                latitude = cell(latitude)?.toDoubleOrNull(),
                longitude = cell(longitude)?.toDoubleOrNull(),
                altitudeM = cell(altitude)?.toDoubleOrNull(),
                horizontalAccuracyM = cell(hAccuracy)?.toDoubleOrNull(),
                bearingDeg = cell(bearing)?.toDoubleOrNull(),
                hasSpeed = cell(hasSpeed)?.lowercase() != "false",
                provider = cell(provider),
            )
        }.toList()
    }

    private fun split(line: String): List<String> {
        val result = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            when {
                quoted && line[i] == '"' && i + 1 < line.length && line[i + 1] == '"' -> {
                    cell.append('"'); i++
                }
                line[i] == '"' -> quoted = !quoted
                line[i] == ',' && !quoted -> {
                    result += cell.toString(); cell.clear()
                }
                else -> cell.append(line[i])
            }
            i++
        }
        result += cell.toString()
        return result
    }
}
