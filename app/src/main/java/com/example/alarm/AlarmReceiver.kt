package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.wake.WakeUpActivity

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TRIGGER_ALARM) return

        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        val initialElapsedMs = intent.getLongExtra(AlarmScheduler.EXTRA_INITIAL_ELAPSED_MS, 0L)
        val isSnoozeResume = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE_RESUME, false)
        val isBackupFailsafe = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_BACKUP_FAILSAFE, false)

        // If the primary 30-min progressive window already started this alarm, skip redundant backup
        val currentActive = AlarmStateBus.activeWakeState.value
        if (isBackupFailsafe && currentActive != null && currentActive.alarmId == alarmId) {
            return
        }

        val serviceIntent = Intent(context, ProgressiveAlarmService::class.java).apply {
            action = ProgressiveAlarmService.ACTION_START_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_INITIAL_ELAPSED_MS, initialElapsedMs)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE_RESUME, isSnoozeResume)
        }

        val started = runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
            true
        }.getOrDefault(false)

        if (!started) {
            postFallbackAlarmNotification(context, alarmId, initialElapsedMs, isSnoozeResume)
        }
    }

    private fun postFallbackAlarmNotification(
        context: Context,
        alarmId: Long,
        initialElapsedMs: Long,
        isSnoozeResume: Boolean
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                FALLBACK_CHANNEL_ID,
                "Alarme de Segurança",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Disparo de segurança caso o sistema restrinja serviços em segundo plano"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                if (soundUri != null) {
                    setSound(
                        soundUri,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
            }
            nm.createNotificationChannel(channel)
        }

        val startIntent = Intent(context, ProgressiveAlarmService::class.java).apply {
            action = ProgressiveAlarmService.ACTION_START_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_INITIAL_ELAPSED_MS, initialElapsedMs)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE_RESUME, isSnoozeResume)
        }
        val startPending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                context,
                4001,
                startIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                context,
                4001,
                startIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val fullScreenIntent = Intent(context, WakeUpActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            4002,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, FALLBACK_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Alvorada • Hora de despertar")
            .setContentText("Toque para abrir o despertar progressivo")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(startPending)
            .setFullScreenIntent(fullScreenPending, true)

        if (soundUri != null) {
            builder.setSound(soundUri)
        }

        runCatching {
            nm.notify(FALLBACK_NOTIFICATION_ID, builder.build())
        }
    }

    companion object {
        const val ACTION_TRIGGER_ALARM = "com.example.alarm.ACTION_TRIGGER_ALARM"
        private const val FALLBACK_CHANNEL_ID = "alvorada_fallback_alarm_channel"
        private const val FALLBACK_NOTIFICATION_ID = 708
    }
}
