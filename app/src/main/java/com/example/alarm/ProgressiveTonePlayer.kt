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
    @Volatile
    private var activeAudioTrack: AudioTrack? = null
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
        val track = activeAudioTrack
        activeAudioTrack = null
        track?.let {
            runCatching {
                it.pause()
                it.flush()
                it.stop()
            }
        }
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

    private class BirdVoice(
        private val sampleRate: Int,
        private val baseFreq: Double,
        private val sweepHz: Double,
        private val trillRateHz: Double,
        private val trillDepthHz: Double,
        private val syllableSamples: Int,
        private val gapSamples: Int,
        initialDelaySamples: Int,
        private val activationThreshold: Float,
        private val rng: Random
    ) {
        private var phase = 0.0
        private var delayRemaining = initialDelaySamples
        private var notePos = 0
        private var inGap = false
        private var notesLeftInPhrase = 2 + rng.nextInt(4)
        private var phraseBaseOffset = 0.0
        private var currentSyllableSamples = syllableSamples

        fun nextSample(progress: Float): Double {
            if (progress < activationThreshold) return 0.0

            if (delayRemaining > 0) {
                delayRemaining--
                return 0.0
            }

            if (inGap) {
                notePos++
                if (notePos >= gapSamples) {
                    inGap = false
                    notePos = 0
                    currentSyllableSamples = (syllableSamples * (0.8 + rng.nextDouble() * 0.45)).toInt()
                        .coerceAtLeast(1)
                }
                return 0.0
            }

            val u = notePos.toDouble() / currentSyllableSamples.toDouble()
            // Raised-sine envelope guarantees smooth attack and decay without clicks
            val env = sin(PI * u.coerceIn(0.0, 1.0))
            val smoothEnv = env * env

            // Arched / sweeping bird whistle + natural vibrato trill
            val timeSec = notePos.toDouble() / sampleRate.toDouble()
            val arch = sin(PI * u)
            val instFreq = (baseFreq + phraseBaseOffset + sweepHz * arch +
                trillDepthHz * sin(2.0 * PI * trillRateHz * timeSec)).coerceAtLeast(900.0)

            phase += 2.0 * PI * instFreq / sampleRate.toDouble()
            if (phase > 2.0 * PI) phase -= 2.0 * PI

            // Soft fundamental whistle + gentle 2nd harmonic warmth
            val sample = (sin(phase) * 0.85 + sin(phase * 2.0) * 0.15) * smoothEnv

            notePos++
            if (notePos >= currentSyllableSamples) {
                notePos = 0
                notesLeftInPhrase--
                if (notesLeftInPhrase > 0) {
                    inGap = true
                } else {
                    notesLeftInPhrase = 2 + rng.nextInt(4)
                    phraseBaseOffset = (rng.nextDouble() - 0.5) * 320.0
                    delayRemaining = (sampleRate * (0.22 + rng.nextDouble() * 0.95)).toInt()
                }
            }

            return sample
        }
    }

    private fun startSynthesizedSoundscape(profile: SoundProfile): Boolean {
        val created = createAudioTrackWithFallback() ?: return false
        val audioTrack = created.first
        val sampleRate = created.second
        val bufferSamples = 2048
        activeAudioTrack = audioTrack

        renderThread = Thread {
            val pcm = ShortArray(bufferSamples)
            var sampleIndex = 0L
            var smoothVol = currentVolume
            val rng = Random(42)
            val pentatonic = doubleArrayOf(261.63, 329.63, 392.00, 493.88, 587.33, 659.25)

            // Torrential rain DSP state (3-tap pink filter + rumble + droplet splashes)
            var b0 = 0.0
            var b1 = 0.0
            var b2 = 0.0
            var rainRumble = 0.0
            var dropEnvA = 0.0
            var dropFreqA = 900.0
            var dropPhaseA = 0.0
            var dropEnvB = 0.0
            var dropFreqB = 1350.0
            var dropPhaseB = 0.0

            // Dawn chorus: 7 staggered bird voices singing together
            val birdChorus = listOf(
                BirdVoice(sampleRate, 1920.0, +420.0, 22.0, 95.0, (sampleRate * 0.14).toInt(), (sampleRate * 0.07).toInt(), 0, 0.0f, rng),
                BirdVoice(sampleRate, 2380.0, -360.0, 28.0, 120.0, (sampleRate * 0.11).toInt(), (sampleRate * 0.06).toInt(), (sampleRate * 0.08).toInt(), 0.0f, rng),
                BirdVoice(sampleRate, 2860.0, +580.0, 19.0, 80.0, (sampleRate * 0.16).toInt(), (sampleRate * 0.08).toInt(), (sampleRate * 0.18).toInt(), 0.0f, rng),
                BirdVoice(sampleRate, 3320.0, -480.0, 32.0, 140.0, (sampleRate * 0.09).toInt(), (sampleRate * 0.05).toInt(), (sampleRate * 0.25).toInt(), 0.15f, rng),
                BirdVoice(sampleRate, 2610.0, +340.0, 25.0, 110.0, (sampleRate * 0.13).toInt(), (sampleRate * 0.07).toInt(), (sampleRate * 0.35).toInt(), 0.28f, rng),
                BirdVoice(sampleRate, 3780.0, +520.0, 35.0, 150.0, (sampleRate * 0.10).toInt(), (sampleRate * 0.06).toInt(), (sampleRate * 0.42).toInt(), 0.40f, rng),
                BirdVoice(sampleRate, 2140.0, -290.0, 17.0, 75.0, (sampleRate * 0.18).toInt(), (sampleRate * 0.09).toInt(), (sampleRate * 0.12).toInt(), 0.50f, rng)
            )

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

                        SoundProfile.CHUVA_TORRENCIAL -> {
                            val white = rng.nextDouble() * 2.0 - 1.0
                            b0 = 0.99765 * b0 + white * 0.0990460
                            b1 = 0.96300 * b1 + white * 0.2965164
                            b2 = 0.57000 * b2 + white * 1.0526913
                            val pink = (b0 + b1 + b2 + white * 0.1848) * 0.16
                            rainRumble = rainRumble * 0.985 + white * 0.015

                            // Organic wind & downpour swell
                            val gust = 0.78 + 0.22 * sin(2.0 * PI * t * 0.11 + 0.45 * sin(2.0 * PI * t * 0.037))

                            // Two overlapping droplet channels for dense torrential rain patter
                            if (dropEnvA < 0.01 && rng.nextDouble() < (0.0018 + 0.0016 * progress)) {
                                dropEnvA = 0.55 + rng.nextDouble() * 0.45
                                dropFreqA = 680.0 + rng.nextDouble() * 950.0
                            }
                            if (dropEnvB < 0.01 && rng.nextDouble() < (0.0014 + 0.0015 * progress)) {
                                dropEnvB = 0.45 + rng.nextDouble() * 0.45
                                dropFreqB = 920.0 + rng.nextDouble() * 1100.0
                            }

                            dropPhaseA += 2.0 * PI * dropFreqA / sampleRate.toDouble()
                            dropPhaseB += 2.0 * PI * dropFreqB / sampleRate.toDouble()
                            val dropMix = (sin(dropPhaseA) * 0.55 + white * 0.45) * dropEnvA * 0.26 +
                                (sin(dropPhaseB) * 0.50 + white * 0.50) * dropEnvB * 0.22
                            dropEnvA *= 0.9915
                            dropEnvB *= 0.989

                            val body = (pink * (0.72 + 0.35 * progress) + rainRumble * 1.35) * gust
                            (body + dropMix * (0.65 + 0.35 * progress)).coerceIn(-1.0, 1.0)
                        }

                        SoundProfile.CORO_PASSAROS -> {
                            // Whisper-soft outdoor morning breeze bed
                            val white = rng.nextDouble() * 2.0 - 1.0
                            b0 = 0.995 * b0 + white * 0.005
                            val breeze = b0 * 0.55

                            // Sum all active songbird voices into a rich dawn chorus
                            var chorusSum = 0.0
                            for (voice in birdChorus) {
                                chorusSum += voice.nextSample(progress)
                            }
                            (breeze + chorusSum * 0.28).coerceIn(-1.0, 1.0)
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

            if (activeAudioTrack === audioTrack) {
                activeAudioTrack = null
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
