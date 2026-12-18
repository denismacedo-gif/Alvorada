package com.example.alarm

import com.example.data.AlarmEntity
import com.example.data.DayMask
import java.util.Calendar
import kotlin.math.pow

enum class WakePhase {
    GENTLE_START,
    DAWN_TRANSITION,
    FULL_AWAKENING
}

object ProgressiveVolumeCurve {
    private const val MIN_VOLUME_FRACTION = 0.04f

    const val RING_DURATION_MILLIS = 60_000L
    const val MAX_PHASE_EXTENSION_MINUTES = 30
    const val MAX_PHASE_EXTENSION_MILLIS = MAX_PHASE_EXTENSION_MINUTES * 60_000L
    const val MAX_PHASE_PAUSE_MINUTES = 3
    const val MAX_PHASE_STRIDE_MILLIS = RING_DURATION_MILLIS + MAX_PHASE_PAUSE_MINUTES * 60_000L

    data class SteppedWakeState(
        val stageIndex: Int,
        val totalStages: Int,
        val isRinging: Boolean,
        val volumeFraction: Float,
        val pauseMinutes: Int,
        val phaseRemainingMillis: Long,
        val strideMillis: Long,
        val nextStageVolumeFraction: Float,
        val isPostWindowMaxPhase: Boolean = false,
        val isExpired: Boolean = false,
        val extraMaxCycle: Int = 0,
        val nextStageElapsedMillis: Long = 0L,
        val totalMaxDurationMillis: Long = 0L
    )

    fun autoPauseMinutesForWindow(windowMinutes: Int): Int = when {
        windowMinutes <= 15 -> 3
        windowMinutes <= 20 -> 4
        windowMinutes <= 30 -> 5
        else -> 6
    }

    fun computeStageVolumeFraction(
        stageIndex: Int,
        totalStages: Int,
        maxVolumePercent: Int
    ): Float {
        val safeStages = totalStages.coerceAtLeast(2)
        val clampedIdx = stageIndex.coerceIn(0, safeStages - 1)
        val maxFraction = (maxVolumePercent.coerceIn(10, 100) / 100f)
        val floor = (0.18f * maxFraction).coerceAtMost(maxFraction)
        val t = clampedIdx.toFloat() / (safeStages - 1).toFloat()
        return (floor + (maxFraction - floor) * t).coerceIn(0f, 1f)
    }

    fun computeSteppedState(
        elapsedMillis: Long,
        windowMinutes: Int,
        maxVolumePercent: Int
    ): SteppedWakeState {
        val pauseMinutes = autoPauseMinutesForWindow(windowMinutes)
        val pauseMillis = pauseMinutes * 60_000L
        val strideMillis = RING_DURATION_MILLIS + pauseMillis
        val windowMillis = windowMinutes.coerceAtLeast(1) * 60_000L
        val totalMaxDurationMillis = windowMillis + MAX_PHASE_EXTENSION_MILLIS
        val totalStages = ((windowMillis / strideMillis).toInt() + 1).coerceAtLeast(2)
        val maxFraction = (maxVolumePercent.coerceIn(10, 100) / 100f)

        val safeElapsed = elapsedMillis.coerceAtLeast(0L)

        // End of full safety duration (progression window + 30 min max-volume = 1h for 30-min window)
        if (safeElapsed >= totalMaxDurationMillis) {
            return SteppedWakeState(
                stageIndex = totalStages - 1,
                totalStages = totalStages,
                isRinging = false,
                volumeFraction = maxFraction,
                pauseMinutes = MAX_PHASE_PAUSE_MINUTES,
                phaseRemainingMillis = 0L,
                strideMillis = MAX_PHASE_STRIDE_MILLIS,
                nextStageVolumeFraction = maxFraction,
                isPostWindowMaxPhase = true,
                isExpired = true,
                extraMaxCycle = ((MAX_PHASE_EXTENSION_MILLIS / MAX_PHASE_STRIDE_MILLIS).toInt()).coerceAtLeast(1),
                nextStageElapsedMillis = totalMaxDurationMillis,
                totalMaxDurationMillis = totalMaxDurationMillis
            )
        }

        // Phase 2: Post-progression 30-minute hold at 100% max volume (1 min ring + 3 min snooze pause)
        if (safeElapsed >= windowMillis) {
            val extraElapsed = safeElapsed - windowMillis
            val extraCycle = (extraElapsed / MAX_PHASE_STRIDE_MILLIS).toInt()
            val posInCycle = extraElapsed % MAX_PHASE_STRIDE_MILLIS
            val isRinging = posInCycle < RING_DURATION_MILLIS
            val phaseRemainingMillis = if (isRinging) {
                RING_DURATION_MILLIS - posInCycle
            } else {
                MAX_PHASE_STRIDE_MILLIS - posInCycle
            }
            val nextStageElapsedMillis = windowMillis + (extraCycle + 1L) * MAX_PHASE_STRIDE_MILLIS
            return SteppedWakeState(
                stageIndex = totalStages - 1,
                totalStages = totalStages,
                isRinging = isRinging,
                volumeFraction = maxFraction,
                pauseMinutes = MAX_PHASE_PAUSE_MINUTES,
                phaseRemainingMillis = phaseRemainingMillis,
                strideMillis = MAX_PHASE_STRIDE_MILLIS,
                nextStageVolumeFraction = maxFraction,
                isPostWindowMaxPhase = true,
                isExpired = false,
                extraMaxCycle = extraCycle + 1,
                nextStageElapsedMillis = nextStageElapsedMillis,
                totalMaxDurationMillis = totalMaxDurationMillis
            )
        }

        // Phase 1: Progressive stepped volume rise inside the chosen window
        val rawCycle = (safeElapsed / strideMillis).toInt()
        val posInCycle = safeElapsed % strideMillis
        val isRinging = posInCycle < RING_DURATION_MILLIS
        val phaseRemainingMillis = if (isRinging) {
            RING_DURATION_MILLIS - posInCycle
        } else {
            strideMillis - posInCycle
        }

        val currentStage = rawCycle.coerceAtMost(totalStages - 1)
        val nextStage = (rawCycle + 1).coerceAtMost(totalStages - 1)
        val currentVol = computeStageVolumeFraction(currentStage, totalStages, maxVolumePercent)
        val rawNextElapsed = (rawCycle + 1L) * strideMillis
        val nextStageElapsedMillis = if (rawNextElapsed >= windowMillis) windowMillis else rawNextElapsed
        val nextVol = if (rawNextElapsed >= windowMillis) {
            maxFraction
        } else {
            computeStageVolumeFraction(nextStage, totalStages, maxVolumePercent)
        }

        return SteppedWakeState(
            stageIndex = currentStage,
            totalStages = totalStages,
            isRinging = isRinging,
            volumeFraction = currentVol,
            pauseMinutes = pauseMinutes,
            phaseRemainingMillis = phaseRemainingMillis,
            strideMillis = strideMillis,
            nextStageVolumeFraction = nextVol,
            isPostWindowMaxPhase = false,
            isExpired = false,
            extraMaxCycle = 0,
            nextStageElapsedMillis = nextStageElapsedMillis,
            totalMaxDurationMillis = totalMaxDurationMillis
        )
    }

    fun alignToRingStart(rawElapsedMillis: Long, windowMinutes: Int, maxVolumePercent: Int): Long {
        val safeElapsed = rawElapsedMillis.coerceAtLeast(0L)
        val check = computeSteppedState(safeElapsed, windowMinutes, maxVolumePercent)
        if (check.isRinging || check.isExpired) return safeElapsed
        val windowMillis = windowMinutes.coerceAtLeast(1) * 60_000L
        return if (check.isPostWindowMaxPhase) {
            val extra = safeElapsed - windowMillis
            windowMillis + (extra / MAX_PHASE_STRIDE_MILLIS) * MAX_PHASE_STRIDE_MILLIS
        } else {
            (safeElapsed / check.strideMillis) * check.strideMillis
        }
    }

    fun computeProgress(elapsedMillis: Long, windowMillis: Long): Float {
        if (windowMillis <= 0L) return 1f
        return (elapsedMillis.toFloat() / windowMillis.toFloat()).coerceIn(0f, 1f)
    }

    fun computeVolumeFraction(progress: Float, maxVolumePercent: Int): Float {
        val clampedProgress = progress.coerceIn(0f, 1f)
        val maxFraction = (maxVolumePercent.coerceIn(10, 100) / 100f)
        val floor = MIN_VOLUME_FRACTION.coerceAtMost(maxFraction)
        val curved = clampedProgress.pow(1.65f)
        return (floor + (maxFraction - floor) * curved).coerceIn(0f, 1f)
    }

    fun computePhase(progress: Float): WakePhase {
        val p = progress.coerceIn(0f, 1f)
        return when {
            p < 0.34f -> WakePhase.GENTLE_START
            p < 0.68f -> WakePhase.DAWN_TRANSITION
            else -> WakePhase.FULL_AWAKENING
        }
    }

    data class ScheduledTrigger(
        val triggerAtMillis: Long,
        val targetAtMillis: Long,
        val initialElapsedMillis: Long
    )

    fun computeNextTrigger(alarm: AlarmEntity, nowMillis: Long = System.currentTimeMillis()): ScheduledTrigger {
        val windowMillis = alarm.windowMinutes.coerceAtLeast(1) * 60_000L

        for (dayOffset in 0..7) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, alarm.targetHour)
                set(Calendar.MINUTE, alarm.targetMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val dayMatches = if (alarm.repeatDaysBitmask == 0) {
                true
            } else {
                val bit = calendarDayToBit(cal.get(Calendar.DAY_OF_WEEK))
                (alarm.repeatDaysBitmask and bit) != 0
            }

            if (!dayMatches) continue

            val targetMillis = cal.timeInMillis
            if (targetMillis <= alarm.skipUntilMillis) continue

            val windowStartMillis = targetMillis - windowMillis

            if (windowStartMillis > nowMillis) {
                return ScheduledTrigger(
                    triggerAtMillis = windowStartMillis,
                    targetAtMillis = targetMillis,
                    initialElapsedMillis = 0L
                )
            }

            // If we are currently inside the 30-min window before target time, start immediately at elapsed offset
            if (targetMillis > nowMillis && windowStartMillis <= nowMillis) {
                return ScheduledTrigger(
                    triggerAtMillis = nowMillis + 1_000L,
                    targetAtMillis = targetMillis,
                    initialElapsedMillis = (nowMillis - windowStartMillis).coerceAtLeast(0L)
                )
            }
        }

        val fallbackCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, alarm.targetHour)
            set(Calendar.MINUTE, alarm.targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return ScheduledTrigger(
            triggerAtMillis = fallbackCal.timeInMillis - windowMillis,
            targetAtMillis = fallbackCal.timeInMillis,
            initialElapsedMillis = 0L
        )
    }

    fun calendarDayToBit(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
        Calendar.MONDAY -> DayMask.MON
        Calendar.TUESDAY -> DayMask.TUE
        Calendar.WEDNESDAY -> DayMask.WED
        Calendar.THURSDAY -> DayMask.THU
        Calendar.FRIDAY -> DayMask.FRI
        Calendar.SATURDAY -> DayMask.SAT
        Calendar.SUNDAY -> DayMask.SUN
        else -> 0
    }

    fun formatDurationUntil(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMinutes = ((targetMillis - nowMillis) / 60_000L).coerceAtLeast(0L)
        val days = diffMinutes / (60 * 24)
        val hours = (diffMinutes % (60 * 24)) / 60
        val mins = diffMinutes % 60
        return when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 && mins > 0 -> "${hours}h ${mins}min"
            hours > 0 -> "${hours}h"
            mins > 0 -> "${mins} min"
            else -> "menos de 1 min"
        }
    }
}
