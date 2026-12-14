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
    private val isRecording = AtomicBoolean(false)
    private var monitorThread: Thread? = null
    private var startedAtMillis: Long = 0L
    private var activeSessionId: Long = 0L
    private var lastCheckpointedEventIndex: Int = 0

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
                if (isRecording.get()) return START_STICKY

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
                            movementCount = 0,
                            noiseCount = 0,
                            recentEvents = emptyList(),
                            permissionError = true
                        )
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                }
                ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(0), fgType)
                startAudioCaptureLoop()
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

    private fun startAudioCaptureLoop() {
        val opened = openSupportedAudioRecord()
        if (opened == null) {
            isRecording.set(false)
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
                    movementCount = 0,
                    noiseCount = 0,
                    recentEvents = emptyList(),
                    hardwareError = true
                )
            )
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val audioRecord = opened.first
        val actualSampleRate = opened.second
        analyzer = SleepSoundAnalyzer(actualSampleRate)

        startedAtMillis = System.currentTimeMillis()
        activeSessionId = 0L
        lastCheckpointedEventIndex = 0
        detectedEvents.clear()
        isRecording.set(true)

        // Create an immediate initial DB session so crash/kill never loses the night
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

        monitorThread = Thread {
            val frame = ShortArray(FRAME_SAMPLES)
            val dbHistory = ArrayDeque<Float>(40)
            var snoreCount = 0
            var movementCount = 0
            var noiseCount = 0
            var lastUiPublishMs = 0L
            var lastNotifUpdateSec = -15L
            var lastCheckpointSec = 0L
            var lastBatteryCheckSec = -30L
            var batteryInfo = readBatteryStatus()

            runCatching { audioRecord.startRecording() }

            while (isRecording.get() && !Thread.currentThread().isInterrupted) {
                val read = runCatching {
                    audioRecord.read(frame, 0, FRAME_SAMPLES)
                }.getOrDefault(-1)

                if (read <= 0) continue

                val now = System.currentTimeMillis()
                val (analysis, event) = analyzer.analyzeFrame(frame, read, now)

                if (dbHistory.size >= 40) dbHistory.removeFirst()
                dbHistory.addLast(analysis.dbLevel)

                if (event != null) {
                    synchronized(detectedEvents) {
                        detectedEvents.add(event)
                    }
                    when (event.category) {
                        SleepSoundCategory.RONCO -> snoreCount++
                        SleepSoundCategory.MOVIMENTO -> movementCount++
                        SleepSoundCategory.RUIDO_AMBIENTE -> noiseCount++
                    }
                }

                val elapsedSec = ((now - startedAtMillis) / 1000L).coerceAtLeast(0L)

                // Check battery every 30s; silently save & stop mic below 15% unplugged (never wake user mid-night!)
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
                        isRecording.set(false)
                        SleepAuditStateBus.update(null)
                        break
                    }
                }

                // Periodic 60s SQLite checkpoint so sudden OS kills never cause flatlines/lost data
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
                    val quietPct = if (analyzer.totalFrames > 0L) {
                        ((analyzer.quietFrames * 100f) / analyzer.totalFrames).toInt().coerceIn(0, 100)
                    } else {
                        100
                    }

                    val recentList = synchronized(detectedEvents) {
                        detectedEvents.takeLast(8).reversed()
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
                            movementCount = movementCount,
                            noiseCount = noiseCount,
                            recentEvents = recentList,
                            batteryPercent = batteryInfo.first,
                            isCharging = batteryInfo.second
                        )
                    )

                    if (elapsedSec - lastNotifUpdateSec >= 15L) {
                        lastNotifUpdateSec = elapsedSec
                        val totalEvents = snoreCount + movementCount + noiseCount
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(NOTIFICATION_ID, buildNotification(totalEvents))
                    }
                }
            }

            runCatching {
                audioRecord.stop()
                audioRecord.release()
            }

            if (!isRecording.get()) {
                ServiceCompat.stopForeground(this@SleepAudioMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }.apply {
            name = "AlvoradaSleepAudioThread"
            isDaemon = true
            start()
        }
    }

    private fun stopAuditingAndSave(statusNote: String) {
        isRecording.set(false)
        monitorThread?.interrupt()
        runCatching { monitorThread?.join(500L) }
        monitorThread = null

        val endedAtMillis = System.currentTimeMillis()
        SleepAuditStateBus.update(null)

        serviceScope.launch {
            if (startedAtMillis > 0L) {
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
        val movementCount = eventsSnapshot.count { it.category == SleepSoundCategory.MOVIMENTO }
        val noiseCount = eventsSnapshot.count { it.category == SleepSoundCategory.RUIDO_AMBIENTE }

        val eval = SleepSoundAnalyzer.evaluateSleepQuality(
            durationSeconds = durationSec,
            quietRatio = quietRatio,
            snoreCount = snoreCount,
            movementCount = movementCount,
            noiseCount = noiseCount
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
            movementCount = movementCount,
            noiseCount = noiseCount,
            avgNoiseFloorDb = analyzer.currentNoiseFloorDb(),
            statusNote = note
        )

        val eventEntities = newEventsSlice.map { ev ->
            SleepSoundEventEntity(
                sessionId = activeSessionId,
                categoryName = ev.category.name,
                peakDb = ev.peakDb,
                durationMillis = ev.durationMillis,
                timestampMillis = ev.timestampMillis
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

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Auditoria Acústica do Sono",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitora sons noturnos localmente para avaliar a qualidade do sono"
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(eventCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            2002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Auditoria do sono ativa (Eco-DSP)")
            .setContentText("Análise local com checkpoint automático • $eventCount evento(s)")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    override fun onDestroy() {
        isRecording.set(false)
        monitorThread?.interrupt()
        SleepAuditStateBus.update(null)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val DEFAULT_SAMPLE_RATE = 16000
        private const val FRAME_SAMPLES = 2048
        private const val LOW_BATTERY_CUTOFF_PERCENT = 15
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
