package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.AlarmVolumeInfo
import com.example.alarm.SmartwatchStatus
import com.example.alarm.SystemReliabilityStatus
import com.example.alarm.WatchAvailability
import com.example.alarm.WatchVibrationResult
import com.example.data.UserPreferences
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnGold
import com.example.ui.theme.HorizonTeal
import com.example.ui.theme.MidnightBorder
import com.example.ui.theme.MidnightDeep
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MoonlitGray
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.SuccessSage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    alarmVolumeInfo: AlarmVolumeInfo,
    reliabilityStatus: SystemReliabilityStatus,
    smartwatchStatus: SmartwatchStatus,
    onToggleSmartwatchSync: (Boolean) -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRefreshWatches: () -> Unit,
    onSelectPreferredWatch: (String, String) -> Unit,
    onTestWatchVibration: ((WatchVibrationResult?) -> Unit) -> Unit,
    onSetSystemAlarmVolumeStep: (Int) -> Unit,
    onToggleOverrideSystemVolume: (Boolean) -> Unit,
    onToggleRestoreSystemVolume: (Boolean) -> Unit,
    onRequestDndAccess: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenFullScreenIntentSettings: () -> Unit,
    onSelectDefaultWindow: (Int) -> Unit,
    onSelectGentleSnooze: (Int) -> Unit,
    onStartDemoSimulation: () -> Unit,
    modifier: Modifier = Modifier
) {
    var watchTestFeedback by remember { mutableStateOf<String?>(null) }
    var watchTesting by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = StarlightWhite
                )
            }

            // Smartwatch Integration Card ("quando possível")
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(
                        1.dp,
                        if (preferences.smartwatchSyncEnabled && smartwatchStatus.canSendVibration) {
                            HorizonTeal.copy(alpha = 0.6f)
                        } else {
                            MidnightBorder
                        }
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Watch,
                                    contentDescription = null,
                                    tint = HorizonTeal
                                )
                                Column {
                                    Text(
                                        text = "Smartwatch & Vibração no Pulso",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = StarlightWhite
                                    )
                                    Text(
                                        text = "Envia pulsos de vibração ao relógio durante os alarmes quando disponível.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MoonlitGray
                                    )
                                }
                            }
                            Switch(
                                checked = preferences.smartwatchSyncEnabled,
                                onCheckedChange = onToggleSmartwatchSync,
                                modifier = Modifier.testTag("smartwatch_sync_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MidnightDeep,
                                    checkedTrackColor = HorizonTeal,
                                    uncheckedTrackColor = MidnightElevated
                                )
                            )
                        }

                        if (preferences.smartwatchSyncEnabled) {
                            val statusText = when (smartwatchStatus.availability) {
                                WatchAvailability.NO_BLUETOOTH_HARDWARE ->
                                    "Aparelho sem suporte a Bluetooth. Os alarmes tocarão normalmente no celular."
                                WatchAvailability.MISSING_PERMISSION ->
                                    "Autorize o acesso a dispositivos próximos para detectar seu smartwatch pareado."
                                WatchAvailability.BLUETOOTH_OFF ->
                                    "Bluetooth desligado. O comando ao relógio será enviado automaticamente quando estiver ligado."
                                WatchAvailability.NO_WATCH_PAIRED ->
                                    "Nenhum smartwatch detectado no momento. Pareie seu relógio nas configurações do Android."
                                WatchAvailability.READY -> {
                                    val w = smartwatchStatus.activeWatch!!
                                    val conn = if (w.isConnected) "Conectado (GATT ativo)" else "Pareado no Bluetooth"
                                    "Alvo: ${w.name} • $conn"
                                }
                            }

                            Surface(
                                color = MidnightElevated,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bluetooth,
                                            contentDescription = null,
                                            tint = if (smartwatchStatus.canSendVibration) HorizonTeal else DawnAmber,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (smartwatchStatus.canSendVibration) StarlightWhite else MoonlitGray
                                        )
                                    }
                                    IconButton(
                                        onClick = onRefreshWatches,
                                        modifier = Modifier.testTag("refresh_watches_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Atualizar smartwatches",
                                            tint = MoonlitGray
                                        )
                                    }
                                }
                            }

                            if (smartwatchStatus.availability == WatchAvailability.MISSING_PERMISSION) {
                                OutlinedButton(
                                    onClick = onRequestBluetoothPermission,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("grant_bluetooth_button"),
                                    border = BorderStroke(1.dp, HorizonTeal)
                                ) {
                                    Text(
                                        text = "Permitir dispositivos próximos",
                                        color = HorizonTeal
                                    )
                                }
                            }

                            if (!smartwatchStatus.hasNotificationPermission) {
                                OutlinedButton(
                                    onClick = onRequestNotificationPermission,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("grant_watch_notifications_button"),
                                    border = BorderStroke(1.dp, DawnAmber)
                                ) {
                                    Text(
                                        text = "Permitir notificações para ponte com o relógio",
                                        color = DawnAmber
                                    )
                                }
                            }

                            if (smartwatchStatus.availableWatches.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Dispositivo alvo",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MoonlitGray
                                    )
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val autoSelected = preferences.preferredWatchAddress.isBlank()
                                        FilterChip(
                                            selected = autoSelected,
                                            onClick = { onSelectPreferredWatch("", "") },
                                            label = { Text("Automático") },
                                            modifier = Modifier.height(48.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = HorizonTeal,
                                                selectedLabelColor = MidnightDeep,
                                                containerColor = MidnightDeep,
                                                labelColor = MoonlitGray
                                            )
                                        )
                                        smartwatchStatus.availableWatches.take(10).forEach { device ->
                                            val selected = preferences.preferredWatchAddress == device.address
                                            FilterChip(
                                                selected = selected,
                                                onClick = { onSelectPreferredWatch(device.address, device.name) },
                                                label = { Text(device.name, maxLines = 1) },
                                                modifier = Modifier.height(48.dp),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = HorizonTeal,
                                                    selectedLabelColor = MidnightDeep,
                                                    containerColor = MidnightDeep,
                                                    labelColor = MoonlitGray
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    watchTesting = true
                                    watchTestFeedback = "Tentando conexão BLE e ponte de notificação..."
                                    onTestWatchVibration { result ->
                                        watchTesting = false
                                        watchTestFeedback = when {
                                            result == null ->
                                                "Smartwatch indisponível ou Bluetooth desconectado."
                                            result.bleGattSent && result.notificationSent ->
                                                "Vibração direta via Bluetooth LE + ponte de notificação enviadas para ${result.watchName}!"
                                            result.bleGattSent ->
                                                "Comando direto via Bluetooth LE enviado para ${result.watchName}!"
                                            result.notificationSent ->
                                                "Ponte de notificação enviada para ${result.watchName}. Este modelo não aceitou comando direto BLE (0x1802/0x1811); ative as notificações do Alvorada no app do relógio (Galaxy Wearable, Zepp, Mi Fitness, Garmin ou Wear OS) e teste com a tela do celular apagada."
                                            !result.notificationsEnabled ->
                                                "O relógio não respondeu ao BLE direto e as notificações do Alvorada estão bloqueadas. Libere as notificações acima."
                                            else ->
                                                "Não foi possível enviar vibração para ${result.watchName}. Verifique se ele está conectado no app do relógio."
                                        }
                                    }
                                },
                                enabled = smartwatchStatus.canSendVibration && !watchTesting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("test_watch_vibration_button"),
                                border = BorderStroke(
                                    1.dp,
                                    if (smartwatchStatus.canSendVibration) HorizonTeal else MidnightBorder
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Vibration,
                                    contentDescription = null,
                                    tint = if (smartwatchStatus.canSendVibration) HorizonTeal else MoonlitGray,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (watchTesting) "Testando conexão com relógio..." else "Testar vibração no relógio",
                                    color = if (smartwatchStatus.canSendVibration) HorizonTeal else MoonlitGray
                                )
                            }

                            if (watchTestFeedback != null) {
                                Text(
                                    text = watchTestFeedback!!,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = HorizonTeal
                                )
                            }

                            Text(
                                text = "Dica: relógios como Galaxy Watch, Wear OS, Amazfit (Zepp), Xiaomi (Mi Fitness) e Garmin só vibram por ponte se o Alvorada estiver liberado nas notificações do app do relógio (e muitos silenciam alertas enquanto a tela do celular está ligada).",
                                style = MaterialTheme.typography.labelMedium,
                                color = MoonlitGray
                            )
                        }
                    }
                }
            }

            // Reliability & Anti-Kill Diagnostics Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(
                        1.dp,
                        if (reliabilityStatus.allCriticalAlarmChecksOk) HorizonTeal.copy(alpha = 0.5f) else DawnAmber.copy(alpha = 0.5f)
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (reliabilityStatus.allCriticalAlarmChecksOk) SuccessSage else DawnAmber
                            )
                            Column {
                                Text(
                                    text = "Diagnóstico de Confiabilidade",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite
                                )
                                Text(
                                    text = "Alarme principal + alarme reserva automático no horário alvo.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MoonlitGray
                                )
                            }
                        }

                        ReliabilityRow(
                            label = "Otimização de bateria desativada",
                            ok = reliabilityStatus.batteryOptimizationIgnored,
                            actionLabel = "Ajustar",
                            onAction = onOpenBatterySettings
                        )

                        ReliabilityRow(
                            label = "Alarmes exatos permitidos",
                            ok = reliabilityStatus.exactAlarmsGranted,
                            actionLabel = "Permitir",
                            onAction = onOpenExactAlarmSettings
                        )

                        ReliabilityRow(
                            label = "Acesso ao modo Não Perturbe",
                            ok = reliabilityStatus.dndPolicyAccessGranted,
                            actionLabel = "Liberar",
                            onAction = onRequestDndAccess
                        )

                        ReliabilityRow(
                            label = "Tela cheia na tela bloqueada",
                            ok = reliabilityStatus.fullScreenIntentGranted,
                            actionLabel = "Liberar",
                            onAction = onOpenFullScreenIntentSettings
                        )
                    }
                }
            }

            // System Alarm Volume Control Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, MidnightBorder),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = DawnAmber
                            )
                            Text(
                                text = stringResource(R.string.settings_system_volume_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = StarlightWhite
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_override_volume_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite
                                )
                                Text(
                                    text = stringResource(R.string.settings_override_volume_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MoonlitGray
                                )
                            }
                            Switch(
                                checked = preferences.overrideSystemAlarmVolume,
                                onCheckedChange = onToggleOverrideSystemVolume,
                                modifier = Modifier.testTag("override_system_volume_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MidnightDeep,
                                    checkedTrackColor = DawnAmber,
                                    uncheckedTrackColor = MidnightElevated
                                )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_restore_volume_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite
                                )
                                Text(
                                    text = stringResource(R.string.settings_restore_volume_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MoonlitGray
                                )
                            }
                            Switch(
                                checked = preferences.restoreSystemVolumeAfterWake,
                                onCheckedChange = onToggleRestoreSystemVolume,
                                modifier = Modifier.testTag("restore_system_volume_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MidnightDeep,
                                    checkedTrackColor = HorizonTeal,
                                    uncheckedTrackColor = MidnightElevated
                                )
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Volume atual do alarme no aparelho",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MoonlitGray
                                )
                                Text(
                                    text = "${alarmVolumeInfo.currentStep}/${alarmVolumeInfo.maxStep} (${alarmVolumeInfo.currentPercent}%)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = DawnAmber
                                )
                            }
                            Slider(
                                value = alarmVolumeInfo.currentStep.toFloat(),
                                onValueChange = { onSetSystemAlarmVolumeStep(it.toInt()) },
                                valueRange = alarmVolumeInfo.minStep.toFloat()..alarmVolumeInfo.maxStep.toFloat(),
                                steps = (alarmVolumeInfo.maxStep - alarmVolumeInfo.minStep - 1).coerceAtLeast(0),
                                modifier = Modifier.testTag("system_alarm_volume_slider"),
                                colors = SliderDefaults.colors(
                                    thumbColor = DawnAmber,
                                    activeTrackColor = DawnAmber,
                                    inactiveTrackColor = MidnightElevated
                                )
                            )
                        }

                        if (!alarmVolumeInfo.hasDndPolicyAccess) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MidnightElevated),
                                border = BorderStroke(1.dp, DawnAmber.copy(alpha = 0.4f)),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DoNotDisturbOn,
                                        contentDescription = null,
                                        tint = DawnAmber
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.settings_dnd_title),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = StarlightWhite
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_dnd_desc),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MoonlitGray
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onRequestDndAccess,
                                        modifier = Modifier.height(48.dp).testTag("grant_dnd_access_button"),
                                        border = BorderStroke(1.dp, DawnAmber)
                                    ) {
                                        Text(text = stringResource(R.string.action_configure), color = DawnAmber)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, MidnightBorder),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_default_window),
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(15, 20, 30, 45).forEach { mins ->
                                val selected = preferences.defaultWindowMinutes == mins
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectDefaultWindow(mins) },
                                    label = { Text("$mins min", maxLines = 1) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("default_window_$mins"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DawnAmber,
                                        selectedLabelColor = MidnightDeep,
                                        containerColor = MidnightDeep,
                                        labelColor = MoonlitGray
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stringResource(R.string.settings_gentle_snooze),
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(3, 5, 10).forEach { mins ->
                                val selected = preferences.gentleSnoozeMinutes == mins
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectGentleSnooze(mins) },
                                    label = { Text("$mins min", maxLines = 1) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("snooze_chip_$mins"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HorizonTeal,
                                        selectedLabelColor = MidnightDeep,
                                        containerColor = MidnightDeep,
                                        labelColor = MoonlitGray
                                    )
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DawnAmber.copy(alpha = 0.10f)),
                    border = BorderStroke(1.dp, DawnAmber.copy(alpha = 0.35f)),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = DawnGold
                            )
                            Text(
                                text = stringResource(R.string.settings_sleep_cycle_tip),
                                style = MaterialTheme.typography.titleMedium,
                                color = DawnGold
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_sleep_cycle_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StarlightWhite.copy(alpha = 0.9f)
                        )
                        Button(
                            onClick = onStartDemoSimulation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_demo_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DawnAmber,
                                contentColor = MidnightDeep
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.settings_demo_cta),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReliabilityRow(
    label: String,
    ok: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (ok) SuccessSage else DawnAmber,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = StarlightWhite
            )
        }
        if (!ok) {
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier.height(48.dp),
                border = BorderStroke(1.dp, DawnAmber)
            ) {
                Text(text = actionLabel, color = DawnAmber)
            }
        } else {
            Text(
                text = "Ativo",
                style = MaterialTheme.typography.labelLarge,
                color = SuccessSage
            )
        }
    }
}
