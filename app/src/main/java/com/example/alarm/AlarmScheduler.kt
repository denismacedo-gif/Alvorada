package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.AlarmEntity

class AlarmScheduler(private val context: Context) {
    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        val mgr = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            mgr.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleAlarm(alarm: AlarmEntity) {
        if (!alarm.isEnabled) {
            cancelAlarm(alarm.id)
            return
        }
        val mgr = alarmManager ?: return
        val scheduled = ProgressiveVolumeCurve.computeNextTrigger(alarm)

        // 1. Primary window-start trigger (T - windowMinutes)
        val primaryIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_INITIAL_ELAPSED_MS, scheduled.initialElapsedMillis)
            putExtra(EXTRA_IS_BACKUP_FAILSAFE, false)
        }
        val primaryPending = PendingIntent.getBroadcast(
            context,
            alarm.id.toInt(),
            primaryIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(mgr, scheduled.triggerAtMillis, primaryPending, alarm.id.toInt() + 10_000)

        // 2. Redundant failsafe trigger at exact target time (T) in case OEM Doze delayed window start
        val backupIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_INITIAL_ELAPSED_MS, alarm.windowMinutes.coerceAtLeast(1) * 60_000L)
            putExtra(EXTRA_IS_BACKUP_FAILSAFE, true)
        }
        val backupPending = PendingIntent.getBroadcast(
            context,
            alarm.id.toInt() + BACKUP_REQUEST_OFFSET,
            backupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactOrFallback(mgr, scheduled.targetAtMillis, backupPending, alarm.id.toInt() + 30_000)
    }

    fun scheduleGentleSnooze(alarmId: Long, snoozeMinutes: Int, resumeElapsedMillis: Long = -1L) {
        val mgr = alarmManager ?: return
        val triggerMillis = System.currentTimeMillis() + snoozeMinutes * 60_000L

        val triggerIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_SNOOZE_RESUME, true)
            if (resumeElapsedMillis >= 0L) {
                putExtra(EXTRA_INITIAL_ELAPSED_MS, resumeElapsedMillis)
            }
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarmId.toInt() + SNOOZE_REQUEST_OFFSET,
            triggerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactOrFallback(mgr, triggerMillis, pendingIntent, alarmId.toInt() + 20_000)
    }

    fun cancelBackupOnly(alarmId: Long) {
        val mgr = alarmManager ?: return
        runCatching {
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_TRIGGER_ALARM
            }
            val backupPending = PendingIntent.getBroadcast(
                context,
                alarmId.toInt() + BACKUP_REQUEST_OFFSET,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (backupPending != null) {
                mgr.cancel(backupPending)
                backupPending.cancel()
            }
        }
    }

    fun cancelAlarm(alarmId: Long) {
        val mgr = alarmManager ?: return
        runCatching {
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_TRIGGER_ALARM
            }
            listOf(0, BACKUP_REQUEST_OFFSET, SNOOZE_REQUEST_OFFSET).forEach { offset ->
                val pending = PendingIntent.getBroadcast(
                    context,
                    alarmId.toInt() + offset,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pending != null) {
                    mgr.cancel(pending)
                    pending.cancel()
                }
            }
        }
    }

    private fun scheduleExactOrFallback(
        mgr: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        showRequestCode: Int
    ) {
        if (canScheduleExactAlarms()) {
            val scheduledClock = runCatching {
                val showAppIntent = PendingIntent.getActivity(
                    context,
                    showRequestCode,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val clockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showAppIntent)
                mgr.setAlarmClock(clockInfo, pendingIntent)
                true
            }.getOrDefault(false)
            if (scheduledClock) return

            val scheduledExact = runCatching {
                mgr.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                true
            }.getOrDefault(false)
            if (scheduledExact) return
        }

        runCatching {
            mgr.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    companion object {
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_INITIAL_ELAPSED_MS = "extra_initial_elapsed_ms"
        const val EXTRA_IS_SNOOZE_RESUME = "extra_is_snooze_resume"
        const val EXTRA_IS_BACKUP_FAILSAFE = "extra_is_backup_failsafe"
        private const val BACKUP_REQUEST_OFFSET = 25_000
        private const val SNOOZE_REQUEST_OFFSET = 50_000
    }
}
