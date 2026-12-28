package com.roaddyno.app.data

import android.os.Build
import androidx.room.withTransaction
import com.roaddyno.app.domain.model.SpeedSample
import com.roaddyno.app.dyno.RpmCalibration
import com.roaddyno.app.dyno.RpmCalibrationPoint
import com.roaddyno.app.dyno.RunConfiguration

/** Single access point to recorded sessions and their raw samples. */
class MeasurementRepository(private val database: RoadDynoDatabase) {

    private val dao = database.sessionDao()

    val sessions = dao.observeSessions()

    suspend fun recoverInterruptedSessions() = dao.markInterruptedSessions()

    suspend fun createSession(config: RunConfiguration): Long {
        config.validate()
        val speeds = config.calibration?.points?.associate { it.rpm to it.speedKmh }
        return dao.insertSession(
            SessionEntity(
                createdAtMillis = System.currentTimeMillis(),
                status = "RECORDING",
                vehicleName = config.vehicleName,
                massKg = config.massKg,
                gear = config.gear,
                tyreSize = config.tyreSize,
                speedAt1000Kmh = speeds?.get(1000.0),
                speedAt2000Kmh = speeds?.get(2000.0),
                speedAt3000Kmh = speeds?.get(3000.0),
                ambientTemperatureC = config.ambientTemperatureC,
                ambientPressureMbar = config.ambientPressureMbar,
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            )
        )
    }

    suspend fun append(sessionId: Long, samples: List<SpeedSample>) {
        if (samples.isEmpty()) return
        val entities = samples.mapIndexed { index, sample -> sample.toEntity(sessionId, index) }
        database.withTransaction {
            dao.insertSamples(entities)
            dao.addSampleCount(sessionId, entities.size)
        }
    }

    suspend fun finish(sessionId: Long, status: String) = dao.setStatus(sessionId, status)

    suspend fun getSession(id: Long) = dao.getSession(id)

    suspend fun getSamples(id: Long): List<SpeedSample> =
        dao.getSamples(id).map { it.toDomain() }

    suspend fun delete(id: Long) = dao.deleteSession(id)

    fun configurationOf(session: SessionEntity): RunConfiguration? {
        val mass = session.massKg ?: return null
        val points = listOfNotNull(
            session.speedAt1000Kmh?.let { RpmCalibrationPoint(1000.0, it) },
            session.speedAt2000Kmh?.let { RpmCalibrationPoint(2000.0, it) },
            session.speedAt3000Kmh?.let { RpmCalibrationPoint(3000.0, it) },
        )
        return RunConfiguration(
            vehicleName = session.vehicleName,
            massKg = mass,
            gear = session.gear,
            tyreSize = session.tyreSize,
            calibration = points.takeIf { it.size >= 2 }?.let { RpmCalibration(it) },
            ambientTemperatureC = session.ambientTemperatureC,
            ambientPressureMbar = session.ambientPressureMbar,
        )
    }
}
