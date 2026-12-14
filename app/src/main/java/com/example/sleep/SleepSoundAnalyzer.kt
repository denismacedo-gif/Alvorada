package com.example.sleep

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sqrt

enum class SleepSoundCategory(val labelPt: String) {
    RONCO("Ronco / Respiração"),
    MOVIMENTO("Movimento na cama"),
    RUIDO_AMBIENTE("Ruído / Fala")
}

data class FrameAnalysis(
    val dbLevel: Float,
    val zcr: Float,
    val lowBandRatio: Float,
    val isQuiet: Boolean
)

data class DetectedSleepSound(
    val category: SleepSoundCategory,
    val peakDb: Float,
    val durationMillis: Long,
    val timestampMillis: Long
)

data class SleepQualityEvaluation(
    val score: Int,
    val label: String,
    val quietPercent: Int
)

class SleepSoundAnalyzer(
    private val sampleRate: Int = 16000
) {
    private var noiseFloorDb: Float = 34f
    private var activeBurstStartMs: Long? = null
    private var burstPeakDb: Float = 0f
    private var burstLowRatioSum: Float = 0f
    private var burstZcrSum: Float = 0f
    private var burstFrameCount: Int = 0
    private var lastEmittedAtMs: Long = 0L

    var totalFrames: Long = 0L
        private set
    var quietFrames: Long = 0L
        private set

    fun currentNoiseFloorDb(): Float = noiseFloorDb

    fun analyzeFrame(samples: ShortArray, count: Int, timestampMillis: Long): Pair<FrameAnalysis, DetectedSleepSound?> {
        if (count <= 0) {
            return FrameAnalysis(noiseFloorDb, 0f, 0.5f, true) to null
        }

        // Fast O(N) RMS energy check first to save battery during quiet sleep
        var sumSquares = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble() / 32768.0
            sumSquares += s * s
        }

        val rms = sqrt(sumSquares / count.toDouble()).coerceAtLeast(1e-6)
        val dbLevel = (90.0 + 20.0 * log10(rms)).toFloat().coerceIn(25f, 95f)

        totalFrames++

        val triggerThreshold = (noiseFloorDb + 9.5f).coerceAtLeast(43f)
        val isActive = dbLevel >= triggerThreshold

        // Eco-DSP: Skip expensive ZCR + Goertzel spectral math during quiet frames
        if (!isActive && activeBurstStartMs == null) {
            quietFrames++
            noiseFloorDb = (noiseFloorDb * 0.96f + dbLevel * 0.04f).coerceIn(26f, 52f)
            return FrameAnalysis(
                dbLevel = dbLevel,
                zcr = 0f,
                lowBandRatio = 0.5f,
                isQuiet = true
            ) to null
        }

        // Only compute ZCR and Goertzel bands when an acoustic event is active or finishing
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

        val lowEnergy = goertzelPower(samples, count, 120.0) +
            goertzelPower(samples, count, 180.0) +
            goertzelPower(samples, count, 260.0)
        val highEnergy = goertzelPower(samples, count, 800.0) +
            goertzelPower(samples, count, 1400.0) +
            goertzelPower(samples, count, 2200.0)
        val lowBandRatio = (lowEnergy / (lowEnergy + highEnergy + 1e-9)).toFloat().coerceIn(0f, 1f)

        if (!isActive) {
            quietFrames++
            noiseFloorDb = (noiseFloorDb * 0.96f + dbLevel * 0.04f).coerceIn(26f, 52f)
        }

        var emitted: DetectedSleepSound? = null

        if (isActive) {
            if (activeBurstStartMs == null) {
                activeBurstStartMs = timestampMillis
                burstPeakDb = dbLevel
                burstLowRatioSum = lowBandRatio
                burstZcrSum = zcr
                burstFrameCount = 1
            } else {
                burstPeakDb = maxOf(burstPeakDb, dbLevel)
                burstLowRatioSum += lowBandRatio
                burstZcrSum += zcr
                burstFrameCount++
            }

            val elapsedBurst = timestampMillis - (activeBurstStartMs ?: timestampMillis)
            if (elapsedBurst >= 2500L && timestampMillis - lastEmittedAtMs >= 2000L) {
                emitted = classifyAndReset(timestampMillis, elapsedBurst)
                lastEmittedAtMs = timestampMillis
            }
        } else if (activeBurstStartMs != null) {
            val burstDuration = (timestampMillis - activeBurstStartMs!!).coerceAtLeast(120L)
            if (burstFrameCount >= 2 && timestampMillis - lastEmittedAtMs >= 1400L) {
                emitted = classifyAndReset(timestampMillis, burstDuration)
                lastEmittedAtMs = timestampMillis
            } else {
                activeBurstStartMs = null
                burstFrameCount = 0
            }
        }

        return FrameAnalysis(
            dbLevel = dbLevel,
            zcr = zcr,
            lowBandRatio = lowBandRatio,
            isQuiet = !isActive
        ) to emitted
    }

    private fun classifyAndReset(timestampMillis: Long, durationMillis: Long): DetectedSleepSound {
        val avgLowRatio = burstLowRatioSum / burstFrameCount.coerceAtLeast(1)
        val avgZcr = burstZcrSum / burstFrameCount.coerceAtLeast(1)
        val category = classifyAcousticFeatures(
            peakDb = burstPeakDb,
            lowBandRatio = avgLowRatio,
            zcr = avgZcr
        )
        val peak = burstPeakDb
        activeBurstStartMs = null
        burstFrameCount = 0
        burstPeakDb = 0f
        burstLowRatioSum = 0f
        burstZcrSum = 0f

        return DetectedSleepSound(
            category = category,
            peakDb = peak,
            durationMillis = durationMillis,
            timestampMillis = timestampMillis
        )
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
        fun classifyAcousticFeatures(
            peakDb: Float,
            lowBandRatio: Float,
            zcr: Float
        ): SleepSoundCategory {
            return when {
                lowBandRatio >= 0.56f && zcr < 0.16f && peakDb < 78f -> SleepSoundCategory.RONCO
                zcr >= 0.18f && peakDb < 74f -> SleepSoundCategory.MOVIMENTO
                else -> SleepSoundCategory.RUIDO_AMBIENTE
            }
        }

        fun evaluateSleepQuality(
            durationSeconds: Long,
            quietRatio: Float,
            snoreCount: Int,
            movementCount: Int,
            noiseCount: Int
        ): SleepQualityEvaluation {
            val quietPct = (quietRatio.coerceIn(0f, 1f) * 100f).toInt()
            val hours = (durationSeconds.toFloat() / 3600f).coerceAtLeast(0.25f)
            val weightedEventsPerHour = (snoreCount * 1.1f + movementCount * 0.7f + noiseCount * 1.5f) / hours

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
