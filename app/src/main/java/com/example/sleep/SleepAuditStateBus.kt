package com.example.sleep

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveSleepAuditState(
    val isMonitoring: Boolean,
    val startedAtMillis: Long,
    val elapsedSeconds: Long,
    val currentDb: Float,
    val noiseFloorDb: Float,
    val recentDbSamples: List<Float>,
    val quietPercent: Int,
    val snoreCount: Int,
    val movementCount: Int,
    val noiseCount: Int,
    val recentEvents: List<DetectedSleepSound>,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val permissionError: Boolean = false,
    val hardwareError: Boolean = false
)

object SleepAuditStateBus {
    private val _state = MutableStateFlow<ActiveSleepAuditState?>(null)
    val state: StateFlow<ActiveSleepAuditState?> = _state.asStateFlow()

    fun update(newState: ActiveSleepAuditState?) {
        _state.value = newState
    }
}
