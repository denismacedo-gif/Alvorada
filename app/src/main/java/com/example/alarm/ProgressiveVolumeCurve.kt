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
