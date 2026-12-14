package com.example.alarm

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat

data class SystemReliabilityStatus(
    val notificationsGranted: Boolean = true,
    val exactAlarmsGranted: Boolean = true,
    val batteryOptimizationIgnored: Boolean = true,
    val dndPolicyAccessGranted: Boolean = true,
    val fullScreenIntentGranted: Boolean = true,
    val micPermissionGranted: Boolean = false,
    val hasMicrophoneHardware: Boolean = true,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false
) {
    val allCriticalAlarmChecksOk: Boolean
        get() = notificationsGranted &&
            exactAlarmsGranted &&
            batteryOptimizationIgnored &&
            fullScreenIntentGranted
}

object SystemHealthChecker {
    fun inspect(context: Context, scheduler: AlarmScheduler): SystemReliabilityStatus {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val hasMicHardware = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val exactGranted = scheduler.canScheduleExactAlarms()

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && pm != null) {
            runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)
        } else {
            true
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm != null) {
            runCatching { nm.isNotificationPolicyAccessGranted }.getOrDefault(true)
        } else {
            true
        }

        val fullScreenGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && nm != null) {
            runCatching { nm.canUseFullScreenIntent() }.getOrDefault(true)
        } else {
            true
        }

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        return SystemReliabilityStatus(
            notificationsGranted = notificationsGranted,
            exactAlarmsGranted = exactGranted,
            batteryOptimizationIgnored = batteryIgnored,
            dndPolicyAccessGranted = dndGranted,
            fullScreenIntentGranted = fullScreenGranted,
            micPermissionGranted = micGranted,
            hasMicrophoneHardware = hasMicHardware,
            batteryPercent = pct,
            isCharging = charging
        )
    }
}
