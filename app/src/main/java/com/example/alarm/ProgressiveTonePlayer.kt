package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import com.example.data.SoundProfile
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

class ProgressiveTonePlayer(private val context: Context) {
    @Volatile
    private var currentVolume: Float = 0.04f

    @Volatile
    private var currentProgress: Float = 0f

    @Volatile
    private var boosterEnabled: Boolean = false

    @Volatile
    private var boosterAttached: Boolean = false

    private val isPlaying = AtomicBoolean(false)
    private var renderThread: Thread? = null
    @Volatile
    private var activeAudioTrack: AudioTrack? = null
    private var mediaPlayer: MediaPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null

    fun isBoosterActive(): Boolean = boosterEnabled && boosterAttached

    fun start(
        profile: SoundProfile,
        initialVolume: Float = 0.04f,
        enableAlarmBooster: Boolean = false
    ) {
        stop()
        currentVolume = initialVolume.coerceIn(0.01f, 1f)
        currentProgress = 0f
        boosterEnabled = enableAlarmBooster
        boosterAttached = false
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
        updateBoosterGain(currentVolume)
    }

    fun stop() {
        isPlaying.set(false)
        boosterEnabled = false
        boosterAttached = false
        releaseBooster()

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

    private fun attachBooster(audioSessionId: Int) {
        if (!boosterEnabled || audioSessionId == AudioManager.ERROR) return
        releaseBooster()
        runCatching {
            val enhancer = LoudnessEnhancer(audioSessionId)
            enhancer.enabled = true
            loudnessEnhancer = enhancer
            boosterAttached = true
            updateBoosterGain(currentVolume)
        }.onFailure {
            boosterAttached = false
        }
    }

    private fun updateBoosterGain(volumeFraction: Float) {
        val enhancer = loudnessEnhancer ?: return
        if (!boosterEnabled) return
        runCatching {
            // Keep whispered start gentle; ramp system gain cleanly up to +950 mB (+9.5 dB) toward 100%
            val boostRatio = ((volumeFraction - 0.25f) / 0.75f).coerceIn(0f, 1f)
            val targetGainMb = (boostRatio * MAX_ALARM_BOOST_MB).toInt()
            enhancer.setTargetGain(targetGainMb)
            enhancer.enabled = targetGainMb > 0
        }
    }

    private fun releaseBooster() {
        val enhancer = loudnessEnhancer
        loudnessEnhancer = null
        boosterAttached = false
        enhancer?.let {
            runCatching {
                it.enabled = false
                it.release()
            }
        }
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
                attachBooster(audioSessionId)
                start()
            }
            mediaPlayer = player
            true
        }.getOrDefault(false)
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
            val env = sin(PI * u.coerceIn(0.0, 1.0))
            val smoothEnv = env * env

            val timeSec = notePos.toDouble() / sampleRate.toDouble()
            val arch = sin(PI * u)
            val instFreq = (baseFreq + phraseBaseOffset + sweepHz * arch +
                trillDepthHz * sin(2.0 * PI * trillRateHz * timeSec)).coerceAtLeast(900.0)

            phase += 2.0 * PI * instFreq / sampleRate.toDouble()
            if (phase > 2.0 * PI) phase -= 2.0 * PI

            val sample = (sin(phase) * 0.82 + sin(phase * 2.0) * 0.18) * smoothEnv

            notePos++
            if (notePos >= currentSyllableSamples) {
                notePos = 0
                notesLeftInPhrase--
                if (notesLeftInPhrase > 0) {
                    inGap = true
                } else {
                    notesLeftInPhrase = 2 + rng.nextInt(4)
                    phraseBaseOffset = (rng.nextDouble() - 0.5) * 320.0
                    delayRemaining = (sampleRate * (0.18 + rng.nextDouble() * 0.72)).toInt()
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
        attachBooster(audioTrack.audioSessionId)

        renderThread = Thread {
            val pcm = ShortArray(bufferSamples)
            var sampleIndex = 0L
            var smoothVol = currentVolume
            val rng = Random(42)

            // McFarlane et al. (2020) ~108 BPM melodic contour anchored around 500 Hz
            val melodyNotes = doubleArrayOf(
                440.00, 493.88, 554.37, 659.25,
                880.00, 659.25, 554.37, 523.25
            )
            val melodyStepSec = 60.0 / 216.0 // 108 BPM eighth-note drive (~0.278s)

            // Dawn chorus in ear-canal peak resonance band (1.9 - 3.8 kHz)
            val birdChorus = listOf(
                BirdVoice(sampleRate, 1950.0, +420.0, 22.0, 95.0, (sampleRate * 0.14).toInt(), (sampleRate * 0.06).toInt(), 0, 0.0f, rng),
                BirdVoice(sampleRate, 2400.0, -350.0, 28.0, 120.0, (sampleRate * 0.11).toInt(), (sampleRate * 0.05).toInt(), (sampleRate * 0.07).toInt(), 0.0f, rng),
                BirdVoice(sampleRate, 2880.0, +560.0, 19.0, 80.0, (sampleRate * 0.15).toInt(), (sampleRate * 0.07).toInt(), (sampleRate * 0.14).toInt(), 0.0f, rng),
                BirdVoice(sampleRate, 3340.0, -460.0, 32.0, 135.0, (sampleRate * 0.09).toInt(), (sampleRate * 0.05).toInt(), (sampleRate * 0.22).toInt(), 0.0f, rng),
                BirdVoice(sampleRate, 2630.0, +340.0, 25.0, 110.0, (sampleRate * 0.13).toInt(), (sampleRate * 0.06).toInt(), (sampleRate * 0.30).toInt(), 0.15f, rng),
                BirdVoice(sampleRate, 3760.0, +500.0, 34.0, 145.0, (sampleRate * 0.10).toInt(), (sampleRate * 0.05).toInt(), (sampleRate * 0.18).toInt(), 0.25f, rng),
                BirdVoice(sampleRate, 2180.0, -290.0, 18.0, 75.0, (sampleRate * 0.17).toInt(), (sampleRate * 0.08).toInt(), (sampleRate * 0.10).toInt(), 0.35f, rng)
            )

            val played = runCatching {
                audioTrack.setVolume(1.0f)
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
                        // Bruck et al. (Journal of Sleep Research): 520 Hz odd-harmonic T-3 pulse
                        // Proven lowest Auditory Arousal Threshold (AAT) during deep slow-wave sleep
                        SoundProfile.PULSO_CIENTIFICO_520HZ -> {
                            val cycleT = t % 2.4
                            val pulseEnv = when {
                                cycleT < 0.38 -> raisedPulseEnvelope(cycleT / 0.38)
                                cycleT in 0.50..0.88 -> raisedPulseEnvelope((cycleT - 0.50) / 0.38)
                                cycleT in 1.00..1.38 -> raisedPulseEnvelope((cycleT - 1.00) / 0.38)
                                else -> 0.0
                            }
                            val h1 = sin(2.0 * PI * 520.0 * t) * 0.72
                            val h3 = sin(2.0 * PI * 1560.0 * t) * (0.28 + 0.12 * progress)
                            val h5 = sin(2.0 * PI * 2600.0 * t) * (0.12 + 0.10 * progress)
                            val subWarmth = sin(2.0 * PI * 260.0 * t) * 0.20
                            val raw = (h1 + h3 + h5 + subWarmth) * pulseEnv
                            softMaster(raw, drive = 1.95)
                        }

                        // McFarlane et al. (2020 PLOS ONE): Rhythmic melodic contour around 500 Hz
                        // Proven to reduce post-wake sleep inertia / grogginess
                        SoundProfile.MELODIA_ANTI_INERCIA, SoundProfile.SOM_SISTEMA -> {
                            val notePos = t / melodyStepSec
                            val idx = notePos.toInt() % melodyNotes.size
                            val noteT = (notePos - notePos.toInt()) * melodyStepSec
                            val freq = melodyNotes[idx]

                            val attack = (1.0 - exp(-noteT * 52.0))
                            val decay = exp(-noteT * 4.4)
                            val env = attack * decay

                            val tone = sin(2.0 * PI * freq * t) * 0.65 +
                                sin(2.0 * PI * (freq * 2.0) * t) * (0.24 + 0.14 * progress) +
                                sin(2.0 * PI * (freq * 3.0) * t) * 0.10

                            // Warm rhythmic anchor chord pulsing in 4/4 beat
                            val beatPhase = (t % (melodyStepSec * 2.0)) / (melodyStepSec * 2.0)
                            val chordPulse = 0.45 + 0.55 * exp(-beatPhase * 3.0)
                            val warmBed = (sin(2.0 * PI * 220.0 * t) * 0.30 +
                                sin(2.0 * PI * 329.63 * t) * 0.24 +
                                sin(2.0 * PI * 440.0 * t) * 0.20) * chordPulse

                            softMaster(tone * env * 0.85 + warmBed * 0.45, drive = 1.80)
                        }

                        // Dual-band Circadian Awakening: 2-3.8 kHz bird chorus + 520 Hz harmonic pulse bed
                        SoundProfile.CORO_DESPERTAR_CIRCADIANO -> {
                            var chorusSum = 0.0
                            for (voice in birdChorus) {
                                chorusSum += voice.nextSample(progress)
                            }
                            val pulseCycle = t % 2.0
                            val bedEnv = if (pulseCycle < 0.85) raisedPulseEnvelope(pulseCycle / 0.85) else 0.15
                            val lowAatBed = (sin(2.0 * PI * 520.0 * t) * 0.52 +
                                sin(2.0 * PI * 780.0 * t) * 0.24 +
                                sin(2.0 * PI * 1040.0 * t) * 0.18) * bedEnv

                            softMaster(chorusSum * 0.45 + lowAatBed * 0.58, drive = 1.75)
                        }
                    }

                    val scaled = (sampleValue * smoothVol * Short.MAX_VALUE * 0.94)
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

    private fun raisedPulseEnvelope(u: Double): Double {
        val edge = 0.10
        return when {
            u < 0.0 || u > 1.0 -> 0.0
            u < edge -> 0.5 - 0.5 * kotlin.math.cos(PI * u / edge)
            u > 1.0 - edge -> 0.5 - 0.5 * kotlin.math.cos(PI * (1.0 - u) / edge)
            else -> 1.0
        }
    }

    private fun softMaster(sample: Double, drive: Double): Double {
        val norm = tanh(sample * drive) / tanh(drive)
        return norm.coerceIn(-1.0, 1.0)
    }

    companion object {
        private const val MAX_ALARM_BOOST_MB = 950
    }
}
