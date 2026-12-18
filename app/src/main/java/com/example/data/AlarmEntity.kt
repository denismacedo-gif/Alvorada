package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.sleep.SleepSoundCategory

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetHour: Int,
    val targetMinute: Int,
    val label: String,
    val isEnabled: Boolean = true,
    val repeatDaysBitmask: Int = DayMask.WEEKDAYS,
    val windowMinutes: Int = 30,
    val soundProfileName: String = SoundProfile.MELODIA_ANTI_INERCIA.name,
    val maxVolumePercent: Int = 100,
    val vibrateEnabled: Boolean = true,
    val challengeTypeName: String = WakeChallengeType.DESLIZAR.name,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val skipUntilMillis: Long = 0L
) {
    val soundProfile: SoundProfile
        get() = SoundProfile.fromStoredName(soundProfileName)

    val challengeType: WakeChallengeType
        get() = runCatching { WakeChallengeType.valueOf(challengeTypeName) }
            .getOrDefault(WakeChallengeType.DESLIZAR)

    fun windowStartHourMinute(): Pair<Int, Int> {
        val totalMinutes = targetHour * 60 + targetMinute - windowMinutes
        val normalized = ((totalMinutes % 1440) + 1440) % 1440
        return (normalized / 60) to (normalized % 60)
    }

    fun formattedTargetTime(): String = "%02d:%02d".format(targetHour, targetMinute)

    fun formattedWindowStartTime(): String {
        val (h, m) = windowStartHourMinute()
        return "%02d:%02d".format(h, m)
    }
}

@Entity(tableName = "wake_sessions")
data class WakeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val alarmLabel: String,
    val targetHour: Int,
    val targetMinute: Int,
    val windowMinutes: Int,
    val wokenAtElapsedMinutes: Int,
    val finalVolumePercent: Int,
    val energyLevelName: String,
    val completedAtMillis: Long = System.currentTimeMillis()
) {
    val energyLevel: WakeEnergyLevel
        get() = runCatching { WakeEnergyLevel.valueOf(energyLevelName) }
            .getOrDefault(WakeEnergyLevel.GOOD)
}

@Entity(tableName = "sleep_sessions")
data class SleepSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val durationSeconds: Long,
    val qualityScore: Int,
    val qualityLabel: String,
    val quietPercent: Int,
    val snoreCount: Int,
    val movementCount: Int,
    val noiseCount: Int,
    val avgNoiseFloorDb: Float,
    val statusNote: String = "",
    val coughCount: Int = 0,
    val speechCount: Int = 0,
    val adverseCount: Int = 0
) {
    val displayAdverseCount: Int
        get() = if (adverseCount > 0 || coughCount > 0 || speechCount > 0) {
            adverseCount
        } else {
            movementCount + noiseCount
        }

    val totalNoiseEvents: Int
        get() = snoreCount + coughCount + speechCount + displayAdverseCount

    fun formattedDuration(): String {
        val h = durationSeconds / 3600L
        val m = (durationSeconds % 3600L) / 60L
        val s = durationSeconds % 60L
        return when {
            h > 0 -> "${h}h ${m}min"
            m > 0 -> "${m}min ${s}s"
            else -> "${s}s"
        }
    }
}

@Entity(
    tableName = "sleep_sound_events",
    foreignKeys = [
        ForeignKey(
            entity = SleepSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class SleepSoundEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val categoryName: String,
    val peakDb: Float,
    val durationMillis: Long,
    val timestampMillis: Long,
    val audioClipPath: String = ""
) {
    val category: SleepSoundCategory
        get() = SleepSoundCategory.fromStoredName(categoryName)
}
