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
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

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
    val availableWatches: List<PairedWatchDevice> = emptyList(),
    val hasNotificationPermission: Boolean = true
) {
    val canSendVibration: Boolean
        get() = availability == WatchAvailability.READY && activeWatch != null
}

data class WatchVibrationResult(
    val watchName: String,
    val bleGattSent: Boolean,
    val notificationSent: Boolean,
    val bleAlertSupported: Boolean?,
    val notificationsEnabled: Boolean
) {
    val anySent: Boolean
        get() = bleGattSent || notificationSent
}

class SmartwatchBridge(private val context: Context) {

    private enum class AlertCharKind {
        IMMEDIATE_ALERT,
        ALERT_NOTIFICATION
    }

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val gattMutex = Mutex()

    @Volatile
    private var activeGatt: BluetoothGatt? = null

    @Volatile
    private var activeGattAddress: String? = null

    @Volatile
    private var alertChar: BluetoothGattCharacteristic? = null

    @Volatile
    private var alertKind: AlertCharKind? = null

    @Volatile
    private var bleAlertSupportedForAddress: Pair<String, Boolean>? = null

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

    fun hasWatchNotificationPermission(): Boolean {
        val postGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!postGranted) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = notificationManager?.getNotificationChannel(WATCH_HAPTIC_CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    @SuppressLint("MissingPermission")
    fun inspectStatus(preferredAddress: String = ""): SmartwatchStatus {
        val notifOk = hasWatchNotificationPermission()
        val hasBtFeature = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val adapter: BluetoothAdapter? = bluetoothManager?.adapter
        if (!hasBtFeature || adapter == null) {
            return SmartwatchStatus(
                availability = WatchAvailability.NO_BLUETOOTH_HARDWARE,
                hasNotificationPermission = notifOk
            )
        }

        if (!hasBluetoothPermission()) {
            return SmartwatchStatus(
                availability = WatchAvailability.MISSING_PERMISSION,
                hasNotificationPermission = notifOk
            )
        }

        if (!adapter.isEnabled) {
            return SmartwatchStatus(
                availability = WatchAvailability.BLUETOOTH_OFF,
                hasNotificationPermission = notifOk
            )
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
                val gattOpenForDevice = activeGatt != null && activeGattAddress == device.address
                PairedWatchDevice(
                    name = name,
                    address = device.address,
                    isConnected = gattOpenForDevice || device.address in connectedAddresses,
                    isWearableClass = isWearableClass
                )
            }
            .sortedWith(
                compareByDescending<PairedWatchDevice> { it.isWearableClass }
                    .thenByDescending { it.isConnected }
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
                availableWatches = candidates,
                hasNotificationPermission = notifOk
            )
        }

        return SmartwatchStatus(
            availability = WatchAvailability.READY,
            activeWatch = wearableMatch,
            availableWatches = candidates,
            hasNotificationPermission = notifOk
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun sendVibrationPulse(
        phase: WakePhase,
        alarmLabel: String,
        preferredAddress: String = ""
    ): String? {
        val status = inspectStatus(preferredAddress)
        val watch = status.activeWatch ?: return null
        if (!status.canSendVibration) return null

        val gattSent = trySendBleAlert(watch.address, phase, alarmLabel)
        val bridgedSent = sendWearableBridgedPulse(watch.name, phase, alarmLabel)

        return if (gattSent || bridgedSent) watch.name else null
    }

    @SuppressLint("MissingPermission")
    suspend fun testWatchVibration(preferredAddress: String = ""): WatchVibrationResult? {
        val status = inspectStatus(preferredAddress)
        val watch = status.activeWatch ?: return null
        if (!status.canSendVibration) return null

        val gattSent = trySendBleAlert(watch.address, WakePhase.DAWN_TRANSITION, "Teste Alvorada")
        val notifEnabled = hasWatchNotificationPermission()
        val bridgedSent = sendWearableBridgedPulse(
            watchName = watch.name,
            phase = WakePhase.DAWN_TRANSITION,
            alarmLabel = "Teste de vibração Alvorada"
        )
        val bleSupported = bleAlertSupportedForAddress
            ?.takeIf { it.first == watch.address }
            ?.second

        return WatchVibrationResult(
            watchName = watch.name,
            bleGattSent = gattSent,
            notificationSent = bridgedSent,
            bleAlertSupported = bleSupported,
            notificationsEnabled = notifEnabled
        )
    }

    @SuppressLint("MissingPermission")
    fun stopWatchVibration() {
        runCatching {
            val characteristic = alertChar
            val kind = alertKind
            val gatt = activeGatt
            if (characteristic != null && kind == AlertCharKind.IMMEDIATE_ALERT && gatt != null && hasBluetoothPermission()) {
                writeCharacteristicSmart(gatt, characteristic, byteArrayOf(0x00))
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
        alertChar = null
        alertKind = null
    }

    @SuppressLint("MissingPermission")
    private suspend fun trySendBleAlert(
        address: String,
        phase: WakePhase,
        alarmLabel: String
    ): Boolean = gattMutex.withLock {
        if (!hasBluetoothPermission()) return@withLock false
        val adapter = bluetoothManager?.adapter ?: return@withLock false
        val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull() ?: return@withLock false

        // If we already discovered that this watch does not expose 0x1802 or 0x1811 GATT alerts,
        // keep the existing check fast while still allowing a retry if disconnected.
        val knownSupport = bleAlertSupportedForAddress
        if (knownSupport != null && knownSupport.first == address && !knownSupport.second && activeGatt != null) {
            return@withLock false
        }

        // Reuse already-discovered characteristic if GATT is connected for this address
        val existingGatt = activeGatt
        val existingChar = alertChar
        val existingKind = alertKind
        if (existingGatt != null && activeGattAddress == address && existingChar != null && existingKind != null) {
            val payload = buildAlertPayload(existingKind, phase, alarmLabel)
            if (writeCharacteristicSmart(existingGatt, existingChar, payload)) {
                return@withLock true
            }
            // Write failed (connection likely dropped) — clean up and reconnect below
            runCatching { existingGatt.close() }
            activeGatt = null
            alertChar = null
            alertKind = null
        }

        if (activeGatt != null && activeGattAddress != address) {
            runCatching { activeGatt?.close() }
            activeGatt = null
            alertChar = null
            alertKind = null
        }

        val connectedWithLe = connectAndDiscoverAlertChar(device, BluetoothDevice.TRANSPORT_LE)
        val discovered = if (connectedWithLe) {
            true
        } else {
            connectAndDiscoverAlertChar(device, BluetoothDevice.TRANSPORT_AUTO)
        }

        if (!discovered) {
            return@withLock false
        }

        val gatt = activeGatt ?: return@withLock false
        val ch = alertChar ?: return@withLock false
        val kind = alertKind ?: return@withLock false
        return@withLock writeCharacteristicSmart(gatt, ch, buildAlertPayload(kind, phase, alarmLabel))
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectAndDiscoverAlertChar(
        device: BluetoothDevice,
        transport: Int
    ): Boolean {
        runCatching { activeGatt?.close() }
        activeGatt = null
        alertChar = null
        alertKind = null
        activeGattAddress = device.address

        val discoveryDeferred = CompletableDeferred<Boolean>()

        val gatt = runCatching {
            device.connectGatt(
                context,
                false,
                object : BluetoothGattCallback() {
                    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                        if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS && hasBluetoothPermission()) {
                            val startedDiscovery = runCatching { gatt.discoverServices() }.getOrDefault(false)
                            if (!startedDiscovery && !discoveryDeferred.isCompleted) {
                                discoveryDeferred.complete(false)
                            }
                        } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                            alertChar = null
                            alertKind = null
                            if (!discoveryDeferred.isCompleted) {
                                discoveryDeferred.complete(false)
                            }
                        }
                    }

                    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                        if (status == BluetoothGatt.GATT_SUCCESS) {
                            val immediateChar = gatt.getService(IMMEDIATE_ALERT_SERVICE_UUID)
                                ?.getCharacteristic(ALERT_LEVEL_CHAR_UUID)
                            if (immediateChar != null) {
                                alertChar = immediateChar
                                alertKind = AlertCharKind.IMMEDIATE_ALERT
                                bleAlertSupportedForAddress = device.address to true
                                if (!discoveryDeferred.isCompleted) discoveryDeferred.complete(true)
                                return
                            }

                            val newAlertChar = gatt.getService(ALERT_NOTIFICATION_SERVICE_UUID)
                                ?.getCharacteristic(NEW_ALERT_CHAR_UUID)
                            if (newAlertChar != null) {
                                alertChar = newAlertChar
                                alertKind = AlertCharKind.ALERT_NOTIFICATION
                                bleAlertSupportedForAddress = device.address to true
                                if (!discoveryDeferred.isCompleted) discoveryDeferred.complete(true)
                                return
                            }

                            bleAlertSupportedForAddress = device.address to false
                        }
                        if (!discoveryDeferred.isCompleted) {
                            discoveryDeferred.complete(false)
                        }
                    }
                },
                transport
            )
        }.getOrNull()

        if (gatt == null) {
            return false
        }
        activeGatt = gatt

        val ok = withTimeoutOrNull(3500L) {
            discoveryDeferred.await()
        } ?: false

        if (!ok && alertChar == null) {
            // Keep clean state if connection failed completely
            if (bleAlertSupportedForAddress?.first != device.address) {
                runCatching { gatt.close() }
                activeGatt = null
            }
        }
        return ok
    }

    private fun buildAlertPayload(
        kind: AlertCharKind,
        phase: WakePhase,
        alarmLabel: String
    ): ByteArray {
        return when (kind) {
            AlertCharKind.IMMEDIATE_ALERT -> {
                val levelByte: Byte = when (phase) {
                    WakePhase.GENTLE_START -> 0x01
                    WakePhase.DAWN_TRANSITION -> 0x02
                    WakePhase.FULL_AWAKENING -> 0x02
                }
                byteArrayOf(levelByte)
            }

            AlertCharKind.ALERT_NOTIFICATION -> {
                // Bluetooth SIG ANS New Alert format: [CategoryID (0x00 Simple Alert), NumNewAlerts (0x01), UTF-8 Text]
                val labelBytes = alarmLabel.ifBlank { "Alvorada" }
                    .take(16)
                    .toByteArray(Charsets.UTF_8)
                byteArrayOf(0x00, 0x01) + labelBytes
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeCharacteristicSmart(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        payload: ByteArray
    ): Boolean {
        val props = characteristic.properties
        val writeType = when {
            (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 ->
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ->
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            else -> BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(characteristic, payload, writeType) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = payload
                @Suppress("DEPRECATION")
                characteristic.writeType = writeType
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
        if (!hasWatchNotificationPermission()) return false
        val nm = notificationManager ?: return false
        ensureWatchHapticChannel(nm)

        val pattern = when (phase) {
            WakePhase.GENTLE_START -> longArrayOf(0L, 180L)
            WakePhase.DAWN_TRANSITION -> longArrayOf(0L, 260L, 120L, 260L)
            WakePhase.FULL_AWAKENING -> longArrayOf(0L, 420L, 120L, 420L, 120L, 420L)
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
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setOngoing(false)
            .setLocalOnly(false)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setTimeoutAfter(15_000L)
            .setVibrate(pattern)
            .setContentIntent(pendingOpen)
            .extend(
                NotificationCompat.WearableExtender()
                    .setBridgeTag("alvorada_watch_vibe")
                    .setDismissalId("alvorada_watch_vibe")
            )
            .build()

        return runCatching {
            // Cancel prior pulse first so companion bridges emit a fresh wrist vibration
            nm.cancel(WATCH_HAPTIC_NOTIFICATION_ID)
            nm.notify(WATCH_HAPTIC_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    private fun ensureWatchHapticChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (nm.getNotificationChannel(LEGACY_WATCH_HAPTIC_CHANNEL_ID) != null) {
                runCatching { nm.deleteNotificationChannel(LEGACY_WATCH_HAPTIC_CHANNEL_ID) }
            }
            if (nm.getNotificationChannel(WATCH_HAPTIC_CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                WATCH_HAPTIC_CHANNEL_ID,
                "Vibração no Smartwatch",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Envia alertas de vibração para smartwatches pareados durante o alarme"
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private val IMMEDIATE_ALERT_SERVICE_UUID: UUID =
            UUID.fromString("00001802-0000-1000-8000-00805f9b34fb")
        private val ALERT_LEVEL_CHAR_UUID: UUID =
            UUID.fromString("00002a06-0000-1000-8000-00805f9b34fb")
        private val ALERT_NOTIFICATION_SERVICE_UUID: UUID =
            UUID.fromString("00001811-0000-1000-8000-00805f9b34fb")
        private val NEW_ALERT_CHAR_UUID: UUID =
            UUID.fromString("00002a46-0000-1000-8000-00805f9b34fb")

        private const val LEGACY_WATCH_HAPTIC_CHANNEL_ID = "alvorada_watch_haptic_channel"
        private const val WATCH_HAPTIC_CHANNEL_ID = "alvorada_watch_haptic_v2"
        private const val WATCH_HAPTIC_NOTIFICATION_ID = 909

        fun looksLikeSmartwatchName(name: String): Boolean {
            val lower = name.lowercase()
            val keywords = listOf(
                "watch", "band", "fit", "garmin", "galaxy", "pixel",
                "amazfit", "bip", "gtr", "gts", "t-rex", "stratos", "zepp",
                "mi ", "xiaomi", "redmi", "mibro", "haylou", "colmi", "zeblaze",
                "huawei", "honor", "polar", "coros", "ticwatch", "fossil",
                "suunto", "oneplus", "whoop", "oura", "fitbit", "versa", "sense",
                "charge", "venu", "fenix", "forerunner", "instinct", "vivoactive",
                "withings", "mobvoi", "skagen", "cmf", "qcy"
            )
            return keywords.any { it in lower }
        }
    }
}
