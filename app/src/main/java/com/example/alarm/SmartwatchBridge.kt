package com.example.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.UUID

data class PairedWatchDevice(
    val name: String,
    val address: String,
    val isConnected: Boolean,
    val isWearableClass: Boolean
)

enum class WatchAvailability {
    NO_BLUETOOTH_HARDWARE,
    MISSING_PERMISSION,
    BLUETOOTH_OFF,
    NO_WATCH_PAIRED,
    READY
}

data class SmartwatchStatus(
    val availability: WatchAvailability = WatchAvailability.NO_WATCH_PAIRED,
    val activeWatch: PairedWatchDevice? = null,
    val availableWatches: List<PairedWatchDevice> = emptyList()
) {
    val canSendVibration: Boolean
        get() = availability == WatchAvailability.READY && activeWatch != null
}

class SmartwatchBridge(private val context: Context) {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private var activeGatt: BluetoothGatt? = null
    private var activeGattAddress: String? = null
    private var immediateAlertChar: BluetoothGattCharacteristic? = null

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun inspectStatus(preferredAddress: String = ""): SmartwatchStatus {
        val hasBtFeature = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val adapter: BluetoothAdapter? = bluetoothManager?.adapter
        if (!hasBtFeature || adapter == null) {
            return SmartwatchStatus(availability = WatchAvailability.NO_BLUETOOTH_HARDWARE)
        }

        if (!hasBluetoothPermission()) {
            return SmartwatchStatus(availability = WatchAvailability.MISSING_PERMISSION)
        }

        if (!adapter.isEnabled) {
            return SmartwatchStatus(availability = WatchAvailability.BLUETOOTH_OFF)
        }

        val connectedAddresses = runCatching {
            val gattConnected = bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT)
                .orEmpty().map { it.address }
            val gattServerConnected = bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT_SERVER)
                .orEmpty().map { it.address }
            (gattConnected + gattServerConnected).toSet()
        }.getOrDefault(emptySet())

        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val candidates = bonded
            .map { device ->
                val name = runCatching { device.name }.getOrNull().orEmpty().ifBlank { "Dispositivo Bluetooth" }
                val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
                val isWearableClass = majorClass == BluetoothClass.Device.Major.WEARABLE ||
                    looksLikeSmartwatchName(name)
                PairedWatchDevice(
                    name = name,
                    address = device.address,
                    isConnected = device.address in connectedAddresses,
                    isWearableClass = isWearableClass
                )
            }
            .sortedWith(
                compareByDescending<PairedWatchDevice> { it.isConnected }
                    .thenByDescending { it.isWearableClass }
                    .thenBy { it.name }
            )

        val preferred = if (preferredAddress.isNotBlank()) {
            candidates.firstOrNull { it.address == preferredAddress }
        } else {
            null
        }

        val wearableMatch = preferred
            ?: candidates.firstOrNull { it.isWearableClass && it.isConnected }
            ?: candidates.firstOrNull { it.isWearableClass }

        if (wearableMatch == null) {
            return SmartwatchStatus(
                availability = WatchAvailability.NO_WATCH_PAIRED,
                activeWatch = null,
                availableWatches = candidates
            )
        }

        return SmartwatchStatus(
            availability = WatchAvailability.READY,
            activeWatch = wearableMatch,
            availableWatches = candidates
        )
    }

    @SuppressLint("MissingPermission")
    fun sendVibrationPulse(
        phase: WakePhase,
        alarmLabel: String,
        preferredAddress: String = ""
    ): String? {
        val status = inspectStatus(preferredAddress)
        val watch = status.activeWatch ?: return null
        if (!status.canSendVibration) return null

        val gattSent = trySendBleImmediateAlert(watch.address, phase)
        val bridgedSent = sendWearableBridgedPulse(watch.name, phase, alarmLabel)

        return if (gattSent || bridgedSent) watch.name else null
    }

    @SuppressLint("MissingPermission")
    fun testWatchVibration(preferredAddress: String = ""): Boolean {
        val status = inspectStatus(preferredAddress)
        val watch = status.activeWatch ?: return false
        if (!status.canSendVibration) return false

        val gattSent = trySendBleImmediateAlert(watch.address, WakePhase.DAWN_TRANSITION)
        val bridgedSent = sendWearableBridgedPulse(
            watchName = watch.name,
            phase = WakePhase.DAWN_TRANSITION,
            alarmLabel = "Teste de vibração Alvorada"
        )
        return gattSent || bridgedSent
    }

    @SuppressLint("MissingPermission")
    fun stopWatchVibration() {
        runCatching {
            val characteristic = immediateAlertChar
            val gatt = activeGatt
            if (characteristic != null && gatt != null && hasBluetoothPermission()) {
                writeAlertLevel(gatt, characteristic, 0x00)
            }
        }
        notificationManager?.cancel(WATCH_HAPTIC_NOTIFICATION_ID)
    }

    @SuppressLint("MissingPermission")
    fun release() {
        stopWatchVibration()
        runCatching {
            if (hasBluetoothPermission()) {
                activeGatt?.disconnect()
            }
            activeGatt?.close()
        }
        activeGatt = null
        activeGattAddress = null
        immediateAlertChar = null
    }

    @SuppressLint("MissingPermission")
    private fun trySendBleImmediateAlert(address: String, phase: WakePhase): Boolean {
        if (!hasBluetoothPermission()) return false
        val adapter = bluetoothManager?.adapter ?: return false
        val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull() ?: return false

        val levelByte: Byte = when (phase) {
            WakePhase.GENTLE_START -> 0x01
            WakePhase.DAWN_TRANSITION -> 0x01
            WakePhase.FULL_AWAKENING -> 0x02
        }

        if (activeGatt != null && activeGattAddress == address) {
            val ch = immediateAlertChar
            if (ch != null) {
                return writeAlertLevel(activeGatt!!, ch, levelByte)
            }
            return false
        }

        if (activeGatt != null && activeGattAddress != address) {
            runCatching { activeGatt?.close() }
            activeGatt = null
            immediateAlertChar = null
        }

        activeGattAddress = address
        activeGatt = runCatching {
            device.connectGatt(
                context,
                false,
                object : BluetoothGattCallback() {
                    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                        if (newState == BluetoothProfile.STATE_CONNECTED && hasBluetoothPermission()) {
                            runCatching { gatt.discoverServices() }
                        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                            immediateAlertChar = null
                        }
                    }

                    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                        if (status == BluetoothGatt.GATT_SUCCESS) {
                            val service = gatt.getService(IMMEDIATE_ALERT_SERVICE_UUID)
                            val ch = service?.getCharacteristic(ALERT_LEVEL_CHAR_UUID)
                            immediateAlertChar = ch
                            if (ch != null) {
                                writeAlertLevel(gatt, ch, levelByte)
                            }
                        }
                    }
                },
                BluetoothDevice.TRANSPORT_LE
            )
        }.getOrNull()

        return immediateAlertChar != null
    }

    @SuppressLint("MissingPermission")
    private fun writeAlertLevel(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        level: Byte
    ): Boolean {
        return runCatching {
            val payload = byteArrayOf(level)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(
                    characteristic,
                    payload,
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                ) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = payload
                @Suppress("DEPRECATION")
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(characteristic)
            }
        }.getOrDefault(false)
    }

    private fun sendWearableBridgedPulse(
        watchName: String,
        phase: WakePhase,
        alarmLabel: String
    ): Boolean {
        val nm = notificationManager ?: return false
        ensureWatchHapticChannel(nm)

        val pattern = when (phase) {
            WakePhase.GENTLE_START -> longArrayOf(0L, 120L)
            WakePhase.DAWN_TRANSITION -> longArrayOf(0L, 180L, 110L, 180L)
            WakePhase.FULL_AWAKENING -> longArrayOf(0L, 380L, 120L, 380L, 120L, 380L)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            context,
            3003,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val phaseDesc = when (phase) {
            WakePhase.GENTLE_START -> "Pulso suave no $watchName"
            WakePhase.DAWN_TRANSITION -> "Transição luminosa • vibrando no $watchName"
            WakePhase.FULL_AWAKENING -> "Despertar pleno • vibrando no $watchName"
        }

        val notification = NotificationCompat.Builder(context, WATCH_HAPTIC_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(alarmLabel.ifBlank { "Alvorada" })
            .setContentText(phaseDesc)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(false)
            .setLocalOnly(false)
            .setAutoCancel(true)
            .setTimeoutAfter(6000L)
            .setVibrate(pattern)
            .setContentIntent(pendingOpen)
            .extend(
                NotificationCompat.WearableExtender()
                    .setBridgeTag("alvorada_watch_vibe")
            )
            .build()

        return runCatching {
            nm.notify(WATCH_HAPTIC_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    private fun ensureWatchHapticChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (nm.getNotificationChannel(WATCH_HAPTIC_CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                WATCH_HAPTIC_CHANNEL_ID,
                "Vibração no Smartwatch",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Envia pulsos de vibração para smartwatches pareados durante o alarme"
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 200L, 120L, 200L)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private val IMMEDIATE_ALERT_SERVICE_UUID: UUID =
            UUID.fromString("00001802-0000-1000-8000-00805f9b34fb")
        private val ALERT_LEVEL_CHAR_UUID: UUID =
            UUID.fromString("00002a06-0000-1000-8000-00805f9b34fb")

        private const val WATCH_HAPTIC_CHANNEL_ID = "alvorada_watch_haptic_channel"
        private const val WATCH_HAPTIC_NOTIFICATION_ID = 909

        fun looksLikeSmartwatchName(name: String): Boolean {
            val lower = name.lowercase()
            val keywords = listOf(
                "watch", "band", "fit", "garmin", "galaxy", "pixel",
                "amazfit", "bip", "gtr", "gts", "mi ", "xiaomi",
                "huawei", "polar", "coros", "ticwatch", "fossil",
                "suunto", "oneplus", "whoop", "oura", "honor", "redmi"
            )
            return keywords.any { it in lower }
        }
    }
}
