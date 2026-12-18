package com.example.sleep

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sqrt

enum class SleepSoundCategory(
    val labelPt: String,
    val shortLabelPt: String,
    val descriptionPt: String
) {
    RONCO(
        labelPt = "Ronco",
        shortLabelPt = "Ronco",
        descriptionPt = "Vibração respiratória grave e ritmada"
    ),
    TOSSE(
        labelPt = "Tosse",
        shortLabelPt = "Tosse",
        descriptionPt = "Explosão vocal curta e repentina"
    ),
    FALA(
        labelPt = "Fala",
        shortLabelPt = "Fala",
        descriptionPt = "Voz humana ou murmúrio noturno"
    ),
    ADVERSO(
        labelPt = "Adverso",
        shortLabelPt = "Adverso",
        descriptionPt = "Porta abrindo, objeto caindo ou impacto"
    );

    companion object {
        fun fromStoredName(name: String): SleepSoundCategory {
            return when (name) {
                "RONCO" -> RONCO
                "TOSSE" -> TOSSE
                "FALA" -> FALA
                "ADVERSO", "MOVIMENTO", "RUIDO_AMBIENTE" -> ADVERSO
                else -> ADVERSO
            }
        }
    }
}

data class FrameAnalysis(
    val dbLevel: Float,
    val zcr: Float,
    val lowBandRatio: Float,
    val midBandRatio: Float,
    val crestFactor: Float,
    val isQuiet: Boolean
)

data class DetectedSleepSound(
    val category: SleepSoundCategory,
    val peakDb: Float,
    val durationMillis: Long,
    val timestampMillis: Long,
    val audioClipPath: String = ""
)

data class SleepQualityEvaluation(
    val score: Int,
    val label: String,
    val quietPercent: Int
)

/**
 * Eco-DSP acoustic analyzer for sleep monitoring.
 * Strictly filters out silence and low-level ambient hum so only generated,
 * meaningful acoustic events (Ronco, Tosse, Fala, Adverso) and their trimmed
 * audio clips are preserved.
 */
class SleepSoundAnalyzer(
    private val sampleRate: Int = 16000
) {
    private var noiseFloorDb: Float = 34f
    private var activeBurstStartMs: Long? = null
    private var burstPeakDb: Float = 0f
    private var burstLowRatioSum: Float = 0f
    private var burstMidRatioSum: Float = 0f
    private var burstZcrSum: Float = 0f
    private var burstMaxCrest: Float = 0f
    private var burstFrameCount: Int = 0
    private var trailingSilentFrames: Int = 0
    private var lastEmittedAtMs: Long = 0L

    private val preRollFrames = ArrayDeque<ShortArray>(PRE_ROLL_FRAME_COUNT + 1)
    private val activeBurstFrames = ArrayList<ShortArray>(32)
    private var pendingTrimmedPcm: ShortArray? = null

    var totalFrames: Long = 0L
        private set
    var quietFrames: Long = 0L
        private set

    fun currentNoiseFloorDb(): Float = noiseFloorDb

    /**
     * Resets partial burst state (e.g., when resuming after Sleep Inductor finishes)
     * without erasing accumulated session totals.
     */
    fun resetTransientBurstState() {
        activeBurstStartMs = null
        burstPeakDb = 0f
        burstLowRatioSum = 0f
        burstMidRatioSum = 0f
        burstZcrSum = 0f
        burstMaxCrest = 0f
        burstFrameCount = 0
        trailingSilentFrames = 0
        preRollFrames.clear()
        activeBurstFrames.clear()
        pendingTrimmedPcm = null
    }

    /**
     * Returns and clears the trimmed PCM clip (containing ONLY the generated noise
     * with brief pre/post padding, zero silent stretches) for the most recently emitted event.
     */
    fun consumeLastTrimmedPcm(): ShortArray? {
        val pcm = pendingTrimmedPcm
        pendingTrimmedPcm = null
        return pcm
    }

    fun analyzeFrame(
        samples: ShortArray,
        count: Int,
        timestampMillis: Long
    ): Pair<FrameAnalysis, DetectedSleepSound?> {
        if (count <= 0) {
            return FrameAnalysis(noiseFloorDb, 0f, 0.5f, 0.3f, 1.0f, true) to null
        }

        // Fast O(N) RMS + peak check first to save battery and discard silent segments immediately
        var sumSquares = 0.0
        var maxAbs = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble() / 32768.0
            sumSquares += s * s
            val absVal = abs(s)
            if (absVal > maxAbs) maxAbs = absVal
        }

        val rms = sqrt(sumSquares / count.toDouble()).coerceAtLeast(1e-6)
        val dbLevel = (90.0 + 20.0 * log10(rms)).toFloat().coerceIn(25f, 95f)
        val crestFactor = (maxAbs / rms).toFloat().coerceIn(1.0f, 12.0f)

        totalFrames++

        // Strict gating above room floor to eliminate unimportant hum / light sheet rustling
        val triggerThreshold = (noiseFloorDb + 12.0f).coerceAtLeast(50.0f)
        val sharpImpulse = crestFactor >= 3.3f && dbLevel >= (noiseFloorDb + 10.5f).coerceAtLeast(48.5f)
        val isSignificantNoise = dbLevel >= triggerThreshold || sharpImpulse

        // Eco-DSP fast exit: during silence or unimportant noise when no burst is open,
        // keep only a tiny 3-frame ring buffer for pre-roll and discard everything else.
        if (!isSignificantNoise && activeBurstStartMs == null) {
            quietFrames++
            noiseFloorDb = (noiseFloorDb * 0.96f + dbLevel * 0.04f).coerceIn(26f, 48f)
            pushPreRoll(samples, count)
            return FrameAnalysis(
                dbLevel = dbLevel,
                zcr = 0f,
                lowBandRatio = 0.5f,
                midBandRatio = 0.3f,
                crestFactor = crestFactor,
                isQuiet = true
            ) to null
        }

        // Spectral & temporal feature extraction for significant acoustic activity
        var zeroCrossings = 0
        var prevSample = samples[0].toInt()
        for (i in 1 until count) {
            val cur = samples[i].toInt()
            if ((cur >= 0 && prevSample < 0) || (cur < 0 && prevSample >= 0)) {
                zeroCrossings++
            }
            prevSample = cur
        }
        val zcr = zeroCrossings.toFloat() / count.toFloat()

        val lowEnergy = goertzelPower(samples, count, 110.0) +
            goertzelPower(samples, count, 175.0) +
            goertzelPower(samples, count, 250.0)
        val midEnergy = goertzelPower(samples, count, 450.0) +
            goertzelPower(samples, count, 750.0) +
            goertzelPower(samples, count, 1150.0)
        val highEnergy = goertzelPower(samples, count, 1700.0) +
            goertzelPower(samples, count, 2400.0) +
            goertzelPower(samples, count, 3300.0)
        val totalSpec = (lowEnergy + midEnergy + highEnergy + 1e-9)

        val lowBandRatio = (lowEnergy / totalSpec).toFloat().coerceIn(0f, 1f)
        val midBandRatio = (midEnergy / totalSpec).toFloat().coerceIn(0f, 1f)

        if (!isSignificantNoise) {
            quietFrames++
            noiseFloorDb = (noiseFloorDb * 0.96f + dbLevel * 0.04f).coerceIn(26f, 48f)
        }

        var emitted: DetectedSleepSound? = null

        if (isSignificantNoise) {
            trailingSilentFrames = 0
            if (activeBurstStartMs == null) {
                activeBurstStartMs = timestampMillis
                burstPeakDb = dbLevel
                burstLowRatioSum = lowBandRatio
                burstMidRatioSum = midBandRatio
                burstZcrSum = zcr
                burstMaxCrest = crestFactor
                burstFrameCount = 1

                activeBurstFrames.clear()
                preRollFrames.forEach { activeBurstFrames.add(it) }
                preRollFrames.clear()
            } else {
                burstPeakDb = maxOf(burstPeakDb, dbLevel)
                burstLowRatioSum += lowBandRatio
                burstMidRatioSum += midBandRatio
                burstZcrSum += zcr
                burstMaxCrest = maxOf(burstMaxCrest, crestFactor)
                burstFrameCount++
            }

            if (activeBurstFrames.size < MAX_BURST_FRAMES) {
                activeBurstFrames.add(samples.copyOf(count))
            }

            val elapsedBurst = timestampMillis - (activeBurstStartMs ?: timestampMillis)
            if (elapsedBurst >= 2600L && timestampMillis - lastEmittedAtMs >= 2000L) {
                emitted = validateAndEmitBurst(timestampMillis, elapsedBurst)
                if (emitted != null) {
                    lastEmittedAtMs = timestampMillis
                }
            }
        } else if (activeBurstStartMs != null) {
            // Brief tail capture (max 2 frames ~256ms) before closing burst so word/cough tails aren't clipped
            trailingSilentFrames++
            if (activeBurstFrames.size < MAX_BURST_FRAMES) {
                activeBurstFrames.add(samples.copyOf(count))
            }
            if (trailingSilentFrames >= 1) {
                val burstDuration = (timestampMillis - activeBurstStartMs!!).coerceAtLeast(140L)
                if (timestampMillis - lastEmittedAtMs >= 1300L) {
                    emitted = validateAndEmitBurst(timestampMillis, burstDuration)
                    if (emitted != null) {
                        lastEmittedAtMs = timestampMillis
                    }
                } else {
                    clearBurstBuffers()
                }
            }
        }

        return FrameAnalysis(
            dbLevel = dbLevel,
            zcr = zcr,
            lowBandRatio = lowBandRatio,
            midBandRatio = midBandRatio,
            crestFactor = crestFactor,
            isQuiet = !isSignificantNoise
        ) to emitted
    }

    private fun pushPreRoll(samples: ShortArray, count: Int) {
        if (preRollFrames.size >= PRE_ROLL_FRAME_COUNT) {
            preRollFrames.removeFirst()
        }
        preRollFrames.addLast(samples.copyOf(count))
    }

    private fun validateAndEmitBurst(
        timestampMillis: Long,
        durationMillis: Long
    ): DetectedSleepSound? {
        val isLoudSingleImpact = burstFrameCount >= 1 &&
            burstPeakDb >= (noiseFloorDb + 17.5f).coerceAtLeast(58f) &&
            burstMaxCrest >= 3.2f
        val isSustainedImportantNoise = burstFrameCount >= 2 &&
            burstPeakDb >= (noiseFloorDb + 13.0f).coerceAtLeast(51f)

        if (!isLoudSingleImpact && !isSustainedImportantNoise) {
            // Discard unimportant noise completely
            clearBurstBuffers()
            return null
        }

        val countDenom = burstFrameCount.coerceAtLeast(1)
        val avgLowRatio = burstLowRatioSum / countDenom
        val avgMidRatio = burstMidRatioSum / countDenom
        val avgZcr = burstZcrSum / countDenom

        val category = classifyAcousticFeatures(
            peakDb = burstPeakDb,
            lowBandRatio = avgLowRatio,
            midBandRatio = avgMidRatio,
            zcr = avgZcr,
            crestFactor = burstMaxCrest,
            durationMillis = durationMillis
        )
        val peak = burstPeakDb

        // Flatten ONLY this trimmed noise burst into a tight PCM buffer
        val totalSamples = activeBurstFrames.sumOf { it.size }
        val trimmedPcm = if (totalSamples > 0) {
            ShortArray(totalSamples).also { out ->
                var offset = 0
                for (chunk in activeBurstFrames) {
                    chunk.copyInto(out, destinationOffset = offset)
                    offset += chunk.size
                }
            }
        } else {
            null
        }
        pendingTrimmedPcm = trimmedPcm

        clearBurstBuffers()

        return DetectedSleepSound(
            category = category,
            peakDb = peak,
            durationMillis = durationMillis,
            timestampMillis = timestampMillis
        )
    }

    private fun clearBurstBuffers() {
        activeBurstStartMs = null
        burstFrameCount = 0
        burstPeakDb = 0f
        burstLowRatioSum = 0f
        burstMidRatioSum = 0f
        burstZcrSum = 0f
        burstMaxCrest = 0f
        trailingSilentFrames = 0
        activeBurstFrames.clear()
    }

    private fun goertzelPower(samples: ShortArray, count: Int, targetFreqHz: Double): Double {
        val k = (0.5 + (count * targetFreqHz) / sampleRate).toInt()
        val omega = (2.0 * PI * k) / count
        val coeff = 2.0 * cos(omega)
        var q0: Double
        var q1 = 0.0
        var q2 = 0.0
        for (i in 0 until count) {
            val normalized = samples[i].toDouble() / 32768.0
            q0 = coeff * q1 - q2 + normalized
            q2 = q1
            q1 = q0
        }
        return (q1 * q1 + q2 * q2 - q1 * q2 * coeff).coerceAtLeast(0.0)
    }

    companion object {
        private const val PRE_ROLL_FRAME_COUNT = 2
        private const val MAX_BURST_FRAMES = 64 // ~8.2s cap at 16 kHz

        fun classifyAcousticFeatures(
            peakDb: Float,
            lowBandRatio: Float,
            midBandRatio: Float = 0.30f,
            zcr: Float,
            crestFactor: Float = 2.4f,
            durationMillis: Long = 800L
        ): SleepSoundCategory {
            val highBandRatio = (1f - lowBandRatio - midBandRatio).coerceIn(0f, 1f)
            return when {
                // Sharp mechanical / sudden external noise: door opening/slamming, object falling, loud clatter
                (crestFactor >= 4.4f && peakDb >= 58f) ||
                    zcr >= 0.28f ||
                    (highBandRatio >= 0.42f && crestFactor >= 3.0f) -> SleepSoundCategory.ADVERSO

                // Snore: sustained low-frequency soft-palate vibration with gentle crest factor & low ZCR
                lowBandRatio >= 0.52f && zcr < 0.16f && crestFactor < 4.0f -> SleepSoundCategory.RONCO

                // Cough: short explosive vocal burst with strong mid-band acoustic punch
                durationMillis <= 1600L && crestFactor >= 3.1f && midBandRatio >= 0.26f && peakDb >= 58f ->
                    SleepSoundCategory.TOSSE

                // Speech / sleep talking: balanced harmonic vocal + consonant energy
                (lowBandRatio + midBandRatio) >= 0.55f && zcr in 0.06f..0.26f ->
                    SleepSoundCategory.FALA

                else -> SleepSoundCategory.ADVERSO
            }
        }

        fun evaluateSleepQuality(
            durationSeconds: Long,
            quietRatio: Float,
            snoreCount: Int = 0,
            coughCount: Int = 0,
            speechCount: Int = 0,
            adverseCount: Int = 0,
            movementCount: Int = 0,
            noiseCount: Int = 0
        ): SleepQualityEvaluation {
            val quietPct = (quietRatio.coerceIn(0f, 1f) * 100f).toInt()
            val hours = (durationSeconds.toFloat() / 3600f).coerceAtLeast(0.25f)
            val totalAdverse = adverseCount + movementCount + noiseCount
            val weightedEventsPerHour = (
                snoreCount * 1.1f +
                    coughCount * 1.4f +
                    speechCount * 1.0f +
                    totalAdverse * 1.5f
                ) / hours

            val quietPenalty = (1f - quietRatio.coerceIn(0f, 1f)) * 45f
            val disturbancePenalty = (weightedEventsPerHour * 2.1f).coerceAtMost(42f)
            val score = (100f - quietPenalty - disturbancePenalty).toInt().coerceIn(15, 100)

            val label = when {
                score >= 85 -> "Sono Reparador"
                score >= 70 -> "Bom Descanso"
                score >= 52 -> "Sono Agitado"
                else -> "Sono Fragmentado"
            }

            return SleepQualityEvaluation(
                score = score,
                label = label,
                quietPercent = quietPct
            )
        }
    }
}
