package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.ActiveWakeState
import com.example.alarm.ProgressiveVolumeCurve
import com.example.data.AlarmEntity
import com.example.data.DayMask
import com.example.ui.AlarmsUiState
import com.example.ui.components.ProgressiveCurveCanvas
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnCoral
import com.example.ui.theme.DawnGold
import com.example.ui.theme.DimSlate
import com.example.ui.theme.HorizonTeal
import com.example.ui.theme.MidnightBorder
import com.example.ui.theme.MidnightDeep
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MoonlitGray
import com.example.ui.theme.StarlightWhite

@Composable
fun AlarmsHomeScreen(
    uiState: AlarmsUiState,
    activeWakeState: ActiveWakeState?,
    needsNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenFullScreenIntentSettings: () -> Unit,
    onToggleAlarm: (AlarmEntity, Boolean) -> Unit,
    onEditAlarm: (Long) -> Unit,
    onSimulateAlarm: (AlarmEntity) -> Unit,
    onOpenActiveWake: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HomeHeader()
            }

            if (activeWakeState != null) {
                item {
                    ActiveWakeBanner(
                        state = activeWakeState,
                        onOpenActiveWake = onOpenActiveWake
                    )
                }
            }

            if (needsNotificationPermission) {
                item {
                    PermissionBannerCard(
                        title = stringResource(R.string.permission_notifications_title),
                        body = stringResource(R.string.permission_notifications_body),
                        ctaText = stringResource(R.string.action_allow),
                        tag = "grant_notifications_button",
                        onClick = onRequestNotificationPermission
                    )
                }
            }

            if (!uiState.canScheduleExactAlarms) {
                item {
                    PermissionBannerCard(
                        title = stringResource(R.string.permission_exact_alarm_title),
                        body = stringResource(R.string.permission_exact_alarm_body),
                        ctaText = stringResource(R.string.action_configure),
                        tag = "grant_exact_alarm_button",
                        onClick = onRequestExactAlarmPermission
                    )
                }
            }

            if (!uiState.reliabilityStatus.batteryOptimizationIgnored) {
                item {
                    PermissionBannerCard(
                        title = "Proteger contra suspensão da bateria",
                        body = "Desative a otimização de bateria para o Alvorada para impedir que o sistema encerre o despertador à noite.",
                        ctaText = stringResource(R.string.action_configure),
                        tag = "grant_battery_exempt_button",
                        onClick = onOpenBatterySettings
                    )
                }
            }

            if (!uiState.reliabilityStatus.fullScreenIntentGranted) {
                item {
                    PermissionBannerCard(
                        title = "Exibir despertar na tela bloqueada",
                        body = "No Android 14+, autorize a tela cheia para o Alvorada abrir automaticamente mesmo com o celular bloqueado.",
                        ctaText = stringResource(R.string.action_configure),
                        tag = "grant_fullscreen_intent_button",
                        onClick = onOpenFullScreenIntentSettings
                    )
                }
            }

            item {
                val watchName = if (uiState.preferences.smartwatchSyncEnabled && uiState.smartwatchStatus.canSendVibration) {
                    uiState.smartwatchStatus.activeWatch?.name
                } else {
                    null
                }
                NextAlarmHeroCard(
                    alarm = uiState.nextEnabledAlarm,
                    nextTriggerMillis = uiState.nextTriggerMillis,
                    nextTargetMillis = uiState.nextTargetMillis,
                    connectedWatchName = watchName,
                    onSimulateAlarm = onSimulateAlarm,
                    onEditAlarm = onEditAlarm
                )
            }

            if (uiState.alarms.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Seus alarmes",
                            style = MaterialTheme.typography.titleLarge,
                            color = StarlightWhite
                        )
                        Text(
                            text = "${uiState.alarms.count { it.isEnabled }} ativo(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MoonlitGray
                        )
                    }
                }

                items(uiState.alarms, key = { it.id }) { alarm ->
                    AlarmListItemCard(
                        alarm = alarm,
                        onToggle = { enabled -> onToggleAlarm(alarm, enabled) },
                        onClick = { onEditAlarm(alarm.id) },
                        onSimulate = { onSimulateAlarm(alarm) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = StarlightWhite
            )
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MoonlitGray
            )
        }
        Surface(
            color = DawnAmber.copy(alpha = 0.14f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, DawnAmber.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbTwilight,
                    contentDescription = null,
                    tint = DawnAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "30 min",
                    style = MaterialTheme.typography.labelLarge,
                    color = DawnGold
                )
            }
        }
    }
}

@Composable
private fun ActiveWakeBanner(
    state: ActiveWakeState,
    onOpenActiveWake: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DawnCoral.copy(alpha = 0.22f)),
        border = BorderStroke(1.dp, DawnAmber.copy(alpha = 0.65f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenActiveWake)
            .testTag("active_wake_banner")
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = DawnAmber,
                    modifier = Modifier.size(28.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.active_wake_banner_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite
                    )
                    Text(
                        text = "Minuto ${state.simulatedElapsedMinutes}/${state.windowMinutes} • Volume ${state.currentVolumePercent}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DawnGold
                    )
                }
            }
            FilledTonalButton(
                onClick = onOpenActiveWake,
                modifier = Modifier.height(48.dp)
            ) {
                Text(text = "Abrir")
            }
        }
    }
}

@Composable
private fun PermissionBannerCard(
    title: String,
    body: String,
    ctaText: String,
    tag: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightElevated),
        border = BorderStroke(1.dp, DawnAmber.copy(alpha = 0.4f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = DawnAmber,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = StarlightWhite)
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = MoonlitGray)
            }
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier
                    .height(48.dp)
                    .testTag(tag),
                border = BorderStroke(1.dp, DawnAmber)
            ) {
                Text(text = ctaText, color = DawnAmber)
            }
        }
    }
}

@Composable
private fun NextAlarmHeroCard(
    alarm: AlarmEntity?,
    nextTriggerMillis: Long?,
    nextTargetMillis: Long?,
    connectedWatchName: String?,
    onSimulateAlarm: (AlarmEntity) -> Unit,
    onEditAlarm: (Long) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, MidnightBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_dawn_horizon_1797117810540),
                    contentDescription = stringResource(R.string.next_alarm_title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MidnightDeep.copy(alpha = 0.25f),
                                    MidnightSurface.copy(alpha = 0.94f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = if (alarm != null) stringResource(R.string.next_alarm_title) else stringResource(R.string.no_active_alarm_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = DawnGold
                    )
                    if (alarm != null && nextTriggerMillis != null && nextTargetMillis != null) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = alarm.formattedTargetTime(),
                                style = MaterialTheme.typography.displayMedium,
                                color = StarlightWhite
                            )
                            Text(
                                text = "Início ${alarm.formattedWindowStartTime()} • ${ProgressiveVolumeCurve.formatDurationUntil(nextTriggerMillis)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StarlightWhite.copy(alpha = 0.85f),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.no_active_alarm_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MoonlitGray
                        )
                    }
                }
            }

            if (alarm != null) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = alarm.label.ifBlank { "Despertar Suave" },
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )
                        Surface(
                            color = HorizonTeal.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.window_badge_format,
                                    alarm.windowMinutes,
                                    alarm.formattedWindowStartTime(),
                                    alarm.formattedTargetTime()
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = HorizonTeal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    ProgressiveCurveCanvas(
                        windowStartLabel = alarm.formattedWindowStartTime(),
                        targetTimeLabel = alarm.formattedTargetTime(),
                        maxVolumePercent = alarm.maxVolumePercent
                    )

                    if (connectedWatchName != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Watch,
                                contentDescription = null,
                                tint = HorizonTeal,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "$connectedWatchName • Vibração no pulso pronta",
                                style = MaterialTheme.typography.labelMedium,
                                color = HorizonTeal
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onSimulateAlarm(alarm) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hero_simulate_button"),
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
                                text = stringResource(R.string.test_wake_now),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = { onEditAlarm(alarm.id) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("hero_edit_button"),
                            border = BorderStroke(1.dp, MidnightBorder)
                        ) {
                            Text(text = "Ajustar", color = StarlightWhite)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmListItemCard(
    alarm: AlarmEntity,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    onSimulate: () -> Unit
) {
    val containerColor = if (alarm.isEnabled) MidnightSurface else MidnightSurface.copy(alpha = 0.55f)
    val borderColor = if (alarm.isEnabled) MidnightBorder else DimSlate.copy(alpha = 0.2f)

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("alarm_card_${alarm.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = alarm.formattedTargetTime(),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (alarm.isEnabled) StarlightWhite else DimSlate
                        )
                        Text(
                            text = "${alarm.formattedWindowStartTime()} → ${alarm.formattedTargetTime()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (alarm.isEnabled) DawnAmber else DimSlate,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }

                    Text(
                        text = "${alarm.label.ifBlank { "Despertar Suave" }} • ${DayMask.formatDays(alarm.repeatDaysBitmask)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (alarm.isEnabled) MoonlitGray else DimSlate
                    )
                }

                Switch(
                    checked = alarm.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("alarm_switch_${alarm.id}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MidnightDeep,
                        checkedTrackColor = DawnAmber,
                        uncheckedThumbColor = MoonlitGray,
                        uncheckedTrackColor = MidnightElevated
                    )
                )
            }

            AnimatedVisibility(
                visible = alarm.isEnabled,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = HorizonTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Janela ${alarm.windowMinutes} min • ${stringResource(alarm.challengeType.titleRes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MoonlitGray
                        )
                    }

                    Surface(
                        color = MidnightElevated,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .clickable(onClick = onSimulate)
                            .testTag("simulate_alarm_${alarm.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.test_wake_now),
                                tint = DawnAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Simular",
                                style = MaterialTheme.typography.labelMedium,
                                color = DawnAmber
                            )
                        }
                    }
                }
            }
        }
    }
}
