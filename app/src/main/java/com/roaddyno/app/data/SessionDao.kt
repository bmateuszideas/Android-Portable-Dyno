package com.roaddyno.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {

    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Insert
    suspend fun insertSamples(samples: List<SpeedSampleEntity>)

    @Query("UPDATE sessions SET sampleCount = sampleCount + :count WHERE id = :sessionId")
    suspend fun addSampleCount(sessionId: Long, count: Int)

    @Query("UPDATE sessions SET status = :status WHERE id = :sessionId")
    suspend fun setStatus(sessionId: Long, status: String)

    @Query("UPDATE sessions SET status = 'INTERRUPTED' WHERE status = 'RECORDING'")
    suspend fun markInterruptedSessions()

    @Query("SELECT * FROM sessions ORDER BY id DESC")
    fun observeSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :sessionId")
    suspend fun getSession(sessionId: Long): SessionEntity?

    @Query("SELECT * FROM samples WHERE sessionId = :sessionId ORDER BY sampleIndex ASC")
    suspend fun getSamples(sessionId: Long): List<SpeedSampleEntity>

    @Query("DELETE FROM sessions WHERE id = :sessionId AND status != 'RECORDING'")
    suspend fun deleteSession(sessionId: Long)
}
