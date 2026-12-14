package com.example.alarm

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import kotlin.math.max
import kotlin.math.roundToInt

data class AlarmVolumeInfo(
    val currentStep: Int,
    val maxStep: Int,
    val minStep: Int,
    val hasDndPolicyAccess: Boolean
) {
    val currentPercent: Int
        get() = if (maxStep <= 0) 0 else ((currentStep.toFloat() / maxStep.toFloat()) * 100f).roundToInt()
}

class SystemVolumeController(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private var savedOriginalStep: Int? = null
    private var lastAppliedStep: Int? = null

    fun getAlarmVolumeInfo(): AlarmVolumeInfo {
        val mgr = audioManager ?: return AlarmVolumeInfo(0, 15, 0, false)
        val current = mgr.getStreamVolume(AudioManager.STREAM_ALARM)
        val max = mgr.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            mgr.getStreamMinVolume(AudioManager.STREAM_ALARM)
        } else {
            0
        }
        val dndAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            notificationManager?.isNotificationPolicyAccessGranted ?: false
        } else {
            true
        }
        return AlarmVolumeInfo(
            currentStep = current,
            maxStep = max,
            minStep = min,
            hasDndPolicyAccess = dndAccess
        )
    }

    fun setSystemAlarmVolumeStep(step: Int): Boolean {
        val mgr = audioManager ?: return false
        val max = mgr.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            mgr.getStreamMinVolume(AudioManager.STREAM_ALARM)
        } else {
            0
        }
        val clamped = step.coerceIn(min, max)
        return runCatching {
            mgr.setStreamVolume(AudioManager.STREAM_ALARM, clamped, 0)
            true
        }.getOrDefault(false)
    }

    fun captureOriginalVolume() {
        val mgr = audioManager ?: return
        if (savedOriginalStep == null) {
            savedOriginalStep = mgr.getStreamVolume(AudioManager.STREAM_ALARM)
        }
        lastAppliedStep = null
    }

    data class AppliedVolumeResult(
        val systemStep: Int,
        val systemMaxStep: Int,
        val dspGain: Float,
        val adjustedSystem: Boolean
    )

    fun applyProgressiveVolume(
        desiredFraction: Float,
        maxVolumePercent: Int,
        allowSystemVolumeOverride: Boolean
    ): AppliedVolumeResult {
        val mgr = audioManager
            ?: return AppliedVolumeResult(1, 1, desiredFraction, adjustedSystem = false)

        val maxStep = mgr.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        if (!allowSystemVolumeOverride) {
            val currentStep = mgr.getStreamVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
            return AppliedVolumeResult(
                systemStep = currentStep,
                systemMaxStep = maxStep,
                dspGain = desiredFraction.coerceIn(0.03f, 1f),
                adjustedSystem = false
            )
        }

        val maxAllowedFraction = (maxVolumePercent.coerceIn(10, 100) / 100f)
        val maxTargetStep = max(1, (maxStep * maxAllowedFraction).roundToInt()).coerceIn(1, maxStep)
        val normalizedProgress = (desiredFraction / maxAllowedFraction).coerceIn(0f, 1f)
        val targetStep = (1 + (maxTargetStep - 1) * normalizedProgress).roundToInt().coerceIn(1, maxStep)

        var adjusted = true
        if (lastAppliedStep != targetStep) {
            adjusted = runCatching {
                mgr.setStreamVolume(AudioManager.STREAM_ALARM, targetStep, 0)
                lastAppliedStep = targetStep
                true
            }.getOrDefault(false)
        }

        val effectiveStep = if (adjusted) targetStep else mgr.getStreamVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        val hardwareRatio = (effectiveStep.toFloat() / maxStep.toFloat()).coerceAtLeast(0.05f)
        val dspGain = if (adjusted) {
            (desiredFraction / hardwareRatio).coerceIn(0.25f, 1.0f)
        } else {
            desiredFraction.coerceIn(0.03f, 1.0f)
        }

        return AppliedVolumeResult(
            systemStep = effectiveStep,
            systemMaxStep = maxStep,
            dspGain = dspGain,
            adjustedSystem = adjusted
        )
    }

    fun restoreOriginalVolume() {
        val original = savedOriginalStep ?: return
        val mgr = audioManager
        if (mgr != null) {
            runCatching {
                mgr.setStreamVolume(AudioManager.STREAM_ALARM, original, 0)
            }
        }
        savedOriginalStep = null
        lastAppliedStep = null
    }

    fun clearCapturedVolume() {
        savedOriginalStep = null
        lastAppliedStep = null
    }
}
