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
    val isSnoozed: Boolean = false
) {
    val currentVolumePercent: Int
        get() = (volumeFraction * 100f).toInt().coerceIn(1, 100)

    val simulatedElapsedMinutes: Int
        get() = ((progress * windowMinutes).toInt()).coerceIn(0, windowMinutes)
}

object AlarmStateBus {
    private val _activeWakeState = MutableStateFlow<ActiveWakeState?>(null)
    val activeWakeState: StateFlow<ActiveWakeState?> = _activeWakeState.asStateFlow()

    fun update(state: ActiveWakeState?) {
        _activeWakeState.value = state
    }
}
