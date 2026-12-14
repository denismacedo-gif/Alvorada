package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY targetHour ASC, targetMinute ASC")
    fun observeAllAlarms(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE isEnabled = 1")
    suspend fun getEnabledAlarms(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    suspend fun getAlarmById(id: Long): AlarmEntity?

    @Query("SELECT COUNT(*) FROM alarms")
    suspend fun getAlarmCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: AlarmEntity): Long

    @Update
    suspend fun updateAlarm(alarm: AlarmEntity)

    @Delete
    suspend fun deleteAlarm(alarm: AlarmEntity)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteAlarmById(id: Long)

    @Query("SELECT * FROM wake_sessions ORDER BY completedAtMillis DESC LIMIT 30")
    fun observeRecentWakeSessions(): Flow<List<WakeSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWakeSession(session: WakeSessionEntity): Long

    @Query("DELETE FROM wake_sessions")
    suspend fun clearWakeSessions()

    @Query("SELECT * FROM sleep_sessions ORDER BY endedAtMillis DESC LIMIT 20")
    fun observeSleepSessions(): Flow<List<SleepSessionEntity>>

    @Query("SELECT * FROM sleep_sound_events WHERE sessionId = :sessionId ORDER BY timestampMillis DESC")
    fun observeSleepEventsForSession(sessionId: Long): Flow<List<SleepSoundEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSleepSession(session: SleepSessionEntity): Long

    @Update
    suspend fun updateSleepSession(session: SleepSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSleepEvents(events: List<SleepSoundEventEntity>)

    @Query("DELETE FROM sleep_sessions")
    suspend fun clearSleepSessions()
}
