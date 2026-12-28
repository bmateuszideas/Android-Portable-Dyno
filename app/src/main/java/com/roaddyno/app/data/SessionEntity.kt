package com.roaddyno.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAtMillis: Long,
    val status: String, // RECORDING | COMPLETED | INTERRUPTED
    val vehicleName: String = "",
    val massKg: Double? = null,
    val gear: Int? = null,
    val tyreSize: String? = null,
    val speedAt1000Kmh: Double? = null,
    val speedAt2000Kmh: Double? = null,
    val speedAt3000Kmh: Double? = null,
    val ambientTemperatureC: Double? = null,
    val ambientPressureMbar: Double? = null,
    val sampleCount: Int = 0,
    val deviceModel: String = "",
)
