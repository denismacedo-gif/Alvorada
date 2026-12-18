package com.example.alarm

import com.example.data.SoundProfile
import com.example.data.WakeChallengeType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveWakeState(
    val alarmId: Long,
    val label: String,
    val targetHour: Int,
    val targetMinute: Int,
    val windowMinutes: Int,
    val soundProfile: SoundProfile,
    val challengeType: WakeChallengeType,
    val maxVolumePercent: Int,
    val elapsedMillis: Long,
    val windowMillis: Long,
    val progress: Float,
    val volumeFraction: Float,
    val systemVolumeStep: Int,
    val systemVolumeMaxStep: Int,
    val systemVolumeAdjusted: Boolean,
    val watchVibratedName: String? = null,
    val phase: WakePhase,
    val isPreview: Boolean,
    val isSnoozed: Boolean = false,
    val gentleSnoozeMinutes: Int = 5,
    val isRinging: Boolean = true,
    val currentStage: Int = 1,
    val totalStages: Int = 6,
    val autoPauseMinutes: Int = 5,
    val phaseRemainingSeconds: Int = 60,
    val nextStageVolumePercent: Int = 34,
    val nextStageElapsedMillis: Long = 0L,
    val isPostWindowMaxPhase: Boolean = false,
    val extraMaxCycle: Int = 0,
    val boosterActive: Boolean = false
) {
    val currentVolumePercent: Int
        get() = (volumeFraction * 100f).toInt().coerceIn(1, 100)

    val simulatedElapsedMinutes: Int
        get() = ((elapsedMillis / 60_000L).toInt()).coerceIn(
            0,
            windowMinutes + ProgressiveVolumeCurve.MAX_PHASE_EXTENSION_MINUTES
        )
}

object AlarmStateBus {
    private val _activeWakeState = MutableStateFlow<ActiveWakeState?>(null)
    val activeWakeState: StateFlow<ActiveWakeState?> = _activeWakeState.asStateFlow()

    fun update(state: ActiveWakeState?) {
        _activeWakeState.value = state
    }
}
