package com.roaddyno.app.domain.model

/**
 * One raw speed fix from a speed source (GNSS by default).
 * [timestampNs] is a monotonic clock timestamp in nanoseconds.
 * Instances are immutable and are never modified after creation.
 */
data class SpeedSample(
    val timestampNs: Long,
    val speedMps: Double,
    val speedAccuracyMps: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeM: Double? = null,
    val horizontalAccuracyM: Double? = null,
    val bearingDeg: Double? = null,
    val hasSpeed: Boolean = true,
    val provider: String? = null,
)
