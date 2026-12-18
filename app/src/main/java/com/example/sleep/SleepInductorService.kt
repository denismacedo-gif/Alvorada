package com.example.sleep

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Plays continuous, high-loudness (clean 44.1 kHz mastered, NO alarm LoudnessEnhancer booster)
 * sleep-induction soundscapes in a 1-hour loop with a gentle 30-second fade-out at completion.
 */
class SleepInductorService : Service() {

    private val isPlaying = AtomicBoolean(false)
    private var renderThread: Thread? = null
    @Volatile
    private var activeTrack: AudioTrack? = null
    @Volatile
    private var selectedSound: SleepInductorSound = SleepInductorSound.CHUVA_FORTE
    @Volatile
    private var targetVolume: Float = 0.80f
    private var wakeLock: PowerManager.WakeLock? = null
    private var focusRequest: AudioFocusRequest? = null
    private val audioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_INDUCTOR -> {
                stopPlaybackAndSelf()
                return START_NOT_STICKY
            }

            ACTION_SET_VOLUME -> {
                val vol = intent.getFloatExtra(EXTRA_VOLUME, targetVolume).coerceIn(0.10f, 1.0f)
                targetVolume = vol
                val current = SleepInductorStateBus.state.value
                SleepInductorStateBus.update(current.copy(volumeFraction = vol))
                return if (isPlaying.get()) START_STICKY else START_NOT_STICKY
            }

            ACTION_START_INDUCTOR, null -> {
                val soundName = intent?.getStringExtra(EXTRA_SOUND)
                val requestedSound = SleepInductorSound.fromName(soundName)
                val vol = intent?.getFloatExtra(EXTRA_VOLUME, SleepInductorStateBus.state.value.volumeFraction)
                    ?: SleepInductorStateBus.state.value.volumeFraction
                targetVolume = vol.coerceIn(0.10f, 1.0f)
                selectedSound = requestedSound

                val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                }
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    buildNotification(requestedSound, SleepInductorState.DEFAULT_DURATION_SECONDS),
                    fgType
                )
                acquireWakeLock()
                startSoundLoop(requestedSound)
            }
        }
        return START_STICKY
    }

    private fun startSoundLoop(sound: SleepInductorSound) {
        stopAudioThreadOnly()
        selectedSound = sound
        isPlaying.set(true)
        requestMediaFocus()

        val created = createAudioTrackWithFallback()
        if (created == null) {
            stopPlaybackAndSelf()
            return
        }

        val audioTrack = created.first
        val sampleRate = created.second
        val bufferSamples = 2048
        activeTrack = audioTrack

        val startedRealtimeMs = SystemClock.elapsedRealtime()
        val durationSec = SleepInductorState.DEFAULT_DURATION_SECONDS

        SleepInductorStateBus.update(
            SleepInductorState(
                isPlaying = true,
                sound = sound,
                elapsedSeconds = 0L,
                durationSeconds = durationSec,
                remainingSeconds = durationSec,
                volumeFraction = targetVolume
            )
        )

        renderThread = Thread {
            val pcm = ShortArray(bufferSamples)
            var sampleIndex = 0L
            var smoothVol = 0.02f
            val rng = Random(1337)

            // DSP filter state
            var whitePrev = 0.0
            var b0 = 0.0
            var b1 = 0.0
            var b2 = 0.0
            var rainRumble = 0.0
            var waveFoam = 0.0
            var dropEnvA = 0.0
            var dropFreqA = 820.0
            var dropPhaseA = 0.0
            var dropEnvB = 0.0
            var dropFreqB = 1180.0
            var dropPhaseB = 0.0

            var lastUiTickMs = 0L
            var lastNotifSec = -20L

            val played = runCatching {
                audioTrack.setVolume(1.0f)
                audioTrack.play()
                true
            }.getOrDefault(false)

            while (played && isPlaying.get() && !Thread.currentThread().isInterrupted) {
                val nowMs = SystemClock.elapsedRealtime()
                val elapsedMs = (nowMs - startedRealtimeMs).coerceAtLeast(0L)
                val elapsedSec = elapsedMs / 1000L
                val remainingSec = (durationSec - elapsedSec).coerceAtLeast(0L)

                if (elapsedSec >= durationSec) {
                    break
                }

                // Gentle 2-second fade-in and gentle 30-second fade-out at end of 1 hour
                val fadeIn = (elapsedMs / 2000.0).coerceIn(0.0, 1.0)
                val fadeOut = if (remainingSec <= 30L) {
                    (remainingSec.toFloat() / 30f).toDouble().coerceIn(0.0, 1.0)
                } else {
                    1.0
                }
                val envGain = targetVolume * fadeIn.toFloat() * fadeOut.toFloat()

                for (i in 0 until bufferSamples) {
                    smoothVol += (envGain - smoothVol) * 0.0008f
                    val t = sampleIndex.toDouble() / sampleRate.toDouble()

                    val sample = when (selectedSound) {
                        SleepInductorSound.RUIDO_BRANCO -> {
                            val w = rng.nextDouble() * 2.0 - 1.0
                            // Smooth gentle top roll-off removes piercing hiss while staying naturally loud
                            val balanced = w * 0.72 + whitePrev * 0.28
                            whitePrev = w
                            softMaster(balanced * 0.92, drive = 1.40)
                        }

                        SleepInductorSound.CHUVA_FORTE -> {
                            val w = rng.nextDouble() * 2.0 - 1.0
                            b0 = 0.99765 * b0 + w * 0.0990460
                            b1 = 0.96300 * b1 + w * 0.2965164
                            b2 = 0.57000 * b2 + w * 1.0526913
                            val pink = (b0 + b1 + b2 + w * 0.1848) * 0.20
                            rainRumble = rainRumble * 0.988 + w * 0.012
                            val gust = 0.84 + 0.16 * sin(2.0 * PI * t * 0.09 + 0.4 * sin(2.0 * PI * t * 0.03))

                            if (dropEnvA < 0.01 && rng.nextDouble() < 0.0022) {
                                dropEnvA = 0.55 + rng.nextDouble() * 0.45
                                dropFreqA = 650.0 + rng.nextDouble() * 900.0
                            }
                            if (dropEnvB < 0.01 && rng.nextDouble() < 0.0018) {
                                dropEnvB = 0.50 + rng.nextDouble() * 0.45
                                dropFreqB = 900.0 + rng.nextDouble() * 1050.0
                            }
                            dropPhaseA += 2.0 * PI * dropFreqA / sampleRate.toDouble()
                            dropPhaseB += 2.0 * PI * dropFreqB / sampleRate.toDouble()
                            val drops = (sin(dropPhaseA) * 0.5 + w * 0.5) * dropEnvA * 0.28 +
                                (sin(dropPhaseB) * 0.5 + w * 0.5) * dropEnvB * 0.24
                            dropEnvA *= 0.992
                            dropEnvB *= 0.990

                            val rainBody = (pink * 0.90 + rainRumble * 1.65) * gust
                            softMaster(rainBody + drops, drive = 1.65)
                        }

                        SleepInductorSound.ONDAS_MAR -> {
                            val w = rng.nextDouble() * 2.0 - 1.0
                            b0 = 0.99765 * b0 + w * 0.0990460
                            b1 = 0.96300 * b1 + w * 0.2965164
                            b2 = 0.57000 * b2 + w * 1.0526913
                            val pink = (b0 + b1 + b2 + w * 0.1848) * 0.18
                            rainRumble = rainRumble * 0.992 + w * 0.008
                            waveFoam = waveFoam * 0.85 + w * 0.15

                            // 0.1 Hz (10s period = 6 breaths/min) vagal breathing ocean swell
                            val cycle = (t % 10.0) / 10.0
                            val waveSwell = 0.28 + 0.72 * (0.5 - 0.5 * kotlin.math.cos(2.0 * PI * cycle))
                            val surfCrest = waveSwell * waveSwell
                            val oceanFloor = rainRumble * 1.9 + pink * 0.45
                            val surfWash = (pink * 0.95 + waveFoam * 0.24) * surfCrest
                            softMaster(oceanFloor * 0.60 + surfWash * 0.95, drive = 1.60)
                        }

                        SleepInductorSound.FREQUENCIA_SONO -> {
                            val w = rng.nextDouble() * 2.0 - 1.0
                            b0 = 0.99765 * b0 + w * 0.0990460
                            b1 = 0.96300 * b1 + w * 0.2965164
                            b2 = 0.57000 * b2 + w * 1.0526913
                            val pinkComfort = (b0 + b1 + b2 + w * 0.1848) * 0.14

                            // 2.0 Hz Delta slow-wave acoustic modulation + 0.1 Hz autonomic swell
                            // Speaker-friendly warm harmonic carrier chord (136.1 Hz, 174 Hz, 204.15 Hz)
                            val deltaWave = 0.68 + 0.32 * sin(2.0 * PI * 2.0 * t)
                            val breathSwell = 0.85 + 0.15 * sin(2.0 * PI * 0.10 * t)
                            val carrier = sin(2.0 * PI * 136.10 * t) * 0.56 +
                                sin(2.0 * PI * 174.00 * t) * 0.32 +
                                sin(2.0 * PI * 204.15 * t) * 0.22 +
                                sin(2.0 * PI * 272.20 * t) * 0.10

                            softMaster(carrier * deltaWave * breathSwell * 0.78 + pinkComfort * 0.55, drive = 1.55)
                        }
                    }

                    val scaled = (sample * smoothVol * Short.MAX_VALUE * 0.92)
                        .coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble())
                    pcm[i] = scaled.toInt().toShort()
                    sampleIndex++
                }

                val written = runCatching {
                    audioTrack.write(pcm, 0, bufferSamples)
                }.getOrDefault(-1)
                if (written < 0) break

                if (nowMs - lastUiTickMs >= 500L) {
                    lastUiTickMs = nowMs
                    SleepInductorStateBus.update(
                        SleepInductorState(
                            isPlaying = true,
                            sound = selectedSound,
                            elapsedSeconds = elapsedSec,
                            durationSeconds = durationSec,
                            remainingSeconds = remainingSec,
                            volumeFraction = targetVolume
                        )
                    )
                    if (elapsedSec - lastNotifSec >= 15L) {
                        lastNotifSec = elapsedSec
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        runCatching { nm?.notify(NOTIFICATION_ID, buildNotification(selectedSound, remainingSec)) }
                    }
                }
            }

            if (activeTrack === audioTrack) {
                activeTrack = null
            }
            runCatching {
                audioTrack.pause()
                audioTrack.flush()
                audioTrack.stop()
                audioTrack.release()
            }

            if (isPlaying.get()) {
                // Completed 1-hour duration naturally
                stopPlaybackAndSelf()
            }
        }.apply {
            name = "AlvoradaSleepInductorThread"
            isDaemon = true
            start()
        }
    }

    private fun stopAudioThreadOnly() {
        isPlaying.set(false)
        val track = activeTrack
        activeTrack = null
        track?.let {
            runCatching {
                it.pause()
                it.flush()
                it.stop()
            }
        }
        renderThread?.interrupt()
        renderThread = null
    }

    private fun stopPlaybackAndSelf() {
        stopAudioThreadOnly()
        abandonMediaFocus()
        releaseWakeLock()
        SleepInductorStateBus.update(
            SleepInductorState(
                isPlaying = false,
                sound = selectedSound,
                elapsedSeconds = 0L,
                durationSeconds = SleepInductorState.DEFAULT_DURATION_SECONDS,
                remainingSeconds = SleepInductorState.DEFAULT_DURATION_SECONDS,
                volumeFraction = targetVolume
            )
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createAudioTrackWithFallback(): Pair<AudioTrack, Int>? {
        val bufferSamples = 2048
        val candidateRates = intArrayOf(44100, 48000, 22050)
        for (rate in candidateRates) {
            val minBufBytes = AudioTrack.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufBytes <= 0) continue

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBufBytes.coerceAtLeast(bufferSamples * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                return track to rate
            }
            runCatching { track?.release() }
        }
        return null
    }

    private fun softMaster(sample: Double, drive: Double): Double {
        val norm = tanh(sample * drive) / tanh(drive)
        return norm.coerceIn(-1.0, 1.0)
    }

    private fun requestMediaFocus() {
        val mgr = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .build()
                focusRequest = req
                mgr.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                mgr.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
        }
    }

    private fun abandonMediaFocus() {
        val mgr = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { mgr.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                mgr.abandonAudioFocus(null)
            }
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Alvorada:SleepInductorLock").apply {
                acquire(65 * 60 * 1000L)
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
                "Indutor de Sono",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Reproduz sons de indução ao sono em loop de 1 hora"
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(sound: SleepInductorSound, remainingSec: Long): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            2005,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, SleepInductorService::class.java).apply {
            action = ACTION_STOP_INDUCTOR
        }
        val stopPending = PendingIntent.getService(
            this,
            2006,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val mins = remainingSec / 60L
        val secs = remainingSec % 60L
        val timerLabel = "%02d:%02d".format(mins, secs)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Indutor de Sono • ${getString(sound.titleRes)}")
            .setContentText("Loop relaxante • $timerLabel restantes de 1h")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, "Parar som", stopPending)
            .build()
    }

    override fun onDestroy() {
        stopAudioThreadOnly()
        abandonMediaFocus()
        releaseWakeLock()
        SleepInductorStateBus.update(
            SleepInductorState(
                isPlaying = false,
                sound = selectedSound,
                elapsedSeconds = 0L,
                durationSeconds = SleepInductorState.DEFAULT_DURATION_SECONDS,
                remainingSeconds = SleepInductorState.DEFAULT_DURATION_SECONDS,
                volumeFraction = targetVolume
            )
        )
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "alvorada_sleep_inductor_channel"
        const val NOTIFICATION_ID = 809

        const val ACTION_START_INDUCTOR = "com.example.sleep.ACTION_START_INDUCTOR"
        const val ACTION_STOP_INDUCTOR = "com.example.sleep.ACTION_STOP_INDUCTOR"
        const val ACTION_SET_VOLUME = "com.example.sleep.ACTION_SET_VOLUME"

        const val EXTRA_SOUND = "extra_sleep_inductor_sound"
        const val EXTRA_VOLUME = "extra_sleep_inductor_volume"

        fun start(context: Context, sound: SleepInductorSound, volumeFraction: Float) {
            val intent = Intent(context, SleepInductorService::class.java).apply {
                action = ACTION_START_INDUCTOR
                putExtra(EXTRA_SOUND, sound.name)
                putExtra(EXTRA_VOLUME, volumeFraction)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun updateVolume(context: Context, volumeFraction: Float) {
            val intent = Intent(context, SleepInductorService::class.java).apply {
                action = ACTION_SET_VOLUME
                putExtra(EXTRA_VOLUME, volumeFraction)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, SleepInductorService::class.java).apply {
                action = ACTION_STOP_INDUCTOR
            }
            val sent = runCatching {
                context.startService(intent)
                true
            }.getOrDefault(false)
            if (!sent) {
                val cur = SleepInductorStateBus.state.value
                SleepInductorStateBus.update(cur.copy(isPlaying = false, elapsedSeconds = 0L, remainingSeconds = SleepInductorState.DEFAULT_DURATION_SECONDS))
            }
        }
    }
}
