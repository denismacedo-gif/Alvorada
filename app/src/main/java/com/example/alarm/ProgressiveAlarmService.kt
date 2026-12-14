package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.AlvoradaApplication
import com.example.R
import com.example.data.AlarmEntity
import com.example.data.SoundProfile
import com.example.data.WakeChallengeType
import com.example.wake.WakeUpActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ProgressiveAlarmService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var rampJob: Job? = null
    private lateinit var tonePlayer: ProgressiveTonePlayer
    private lateinit var systemVolumeController: SystemVolumeController
    private lateinit var smartwatchBridge: SmartwatchBridge
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastVibrationTickMs: Long = 0L
    private var lastWatchPulseTickMs: Long = 0L
    private var currentIsPreview: Boolean = false

    override fun onCreate() {
        super.onCreate()
        tonePlayer = ProgressiveTonePlayer(applicationContext)
        systemVolumeController = SystemVolumeController(applicationContext)
        smartwatchBridge = SmartwatchBridge(applicationContext)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_WAKE -> {
                val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
                val isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
                stopRingingAndFinish(alarmId = alarmId, isPreview = isPreview, isSnooze = false)
                return START_NOT_STICKY
            }

            ACTION_GENTLE_SNOOZE -> {
                val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
                val isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
                stopRingingAndFinish(alarmId = alarmId, isPreview = isPreview, isSnooze = true)
                return START_NOT_STICKY
            }

            ACTION_START_PREVIEW, ACTION_START_ALARM, null -> {
                val alarmId = intent?.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L) ?: -1L
                val isPreview = intent?.action == ACTION_START_PREVIEW
                currentIsPreview = isPreview
                val initialElapsedMs = intent?.getLongExtra(AlarmScheduler.EXTRA_INITIAL_ELAPSED_MS, 0L) ?: 0L
                val isSnoozeResume = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE_RESUME, false) ?: false

                val fallbackHour = intent?.getIntExtra(EXTRA_TARGET_HOUR, 7) ?: 7
                val fallbackMinute = intent?.getIntExtra(EXTRA_TARGET_MINUTE, 0) ?: 0
                val fallbackWindow = intent?.getIntExtra(EXTRA_WINDOW_MINUTES, 30) ?: 30
                val fallbackLabel = intent?.getStringExtra(EXTRA_LABEL) ?: "Despertar Suave"
                val fallbackSound = intent?.getStringExtra(EXTRA_SOUND_PROFILE)
                    ?: SoundProfile.AMANHECER_HARMONICO.name
                val fallbackChallenge = intent?.getStringExtra(EXTRA_CHALLENGE_TYPE)
                    ?: WakeChallengeType.DESLIZAR.name
                val fallbackMaxVol = intent?.getIntExtra(EXTRA_MAX_VOLUME, 95) ?: 95
                val fallbackVibrate = intent?.getBooleanExtra(EXTRA_VIBRATE, true) ?: true

                val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                }
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    buildWakeNotification(
                        label = fallbackLabel,
                        volumePercent = 4,
                        isPreview = isPreview
                    ),
                    fgType
                )

                acquireWakeLock()

                serviceScope.launch {
                    val app = application as AlvoradaApplication
                    val prefs = app.container.preferencesRepository.preferences.first()
                    val loaded = if (alarmId > 0L) app.container.alarmRepository.getAlarmById(alarmId) else null
                    val alarm = loaded ?: AlarmEntity(
                        id = alarmId,
                        targetHour = fallbackHour,
                        targetMinute = fallbackMinute,
                        label = fallbackLabel,
                        windowMinutes = fallbackWindow,
                        soundProfileName = fallbackSound,
                        maxVolumePercent = fallbackMaxVol,
                        vibrateEnabled = fallbackVibrate,
                        challengeTypeName = fallbackChallenge
                    )

                    val effectiveInitialElapsed = if (isSnoozeResume) {
                        (alarm.windowMinutes * 60_000L * 0.55f).toLong()
                    } else {
                        initialElapsedMs
                    }

                    beginProgressiveRamp(
                        alarm = alarm,
                        initialElapsedMs = effectiveInitialElapsed,
                        isPreview = isPreview,
                        overrideSystemVolume = prefs.overrideSystemAlarmVolume,
                        smartwatchSyncEnabled = prefs.smartwatchSyncEnabled,
                        preferredWatchAddress = prefs.preferredWatchAddress
                    )

                    if (!isPreview) {
                        launchWakeActivity()
                    }
                }
            }
        }
        return START_STICKY
    }

    private fun beginProgressiveRamp(
        alarm: AlarmEntity,
        initialElapsedMs: Long,
        isPreview: Boolean,
        overrideSystemVolume: Boolean,
        smartwatchSyncEnabled: Boolean,
        preferredWatchAddress: String
    ) {
        rampJob?.cancel()
        val windowMillis = alarm.windowMinutes.coerceAtLeast(1) * 60_000L
        val previewDurationMs = 45_000L
        val speedMultiplier = if (isPreview) windowMillis.toFloat() / previewDurationMs.toFloat() else 1f

        systemVolumeController.captureOriginalVolume()

        val startProgress = ProgressiveVolumeCurve.computeProgress(initialElapsedMs, windowMillis)
        val startVol = ProgressiveVolumeCurve.computeVolumeFraction(startProgress, alarm.maxVolumePercent)
        val initialApplied = systemVolumeController.applyProgressiveVolume(
            desiredFraction = startVol,
            maxVolumePercent = alarm.maxVolumePercent,
            allowSystemVolumeOverride = overrideSystemVolume
        )

        tonePlayer.start(alarm.soundProfile, initialApplied.dspGain)

        val startedRealtimeMs = SystemClock.elapsedRealtime()
        lastVibrationTickMs = 0L
        lastWatchPulseTickMs = 0L
        var lastNotifiedPercent = -1
        var watchVibratedName: String? = null

        rampJob = serviceScope.launch {
            while (isActive) {
                val wallElapsed = (SystemClock.elapsedRealtime() - startedRealtimeMs).coerceAtLeast(0L)
                val effectiveElapsed = initialElapsedMs + (wallElapsed * speedMultiplier).toLong()
                val progress = ProgressiveVolumeCurve.computeProgress(effectiveElapsed, windowMillis)
                val volumeFraction = ProgressiveVolumeCurve.computeVolumeFraction(progress, alarm.maxVolumePercent)
                val phase = ProgressiveVolumeCurve.computePhase(progress)

                val applied = systemVolumeController.applyProgressiveVolume(
                    desiredFraction = volumeFraction,
                    maxVolumePercent = alarm.maxVolumePercent,
                    allowSystemVolumeOverride = overrideSystemVolume
                )

                tonePlayer.updateProgress(applied.dspGain, progress)

                // Smartwatch vibration pulses only when possible & enabled
                val watchThreshold = if (isPreview) 0.25f else 0.34f
                if (smartwatchSyncEnabled && alarm.vibrateEnabled && progress >= watchThreshold) {
                    val watchIntervalMs = when {
                        isPreview -> 6000L
                        progress >= 0.68f -> 5000L
                        else -> 10_000L
                    }
                    val nowWatch = SystemClock.elapsedRealtime()
                    if (lastWatchPulseTickMs == 0L || nowWatch - lastWatchPulseTickMs >= watchIntervalMs) {
                        lastWatchPulseTickMs = nowWatch
                        val sentWatch = smartwatchBridge.sendVibrationPulse(
                            phase = phase,
                            alarmLabel = alarm.label.ifBlank { "Alvorada" },
                            preferredAddress = preferredWatchAddress
                        )
                        if (sentWatch != null) {
                            watchVibratedName = sentWatch
                        }
                    }
                }

                val state = ActiveWakeState(
                    alarmId = alarm.id,
                    label = alarm.label.ifBlank { "Despertar Suave" },
                    targetHour = alarm.targetHour,
                    targetMinute = alarm.targetMinute,
                    windowMinutes = alarm.windowMinutes,
                    soundProfile = alarm.soundProfile,
                    challengeType = alarm.challengeType,
                    maxVolumePercent = alarm.maxVolumePercent,
                    elapsedMillis = effectiveElapsed,
                    windowMillis = windowMillis,
                    progress = progress,
                    volumeFraction = volumeFraction,
                    systemVolumeStep = applied.systemStep,
                    systemVolumeMaxStep = applied.systemMaxStep,
                    systemVolumeAdjusted = applied.adjustedSystem,
                    watchVibratedName = watchVibratedName,
                    phase = phase,
                    isPreview = isPreview
                )
                AlarmStateBus.update(state)

                val currentPct = state.currentVolumePercent
                if (kotlin.math.abs(currentPct - lastNotifiedPercent) >= 5) {
                    lastNotifiedPercent = currentPct
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    runCatching {
                        nm?.notify(
                            NOTIFICATION_ID,
                            buildWakeNotification(
                                label = state.label,
                                volumePercent = currentPct,
                                isPreview = isPreview
                            )
                        )
                    }
                }

                if (alarm.vibrateEnabled && progress >= 0.45f) {
                    val intervalMs = if (progress >= 0.80f) 2500L else 6000L
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastVibrationTickMs >= intervalMs) {
                        lastVibrationTickMs = now
                        pulseVibration(strong = progress >= 0.80f)
                    }
                }

                delay(350L)
            }
        }
    }

    private fun stopRingingAndFinish(alarmId: Long, isPreview: Boolean, isSnooze: Boolean) {
        rampJob?.cancel()
        tonePlayer.stop()
        cancelVibration()
        smartwatchBridge.release()
        AlarmStateBus.update(null)

        serviceScope.launch {
            val app = application as AlvoradaApplication
            val prefs = app.container.preferencesRepository.preferences.first()

            if (isPreview || prefs.restoreSystemVolumeAfterWake) {
                systemVolumeController.restoreOriginalVolume()
            } else {
                systemVolumeController.clearCapturedVolume()
            }

            if (!isPreview && alarmId > 0L) {
                app.container.alarmScheduler.cancelBackupOnly(alarmId)
                if (isSnooze) {
                    app.container.alarmScheduler.scheduleGentleSnooze(
                        alarmId = alarmId,
                        snoozeMinutes = prefs.gentleSnoozeMinutes
                    )
                } else {
                    app.container.alarmRepository.disableIfOneShot(alarmId)
                }
            }
            releaseWakeLock()
            ServiceCompat.stopForeground(this@ProgressiveAlarmService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun launchWakeActivity() {
        val intent = Intent(this, WakeUpActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        runCatching { startActivity(intent) }
    }

    private fun pulseVibration(strong: Boolean) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        if (!runCatching { vibrator.hasVibrator() }.getOrDefault(false)) return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val duration = if (strong) 450L else 220L
                val amplitude = if (vibrator.hasAmplitudeControl()) {
                    if (strong) 180 else 75
                } else {
                    VibrationEffect.DEFAULT_AMPLITUDE
                }
                vibrator.vibrate(VibrationEffect.createOneShot(duration, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(if (strong) 450L else 220L)
            }
        }
    }

    private fun cancelVibration() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        runCatching { vibrator?.cancel() }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Alvorada:ProgressiveWakeLock").apply {
                acquire(65 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let {
                if (it.isHeld) it.release()
            }
        }
        wakeLock = null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Despertar Progressivo",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Controla a janela de 30 minutos de despertar suave do Alvorada"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildWakeNotification(
        label: String,
        volumePercent: Int,
        isPreview: Boolean
    ): Notification {
        val fullScreenIntent = Intent(this, WakeUpActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isPreview) "Simulação: $label" else label
        val text = "Despertar progressivo em andamento • Volume $volumePercent%"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setLocalOnly(true)
            .setSilent(true)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()
    }

    override fun onDestroy() {
        rampJob?.cancel()
        tonePlayer.stop()
        cancelVibration()
        smartwatchBridge.release()
        if (currentIsPreview) {
            systemVolumeController.restoreOriginalVolume()
        }
        releaseWakeLock()
        AlarmStateBus.update(null)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "alvorada_wake_channel"
        const val NOTIFICATION_ID = 707

        const val ACTION_START_ALARM = "com.example.alarm.ACTION_START_ALARM"
        const val ACTION_START_PREVIEW = "com.example.alarm.ACTION_START_PREVIEW"
        const val ACTION_STOP_WAKE = "com.example.alarm.ACTION_STOP_WAKE"
        const val ACTION_GENTLE_SNOOZE = "com.example.alarm.ACTION_GENTLE_SNOOZE"

        const val EXTRA_IS_PREVIEW = "extra_is_preview"
        const val EXTRA_TARGET_HOUR = "extra_target_hour"
        const val EXTRA_TARGET_MINUTE = "extra_target_minute"
        const val EXTRA_WINDOW_MINUTES = "extra_window_minutes"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_SOUND_PROFILE = "extra_sound_profile"
        const val EXTRA_CHALLENGE_TYPE = "extra_challenge_type"
        const val EXTRA_MAX_VOLUME = "extra_max_volume"
        const val EXTRA_VIBRATE = "extra_vibrate"

        fun startPreview(context: Context, alarm: AlarmEntity) {
            val intent = Intent(context, ProgressiveAlarmService::class.java).apply {
                action = ACTION_START_PREVIEW
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
                putExtra(EXTRA_TARGET_HOUR, alarm.targetHour)
                putExtra(EXTRA_TARGET_MINUTE, alarm.targetMinute)
                putExtra(EXTRA_WINDOW_MINUTES, alarm.windowMinutes)
                putExtra(EXTRA_LABEL, alarm.label)
                putExtra(EXTRA_SOUND_PROFILE, alarm.soundProfileName)
                putExtra(EXTRA_CHALLENGE_TYPE, alarm.challengeTypeName)
                putExtra(EXTRA_MAX_VOLUME, alarm.maxVolumePercent)
                putExtra(EXTRA_VIBRATE, alarm.vibrateEnabled)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stopWake(context: Context, alarmId: Long, isPreview: Boolean) {
            val intent = Intent(context, ProgressiveAlarmService::class.java).apply {
                action = ACTION_STOP_WAKE
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_IS_PREVIEW, isPreview)
            }
            val sent = runCatching {
                context.startService(intent)
                true
            }.getOrDefault(false)
            if (!sent) {
                AlarmStateBus.update(null)
            }
        }

        fun gentleSnooze(context: Context, alarmId: Long, isPreview: Boolean) {
            val intent = Intent(context, ProgressiveAlarmService::class.java).apply {
                action = ACTION_GENTLE_SNOOZE
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_IS_PREVIEW, isPreview)
            }
            val sent = runCatching {
                context.startService(intent)
                true
            }.getOrDefault(false)
            if (!sent) {
                AlarmStateBus.update(null)
            }
        }
    }
}
