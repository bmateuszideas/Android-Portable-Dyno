package com.roaddyno.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.roaddyno.app.domain.model.SpeedSample

@Entity(
    tableName = "samples",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("sessionId")],
)
data class SpeedSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val sampleIndex: Int,
    val timestampNs: Long,
    val speedMps: Double,
    val speedAccuracyMps: Double?,
    val latitude: Double?,
    val longitude: Double?,
    val altitudeM: Double?,
    val horizontalAccuracyM: Double?,
    val bearingDeg: Double?,
    val hasSpeed: Boolean,
    val provider: String?,
)

fun SpeedSample.toEntity(sessionId: Long, index: Int) = SpeedSampleEntity(
    sessionId = sessionId,
    sampleIndex = index,
    timestampNs = timestampNs,
    speedMps = speedMps,
    speedAccuracyMps = speedAccuracyMps,
    latitude = latitude,
    longitude = longitude,
    altitudeM = altitudeM,
    horizontalAccuracyM = horizontalAccuracyM,
    bearingDeg = bearingDeg,
    hasSpeed = hasSpeed,
    provider = provider,
)

fun SpeedSampleEntity.toDomain() = SpeedSample(
    timestampNs = timestampNs,
    speedMps = speedMps,
    speedAccuracyMps = speedAccuracyMps,
    latitude = latitude,
    longitude = longitude,
    altitudeM = altitudeM,
    horizontalAccuracyM = horizontalAccuracyM,
    bearingDeg = bearingDeg,
    hasSpeed = hasSpeed,
    provider = provider,
)
