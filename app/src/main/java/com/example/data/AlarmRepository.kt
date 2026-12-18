package com.example.data

import com.example.alarm.AlarmScheduler
import kotlinx.coroutines.flow.Flow

class AlarmRepository(
    private val alarmDao: AlarmDao,
    private val alarmScheduler: AlarmScheduler
) {
    val alarms: Flow<List<AlarmEntity>> = alarmDao.observeAllAlarms()
    val recentSessions: Flow<List<WakeSessionEntity>> = alarmDao.observeRecentWakeSessions()
    val sleepSessions: Flow<List<SleepSessionEntity>> = alarmDao.observeSleepSessions()

    fun observeSleepEvents(sessionId: Long): Flow<List<SleepSoundEventEntity>> =
        alarmDao.observeSleepEventsForSession(sessionId)

    suspend fun getAlarmById(id: Long): AlarmEntity? = alarmDao.getAlarmById(id)

    suspend fun saveAlarm(alarm: AlarmEntity): Long {
        val cleanAlarm = alarm.copy(skipUntilMillis = 0L)
        val savedId = if (cleanAlarm.id == 0L) {
            alarmDao.insertAlarm(cleanAlarm)
        } else {
            alarmDao.updateAlarm(cleanAlarm)
            cleanAlarm.id
        }
        val savedAlarm = cleanAlarm.copy(id = savedId)
        if (savedAlarm.isEnabled) {
            alarmScheduler.scheduleAlarm(savedAlarm)
        } else {
            alarmScheduler.cancelAlarm(savedId)
        }
        return savedId
    }

    suspend fun toggleAlarm(alarm: AlarmEntity, enabled: Boolean) {
        val updated = alarm.copy(
            isEnabled = enabled,
            skipUntilMillis = if (enabled) 0L else alarm.skipUntilMillis
        )
        alarmDao.updateAlarm(updated)
        if (enabled) {
            alarmScheduler.scheduleAlarm(updated)
        } else {
            alarmScheduler.cancelAlarm(updated.id)
        }
    }

    suspend fun deleteAlarm(alarm: AlarmEntity) {
        alarmScheduler.cancelAlarm(alarm.id)
        alarmDao.deleteAlarm(alarm)
    }

    suspend fun rescheduleAllEnabled() {
        alarmDao.getEnabledAlarms().forEach { alarm ->
            alarmScheduler.scheduleAlarm(alarm)
        }
    }

    suspend fun disableIfOneShot(alarmId: Long) {
        val alarm = alarmDao.getAlarmById(alarmId) ?: return
        if (alarm.repeatDaysBitmask == 0) {
            alarmDao.updateAlarm(alarm.copy(isEnabled = false, skipUntilMillis = 0L))
            alarmScheduler.cancelAlarm(alarmId)
        } else {
            val now = System.currentTimeMillis()
            val currentTrigger = com.example.alarm.ProgressiveVolumeCurve.computeNextTrigger(
                alarm = alarm.copy(skipUntilMillis = 0L),
                nowMillis = now
            )
            val skipUntil = maxOf(currentTrigger.targetAtMillis, now) + 60_000L
            val updated = alarm.copy(skipUntilMillis = skipUntil)
            alarmDao.updateAlarm(updated)
            alarmScheduler.scheduleAlarm(updated)
        }
    }

    suspend fun recordWakeSession(session: WakeSessionEntity) {
        alarmDao.insertWakeSession(session)
    }

    suspend fun clearWakeHistory() {
        alarmDao.clearWakeSessions()
    }

    suspend fun createSleepAuditSession(session: SleepSessionEntity): Long {
        return alarmDao.insertSleepSession(session)
    }

    suspend fun checkpointSleepAuditSession(
        session: SleepSessionEntity,
        newEvents: List<SleepSoundEventEntity>
    ) {
        alarmDao.updateSleepSession(session)
        if (newEvents.isNotEmpty()) {
            alarmDao.insertSleepEvents(newEvents.map { it.copy(sessionId = session.id) })
        }
    }

    suspend fun recordSleepAuditSession(
        session: SleepSessionEntity,
        events: List<SleepSoundEventEntity>
    ): Long {
        val sessionId = alarmDao.insertSleepSession(session)
        if (events.isNotEmpty()) {
            alarmDao.insertSleepEvents(events.map { it.copy(sessionId = sessionId) })
        }
        return sessionId
    }

    suspend fun clearSleepAuditHistory() {
        alarmDao.clearSleepSessions()
    }

    suspend fun seedInitialAlarmIfEmpty() {
        if (alarmDao.getAlarmCount() == 0) {
            val morningAlarm = AlarmEntity(
                targetHour = 7,
                targetMinute = 0,
                label = "Despertar Suave",
                isEnabled = true,
                repeatDaysBitmask = DayMask.WEEKDAYS,
                windowMinutes = 30,
                soundProfileName = SoundProfile.MELODIA_ANTI_INERCIA.name,
                maxVolumePercent = 100,
                vibrateEnabled = true,
                challengeTypeName = WakeChallengeType.DESLIZAR.name
            )
            saveAlarm(morningAlarm)
        }
    }
}
