package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import com.example.data.SoundProfile
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class ProgressiveTonePlayer(private val context: Context) {
    @Volatile
    private var currentVolume: Float = 0.04f

    @Volatile
    private var currentProgress: Float = 0f

    private val isPlaying = AtomicBoolean(false)
    private var renderThread: Thread? = null
    private var mediaPlayer: MediaPlayer? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null

    fun start(profile: SoundProfile, initialVolume: Float = 0.04f) {
        stop()
        currentVolume = initialVolume.coerceIn(0.01f, 1f)
        currentProgress = 0f
        isPlaying.set(true)
        requestAlarmAudioFocus()

        if (profile == SoundProfile.SOM_SISTEMA) {
            val startedSystem = startSystemRingtone()
            if (startedSystem) return
        }

        if (!startSynthesizedSoundscape(profile)) {
            startSystemRingtone()
        }
    }

    fun updateProgress(volumeFraction: Float, progress: Float) {
        currentVolume = volumeFraction.coerceIn(0.01f, 1f)
        currentProgress = progress.coerceIn(0f, 1f)
        mediaPlayer?.let { player ->
            runCatching {
                player.setVolume(currentVolume, currentVolume)
            }
        }
    }

    fun stop() {
        isPlaying.set(false)
        renderThread?.interrupt()
        renderThread = null
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        mediaPlayer = null
        abandonAlarmAudioFocus()
    }

    private fun requestAlarmAudioFocus() {
        val mgr = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                focusRequest = req
                mgr.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                mgr.requestAudioFocus(
                    null,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        }
    }

    private fun abandonAlarmAudioFocus() {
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

    private fun startSystemRingtone(): Boolean {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return false

        return runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                prepare()
                setVolume(currentVolume, currentVolume)
                start()
            }
            mediaPlayer = player
            true
        }.getOrDefault(false)
    }

    private fun createAudioTrackWithFallback(): Pair<AudioTrack, Int>? {
        val bufferSamples = 2048
        val candidateRates = intArrayOf(22050, 44100, 48000)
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
                            .setUsage(AudioAttributes.USAGE_ALARM)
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

    private fun startSynthesizedSoundscape(profile: SoundProfile): Boolean {
        val created = createAudioTrackWithFallback() ?: return false
        val audioTrack = created.first
        val sampleRate = created.second
        val bufferSamples = 2048

        renderThread = Thread {
            val pcm = ShortArray(bufferSamples)
            var sampleIndex = 0L
            var smoothVol = currentVolume
            var pinkState = 0.0
            val rng = Random(42)
            val pentatonic = doubleArrayOf(261.63, 329.63, 392.00, 493.88, 587.33, 659.25)

            val played = runCatching {
                audioTrack.play()
                true
            }.getOrDefault(false)

            while (played && isPlaying.get() && !Thread.currentThread().isInterrupted) {
                val targetVol = currentVolume
                val progress = currentProgress

                for (i in 0 until bufferSamples) {
                    smoothVol += (targetVol - smoothVol) * 0.0005f
                    val t = sampleIndex.toDouble() / sampleRate.toDouble()

                    val sampleValue = when (profile) {
                        SoundProfile.AMANHECER_HARMONICO, SoundProfile.SOM_SISTEMA -> {
                            val cyclePos = t % 6.0
                            val noteIdx = ((t / 1.5).toInt()) % pentatonic.size
                            val freq = pentatonic[noteIdx]
                            val noteTime = t % 1.5
                            val env = (1.0 - exp(-noteTime * 8.0)) * exp(-noteTime * 1.4)
                            val shimmer = sin(2.0 * PI * freq * t) * 0.55 +
                                sin(2.0 * PI * (freq * 2.0) * t) * (0.15 + 0.15 * progress)
                            val pad = sin(2.0 * PI * 130.81 * t) * 0.25 +
                                sin(2.0 * PI * 196.00 * t) * 0.20 +
                                sin(2.0 * PI * 246.94 * t) * 0.12
                            val breath = 0.65 + 0.35 * sin(2.0 * PI * (cyclePos / 6.0))
                            (shimmer * env * 0.65 + pad * breath * 0.35)
                        }

                        SoundProfile.BRISA_MATINAL -> {
                            val white = rng.nextDouble() * 2.0 - 1.0
                            pinkState = pinkState * 0.96 + white * 0.04
                            val swell = 0.45 + 0.55 * (0.5 + 0.5 * sin(2.0 * PI * t * 0.14))
                            val dropCycle = t % 2.4
                            val dropFreq = if (((t / 2.4).toInt()) % 2 == 0) 587.33 else 783.99
                            val dropEnv = (1.0 - exp(-dropCycle * 14.0)) * exp(-dropCycle * 2.2)
                            val chime = sin(2.0 * PI * dropFreq * t) * dropEnv * (0.3 + 0.4 * progress)
                            (pinkState * swell * 1.6 + chime)
                        }

                        SoundProfile.SINO_TIBETANO -> {
                            val strikeCycle = t % 4.5
                            val strikeEnv = (1.0 - exp(-strikeCycle * 6.0)) * exp(-strikeCycle * 0.65)
                            val fundamental = sin(2.0 * PI * 220.0 * t) * 0.55
                            val beat = sin(2.0 * PI * 221.2 * t) * 0.25
                            val overtone = sin(2.0 * PI * 440.0 * t) * (0.12 + 0.18 * progress)
                            val highHarmonic = sin(2.0 * PI * 659.25 * t) * (0.05 + 0.12 * progress)
                            (fundamental + beat + overtone + highHarmonic) * strikeEnv
                        }
                    }

                    val scaled = (sampleValue * smoothVol * Short.MAX_VALUE * 0.85)
                        .coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble())
                    pcm[i] = scaled.toInt().toShort()
                    sampleIndex++
                }

                val written = runCatching {
                    audioTrack.write(pcm, 0, bufferSamples)
                }.getOrDefault(-1)
                if (written < 0) break
            }

            runCatching {
                audioTrack.pause()
                audioTrack.flush()
                audioTrack.stop()
                audioTrack.release()
            }
        }.apply {
            name = "AlvoradaToneThread"
            isDaemon = true
            start()
        }
        return true
    }
}
