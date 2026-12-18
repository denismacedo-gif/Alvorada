package com.example.sleep

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.AlvoradaApplication
import com.example.MainActivity
import com.example.R
import com.example.data.SleepSessionEntity
import com.example.data.SleepSoundEventEntity
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SleepAudioMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isMonitoringRequested = AtomicBoolean(false)
    private var monitorThread: Thread? = null
    @Volatile
    private var sessionInitialized: Boolean = false
    @Volatile
    private var startedAtMillis: Long = 0L
    @Volatile
    private var activeSessionId: Long = 0L
    private var lastCheckpointedEventIndex: Int = 0
    private var wakeLock: PowerManager.WakeLock? = null

    private val detectedEvents = mutableListOf<DetectedSleepSound>()
    private var analyzer = SleepSoundAnalyzer(DEFAULT_SAMPLE_RATE)

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_AUDIT -> {
                stopAuditingAndSave(statusNote = "")
                return START_NOT_STICKY
            }

            ACTION_START_AUDIT, null -> {
                if (isMonitoringRequested.get()) return START_STICKY

                val hasMicPermission = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                if (!hasMicPermission) {
                    SleepAuditStateBus.update(
                        ActiveSleepAuditState(
                            isMonitoring = false,
                            startedAtMillis = System.currentTimeMillis(),
                            elapsedSeconds = 0L,
                            currentDb = 30f,
                            noiseFloorDb = 30f,
                            recentDbSamples = emptyList(),
                            quietPercent = 100,
                            snoreCount = 0,
                            recentEvents = emptyList(),
                            permissionError = true
                        )
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                val waitingInitially = SleepInductorStateBus.state.value.isPlaying
                val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                }
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    buildNotification(
                        eventCount = 0,
                        waitingForInductor = waitingInitially,
                        inductorRemainingSec = SleepInductorStateBus.state.value.remainingSeconds
                    ),
                    fgType
                )
                acquireWakeLock()
                startCoordinatedMonitorLoop()
            }
        }
        return START_STICKY
    }

    private fun openSupportedAudioRecord(): Pair<AudioRecord, Int>? {
        val sampleRates = intArrayOf(16000, 44100, 8000)
        val audioSources = intArrayOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION
        )

        for (source in audioSources) {
            for (rate in sampleRates) {
                val minBufBytes = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBufBytes <= 0) continue

                val candidate = runCatching {
                    AudioRecord(
                        source,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBufBytes.coerceAtLeast(FRAME_SAMPLES * 2) * 2
                    )
                }.getOrNull()

                if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                    return candidate to rate
                }
                runCatching { candidate?.release() }
            }
        }
        return null
    }

    private fun startCoordinatedMonitorLoop() {
        isMonitoringRequested.set(true)
        sessionInitialized = false
        startedAtMillis = 0L
        activeSessionId = 0L
        lastCheckpointedEventIndex = 0
        detectedEvents.clear()

        monitorThread = Thread {
            val frame = ShortArray(FRAME_SAMPLES)
            val dbHistory = ArrayDeque<Float>(40)
            val clipsDir = SleepClipStorage.clipsDir(applicationContext)

            var snoreCount = 0
            var coughCount = 0
            var speechCount = 0
            var adverseCount = 0
            var savedClipCount = 0

            var lastUiPublishMs = 0L
            var lastNotifUpdateMs = 0L
            var lastCheckpointSec = 0L
            var lastBatteryCheckSec = -30L
            var batteryInfo = readBatteryStatus()

            while (isMonitoringRequested.get() && !Thread.currentThread().isInterrupted) {
                // 1. Wait cleanly while Sleep Inductor audio is playing — zero mic interference!
                var waitedForInductor = false
                while (isMonitoringRequested.get() &&
                    !Thread.currentThread().isInterrupted &&
                    SleepInductorStateBus.state.value.isPlaying
                ) {
                    waitedForInductor = true
                    val indState = SleepInductorStateBus.state.value
                    val now = System.currentTimeMillis()
                    if (now - lastUiPublishMs >= 450L) {
                        lastUiPublishMs = now
                        batteryInfo = readBatteryStatus()
                        val elapsedSec = if (sessionInitialized && startedAtMillis > 0L) {
                            ((now - startedAtMillis) / 1000L).coerceAtLeast(0L)
                        } else {
                            0L
                        }
                        val quietPct = computeQuietPercent()
                        val recentList = synchronized(detectedEvents) {
                            detectedEvents.takeLast(12).reversed()
                        }
                        SleepAuditStateBus.update(
                            ActiveSleepAuditState(
                                isMonitoring = true,
                                startedAtMillis = if (startedAtMillis > 0L) startedAtMillis else now,
                                elapsedSeconds = elapsedSec,
                                currentDb = analyzer.currentNoiseFloorDb(),
                                noiseFloorDb = analyzer.currentNoiseFloorDb(),
                                recentDbSamples = dbHistory.toList(),
                                quietPercent = quietPct,
                                snoreCount = snoreCount,
                                coughCount = coughCount,
                                speechCount = speechCount,
                                adverseCount = adverseCount,
                                recentEvents = recentList,
                                batteryPercent = batteryInfo.first,
                                isCharging = batteryInfo.second,
                                isWaitingForInductor = true,
                                inductorSound = indState.sound,
                                inductorRemainingSeconds = indState.remainingSeconds
                            )
                        )
                    }
                    if (now - lastNotifUpdateMs >= 10_000L) {
                        lastNotifUpdateMs = now
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(
                            NOTIFICATION_ID,
                            buildNotification(
                                eventCount = snoreCount + coughCount + speechCount + adverseCount,
                                waitingForInductor = true,
                                inductorRemainingSec = indState.remainingSeconds
                            )
                        )
                    }
                    try {
                        Thread.sleep(350L)
                    } catch (_: InterruptedException) {
                        break
                    }
                }

                if (!isMonitoringRequested.get() || Thread.currentThread().isInterrupted) {
                    break
                }

                // Allow 1.5s room/speaker acoustic decay after inductor stops before opening mic
                if (waitedForInductor) {
                    var settledMs = 0L
                    while (settledMs < 1500L &&
                        isMonitoringRequested.get() &&
                        !Thread.currentThread().isInterrupted &&
                        !SleepInductorStateBus.state.value.isPlaying
                    ) {
                        try {
                            Thread.sleep(250L)
                        } catch (_: InterruptedException) {
                            break
                        }
                        settledMs += 250L
                    }
                    if (SleepInductorStateBus.state.value.isPlaying) {
                        continue
                    }
                }

                if (!isMonitoringRequested.get() || Thread.currentThread().isInterrupted) {
                    break
                }

                // 2. Open microphone only now that Sleep Inductor is silent
                val opened = openSupportedAudioRecord()
                if (opened == null) {
                    isMonitoringRequested.set(false)
                    SleepAuditStateBus.update(
                        ActiveSleepAuditState(
                            isMonitoring = false,
                            startedAtMillis = System.currentTimeMillis(),
                            elapsedSeconds = 0L,
                            currentDb = 30f,
                            noiseFloorDb = 30f,
                            recentDbSamples = emptyList(),
                            quietPercent = 100,
                            snoreCount = 0,
                            recentEvents = emptyList(),
                            hardwareError = true
                        )
                    )
                    break
                }

                val audioRecord = opened.first
                val actualSampleRate = opened.second
                if (!sessionInitialized) {
                    analyzer = SleepSoundAnalyzer(actualSampleRate)
                    startedAtMillis = System.currentTimeMillis()
                    sessionInitialized = true
                    lastCheckpointSec = 0L
                    lastBatteryCheckSec = -30L

                    // Create immediate initial DB session once real monitoring starts
                    serviceScope.launch {
                        val app = application as AlvoradaApplication
                        activeSessionId = app.container.alarmRepository.createSleepAuditSession(
                            SleepSessionEntity(
                                startedAtMillis = startedAtMillis,
                                endedAtMillis = startedAtMillis,
                                durationSeconds = 1L,
                                qualityScore = 100,
                                qualityLabel = "Em andamento",
                                quietPercent = 100,
                                snoreCount = 0,
                                movementCount = 0,
                                noiseCount = 0,
                                avgNoiseFloorDb = 34f,
                                statusNote = "Sessão em andamento"
                            )
                        )
                    }
                } else {
                    analyzer.resetTransientBurstState()
                }

                val startedOk = runCatching {
                    audioRecord.startRecording()
                    true
                }.getOrDefault(false)

                while (startedOk &&
                    isMonitoringRequested.get() &&
                    !Thread.currentThread().isInterrupted
                ) {
                    // If user starts Sleep Inductor while monitoring, pause & release mic immediately
                    if (SleepInductorStateBus.state.value.isPlaying) {
                        analyzer.resetTransientBurstState()
                        break
                    }

                    val read = runCatching {
                        audioRecord.read(frame, 0, FRAME_SAMPLES)
                    }.getOrDefault(-1)

                    if (read <= 0) continue

                    val now = System.currentTimeMillis()
                    val (analysis, rawEvent) = analyzer.analyzeFrame(frame, read, now)

                    if (dbHistory.size >= 40) dbHistory.removeFirst()
                    dbHistory.addLast(analysis.dbLevel)

                    if (rawEvent != null) {
                        val trimmedPcm = analyzer.consumeLastTrimmedPcm()
                        val clipPath = if (trimmedPcm != null && savedClipCount < MAX_CLIPS_PER_SESSION) {
                            SleepClipStorage.saveTrimmedNoiseClip(
                                clipsDir = clipsDir,
                                timestampMillis = rawEvent.timestampMillis,
                                category = rawEvent.category,
                                pcm = trimmedPcm,
                                sampleRate = actualSampleRate
                            ).also { saved ->
                                if (saved.isNotEmpty()) savedClipCount++
                            }
                        } else {
                            ""
                        }

                        val storedEvent = rawEvent.copy(audioClipPath = clipPath)
                        synchronized(detectedEvents) {
                            detectedEvents.add(storedEvent)
                        }
                        when (storedEvent.category) {
                            SleepSoundCategory.RONCO -> snoreCount++
                            SleepSoundCategory.TOSSE -> coughCount++
                            SleepSoundCategory.FALA -> speechCount++
                            SleepSoundCategory.ADVERSO -> adverseCount++
                        }
                    }

                    val elapsedSec = ((now - startedAtMillis) / 1000L).coerceAtLeast(0L)

                    // Check battery every 30s; silently save & stop mic below 15% unplugged
                    if (elapsedSec - lastBatteryCheckSec >= 30L) {
                        lastBatteryCheckSec = elapsedSec
                        batteryInfo = readBatteryStatus()
                        if (!batteryInfo.second && batteryInfo.first <= LOW_BATTERY_CUTOFF_PERCENT) {
                            val note = "Pausada silenciosamente com ${batteryInfo.first}% de bateria para garantir o despertador."
                            serviceScope.launch {
                                persistSessionSnapshot(
                                    endedAtMillis = now,
                                    statusNote = note,
                                    finalize = true
                                )
                            }
                            isMonitoringRequested.set(false)
                            SleepAuditStateBus.update(null)
                            break
                        }
                    }

                    // Periodic 60s SQLite checkpoint
                    if (elapsedSec - lastCheckpointSec >= 60L && activeSessionId > 0L) {
                        lastCheckpointSec = elapsedSec
                        serviceScope.launch {
                            persistSessionSnapshot(
                                endedAtMillis = now,
                                statusNote = "",
                                finalize = false
                            )
                        }
                    }

                    if (now - lastUiPublishMs >= 200L) {
                        lastUiPublishMs = now
                        val quietPct = computeQuietPercent()
                        val recentList = synchronized(detectedEvents) {
                            detectedEvents.takeLast(12).reversed()
                        }

                        SleepAuditStateBus.update(
                            ActiveSleepAuditState(
                                isMonitoring = true,
                                startedAtMillis = startedAtMillis,
                                elapsedSeconds = elapsedSec,
                                currentDb = analysis.dbLevel,
                                noiseFloorDb = analyzer.currentNoiseFloorDb(),
                                recentDbSamples = dbHistory.toList(),
                                quietPercent = quietPct,
                                snoreCount = snoreCount,
                                coughCount = coughCount,
                                speechCount = speechCount,
                                adverseCount = adverseCount,
                                recentEvents = recentList,
                                batteryPercent = batteryInfo.first,
                                isCharging = batteryInfo.second,
                                isWaitingForInductor = false
                            )
                        )

                        if (now - lastNotifUpdateMs >= 15_000L) {
                            lastNotifUpdateMs = now
                            val totalEvents = snoreCount + coughCount + speechCount + adverseCount
                            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                            nm.notify(
                                NOTIFICATION_ID,
                                buildNotification(
                                    eventCount = totalEvents,
                                    waitingForInductor = false,
                                    inductorRemainingSec = 0L
                                )
                            )
                        }
                    }
                }

                runCatching {
                    audioRecord.stop()
                    audioRecord.release()
                }
            }

            if (!isMonitoringRequested.get()) {
                releaseWakeLock()
                ServiceCompat.stopForeground(this@SleepAudioMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }.apply {
            name = "AlvoradaSleepAudioThread"
            isDaemon = true
            start()
        }
    }

    private fun computeQuietPercent(): Int {
        return if (analyzer.totalFrames > 0L) {
            ((analyzer.quietFrames * 100f) / analyzer.totalFrames).toInt().coerceIn(0, 100)
        } else {
            100
        }
    }

    private fun stopAuditingAndSave(statusNote: String) {
        isMonitoringRequested.set(false)
        monitorThread?.interrupt()
        runCatching { monitorThread?.join(500L) }
        monitorThread = null

        val endedAtMillis = System.currentTimeMillis()
        SleepAuditStateBus.update(null)
        releaseWakeLock()

        serviceScope.launch {
            if (sessionInitialized && startedAtMillis > 0L) {
                persistSessionSnapshot(
                    endedAtMillis = endedAtMillis,
                    statusNote = statusNote,
                    finalize = true
                )
            }
            ServiceCompat.stopForeground(this@SleepAudioMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun persistSessionSnapshot(
        endedAtMillis: Long,
        statusNote: String,
        finalize: Boolean
    ) {
        val durationSec = ((endedAtMillis - startedAtMillis) / 1000L).coerceAtLeast(1L)
        val quietRatio = if (analyzer.totalFrames > 0L) {
            analyzer.quietFrames.toFloat() / analyzer.totalFrames.toFloat()
        } else {
            1f
        }

        val (eventsSnapshot, newEventsSlice) = synchronized(detectedEvents) {
            val all = detectedEvents.toList()
            val slice = if (lastCheckpointedEventIndex < all.size) {
                all.subList(lastCheckpointedEventIndex, all.size).toList()
            } else {
                emptyList()
            }
            lastCheckpointedEventIndex = all.size
            all to slice
        }

        val snoreCount = eventsSnapshot.count { it.category == SleepSoundCategory.RONCO }
        val coughCount = eventsSnapshot.count { it.category == SleepSoundCategory.TOSSE }
        val speechCount = eventsSnapshot.count { it.category == SleepSoundCategory.FALA }
        val adverseCount = eventsSnapshot.count { it.category == SleepSoundCategory.ADVERSO }

        val eval = SleepSoundAnalyzer.evaluateSleepQuality(
            durationSeconds = durationSec,
            quietRatio = quietRatio,
            snoreCount = snoreCount,
            coughCount = coughCount,
            speechCount = speechCount,
            adverseCount = adverseCount
        )

        val app = application as AlvoradaApplication
        val note = if (statusNote.isNotBlank()) {
            statusNote
        } else if (!finalize) {
            "Sessão em andamento"
        } else {
            ""
        }

        val session = SleepSessionEntity(
            id = activeSessionId,
            startedAtMillis = startedAtMillis,
            endedAtMillis = endedAtMillis,
            durationSeconds = durationSec,
            qualityScore = eval.score,
            qualityLabel = eval.label,
            quietPercent = eval.quietPercent,
            snoreCount = snoreCount,
            movementCount = 0,
            noiseCount = coughCount + speechCount + adverseCount,
            avgNoiseFloorDb = analyzer.currentNoiseFloorDb(),
            statusNote = note,
            coughCount = coughCount,
            speechCount = speechCount,
            adverseCount = adverseCount
        )

        val eventEntities = newEventsSlice.map { ev ->
            SleepSoundEventEntity(
                sessionId = activeSessionId,
                categoryName = ev.category.name,
                peakDb = ev.peakDb,
                durationMillis = ev.durationMillis,
                timestampMillis = ev.timestampMillis,
                audioClipPath = ev.audioClipPath
            )
        }

        if (activeSessionId > 0L) {
            app.container.alarmRepository.checkpointSleepAuditSession(session, eventEntities)
        } else {
            activeSessionId = app.container.alarmRepository.recordSleepAuditSession(session, eventEntities)
        }
    }

    private fun readBatteryStatus(): Pair<Int, Boolean> {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Alvorada:SleepAuditLock").apply {
                acquire(10 * 60 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Auditoria Acústica do Sono",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitora apenas ruídos gerados localmente para avaliar a qualidade do sono"
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        eventCount: Int,
        waitingForInductor: Boolean,
        inductorRemainingSec: Long
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            2002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title: String
        val body: String
        if (waitingForInductor) {
            val m = inductorRemainingSec / 60L
            val s = inductorRemainingSec % 60L
            title = "Auditoria aguardando indutor (%02d:%02d)".format(m, s)
            body = "O microfone iniciará automaticamente ao fim do som indutor"
        } else {
            title = "Auditoria do sono ativa (somente ruídos)"
            body = "$eventCount ruído(s) detectado(s) • silêncios descartados"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    override fun onDestroy() {
        isMonitoringRequested.set(false)
        monitorThread?.interrupt()
        releaseWakeLock()
        SleepAuditStateBus.update(null)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val DEFAULT_SAMPLE_RATE = 16000
        private const val FRAME_SAMPLES = 2048
        private const val LOW_BATTERY_CUTOFF_PERCENT = 15
        private const val MAX_CLIPS_PER_SESSION = 40
        const val CHANNEL_ID = "alvorada_sleep_audit_channel"
        const val NOTIFICATION_ID = 808

        const val ACTION_START_AUDIT = "com.example.sleep.ACTION_START_AUDIT"
        const val ACTION_STOP_AUDIT = "com.example.sleep.ACTION_STOP_AUDIT"

        fun start(context: Context) {
            val intent = Intent(context, SleepAudioMonitorService::class.java).apply {
                action = ACTION_START_AUDIT
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, SleepAudioMonitorService::class.java).apply {
                action = ACTION_STOP_AUDIT
            }
            val sent = runCatching {
                context.startService(intent)
                true
            }.getOrDefault(false)
            if (!sent) {
                SleepAuditStateBus.update(null)
            }
        }
    }
}
