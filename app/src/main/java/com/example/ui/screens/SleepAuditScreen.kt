package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SleepSessionEntity
import com.example.data.SleepSoundEventEntity
import com.example.sleep.ActiveSleepAuditState
import com.example.sleep.SleepInductorSound
import com.example.sleep.SleepInductorState
import com.example.sleep.SleepSoundCategory
import com.example.ui.components.SleepEventGraphicBadge
import com.example.ui.components.accentColor
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnCoral
import com.example.ui.theme.DawnGold
import com.example.ui.theme.DimSlate
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HorizonTeal
import com.example.ui.theme.MidnightBorder
import com.example.ui.theme.MidnightDeep
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MoonlitGray
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.SuccessSage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow

@Composable
fun SleepAuditScreen(
    activeAudit: ActiveSleepAuditState?,
    sleepSessions: List<SleepSessionEntity>,
    inductorState: SleepInductorState,
    playingClipPath: String?,
    hasMicPermission: Boolean,
    hasMicHardware: Boolean,
    batteryPercent: Int,
    isCharging: Boolean,
    observeSessionEvents: (Long) -> Flow<List<SleepSoundEventEntity>>,
    onRequestMicPermissionAndStart: () -> Unit,
    onStartAudit: () -> Unit,
    onStopAudit: () -> Unit,
    onStartInductor: (SleepInductorSound, Float) -> Unit,
    onUpdateInductorVolume: (Float) -> Unit,
    onStopInductor: () -> Unit,
    onTogglePlayClip: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPlacementDialog by remember { mutableStateOf(false) }

    if (showPlacementDialog) {
        SleepPlacementGuideDialog(
            isCharging = isCharging,
            batteryPercent = batteryPercent,
            onConfirm = {
                showPlacementGuideConfirm(
                    hasMicPermission = hasMicPermission,
                    onStartAudit = onStartAudit,
                    onRequestMicPermissionAndStart = onRequestMicPermissionAndStart
                )
                showPlacementDialog = false
            },
            onDismiss = { showPlacementDialog = false }
        )
    }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sleep_audit_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = StarlightWhite
                        )
                        Text(
                            text = stringResource(R.string.sleep_audit_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MoonlitGray
                        )
                    }
                    if (sleepSessions.isNotEmpty()) {
                        TextButton(
                            onClick = onClearHistory,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("clear_sleep_audit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = MoonlitGray,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Limpar",
                                color = MoonlitGray,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                    }
                }
            }

            item {
                if (activeAudit?.isMonitoring == true) {
                    LiveSleepMonitorCard(
                        state = activeAudit,
                        playingClipPath = playingClipPath,
                        onTogglePlayClip = onTogglePlayClip,
                        onStopInductorNow = onStopInductor,
                        onStopAudit = onStopAudit
                    )
                } else {
                    StartSleepAuditCard(
                        hasMicPermission = hasMicPermission,
                        hasMicHardware = hasMicHardware,
                        permissionError = activeAudit?.permissionError == true,
                        hardwareError = activeAudit?.hardwareError == true,
                        batteryPercent = batteryPercent,
                        isCharging = isCharging,
                        inductorPlaying = inductorState.isPlaying,
                        inductorRemainingSeconds = inductorState.remainingSeconds,
                        onStartClick = {
                            // Mandatory illustrated charger + bedside placement prompt every time Sleep Audit starts
                            showPlacementDialog = true
                        }
                    )
                }
            }

            item {
                SleepInductorCard(
                    state = inductorState,
                    onStartInductor = onStartInductor,
                    onUpdateVolume = onUpdateInductorVolume,
                    onStopInductor = onStopInductor
                )
            }

            if (sleepSessions.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                        border = BorderStroke(1.dp, MidnightBorder),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NightlightRound,
                                contentDescription = null,
                                tint = HorizonTeal,
                                modifier = Modifier.size(42.dp)
                            )
                            Text(
                                text = stringResource(R.string.sleep_audit_empty_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = StarlightWhite,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.sleep_audit_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MoonlitGray,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                item {
                    Text(
                        text = "Noites auditadas",
                        style = MaterialTheme.typography.titleLarge,
                        color = StarlightWhite
                    )
                }

                items(sleepSessions, key = { it.id }) { session ->
                    SleepSessionHistoryCard(
                        session = session,
                        playingClipPath = playingClipPath,
                        onTogglePlayClip = onTogglePlayClip,
                        observeEvents = observeSessionEvents
                    )
                }
            }
        }
    }
}

private inline fun showPlacementGuideConfirm(
    hasMicPermission: Boolean,
    onStartAudit: () -> Unit,
    onRequestMicPermissionAndStart: () -> Unit
) {
    if (hasMicPermission) {
        onStartAudit()
    } else {
        onRequestMicPermissionAndStart()
    }
}

@Composable
private fun SleepPlacementGuideDialog(
    isCharging: Boolean,
    batteryPercent: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MidnightSurface,
        titleContentColor = StarlightWhite,
        textContentColor = MoonlitGray,
        title = {
            Text(
                text = stringResource(R.string.sleep_placement_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = StarlightWhite
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BedsideChargerIllustration(
                    isCharging = isCharging,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                )

                Surface(
                    color = MidnightElevated,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(
                        1.dp,
                        if (isCharging) SuccessSage.copy(alpha = 0.55f) else DawnAmber.copy(alpha = 0.55f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (isCharging) SuccessSage else DawnAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.sleep_placement_charger_title) +
                                    if (isCharging) " (Conectado • $batteryPercent%)" else " (Agora: $batteryPercent%)",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isCharging) SuccessSage else DawnAmber
                            )
                            Text(
                                text = stringResource(R.string.sleep_placement_charger_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MoonlitGray
                            )
                        }
                    }
                }

                Surface(
                    color = MidnightElevated,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, HorizonTeal.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hearing,
                            contentDescription = null,
                            tint = HorizonTeal,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.sleep_placement_bedside_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = StarlightWhite
                            )
                            Text(
                                text = stringResource(R.string.sleep_placement_bedside_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MoonlitGray
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_sleep_placement_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonTeal,
                    contentColor = MidnightDeep
                )
            ) {
                Text(
                    text = stringResource(R.string.sleep_placement_confirm),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = stringResource(R.string.sleep_placement_cancel),
                    color = MoonlitGray
                )
            }
        }
    )
}

@Composable
private fun BedsideChargerIllustration(
    isCharging: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MidnightDeep,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MidnightBorder),
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val w = size.width
            val h = size.height
            val floorY = h * 0.86f

            // Subtle night sky backdrop glow
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF14182E), MidnightDeep)
                )
            )

            // Crescent moon top-left
            val moonCenter = Offset(w * 0.14f, h * 0.22f)
            drawCircle(color = DawnGold.copy(alpha = 0.85f), radius = 14f, center = moonCenter)
            drawCircle(color = Color(0xFF14182E), radius = 12f, center = Offset(moonCenter.x + 6f, moonCenter.y - 3f))

            // Floor line
            drawLine(
                color = DimSlate.copy(alpha = 0.45f),
                start = Offset(w * 0.04f, floorY),
                end = Offset(w * 0.96f, floorY),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )

            // Bed on the left side (0.08w .. 0.48w)
            val bedLeft = w * 0.08f
            val bedWidth = w * 0.40f
            // Headboard
            drawRoundRect(
                color = Color(0xFF2B3252),
                topLeft = Offset(bedLeft, floorY - h * 0.34f),
                size = Size(w * 0.035f, h * 0.34f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            // Mattress & blanket
            drawRoundRect(
                color = Color(0xFF334168),
                topLeft = Offset(bedLeft + w * 0.03f, floorY - h * 0.18f),
                size = Size(bedWidth - w * 0.03f, h * 0.13f),
                cornerRadius = CornerRadius(10f, 10f)
            )
            // Pillow
            drawRoundRect(
                color = StarlightWhite.copy(alpha = 0.85f),
                topLeft = Offset(bedLeft + w * 0.05f, floorY - h * 0.25f),
                size = Size(w * 0.10f, h * 0.08f),
                cornerRadius = CornerRadius(8f, 8f)
            )
            // Bed legs
            drawRect(color = Color(0xFF232842), topLeft = Offset(bedLeft + bedWidth - 10f, floorY - h * 0.06f), size = Size(8f, h * 0.06f))

            // Nightstand next to bed (0.55w .. 0.75w)
            val standLeft = w * 0.56f
            val standW = w * 0.18f
            val standH = h * 0.26f
            drawRoundRect(
                color = Color(0xFF282F4D),
                topLeft = Offset(standLeft, floorY - standH),
                size = Size(standW, standH),
                cornerRadius = CornerRadius(8f, 8f)
            )
            // Drawer handle
            drawLine(
                color = MoonlitGray.copy(alpha = 0.55f),
                start = Offset(standLeft + standW * 0.35f, floorY - standH * 0.65f),
                end = Offset(standLeft + standW * 0.65f, floorY - standH * 0.65f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )

            // Smartphone resting near bed on nightstand
            val phoneW = w * 0.075f
            val phoneH = h * 0.24f
            val phoneLeft = standLeft + (standW - phoneW) * 0.5f
            val phoneTop = floorY - standH - phoneH - 2f
            drawRoundRect(
                color = Color(0xFF101526),
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(8f, 8f)
            )
            drawRoundRect(
                color = HorizonTeal.copy(alpha = 0.6f),
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(width = 2.5f)
            )

            // Charging lightning bolt inside phone screen
            val boltTint = if (isCharging) SuccessSage else DawnAmber
            val cx = phoneLeft + phoneW * 0.5f
            val cy = phoneTop + phoneH * 0.5f
            val boltPath = Path().apply {
                moveTo(cx + 2f, cy - 12f)
                lineTo(cx - 7f, cy + 1f)
                lineTo(cx, cy + 1f)
                lineTo(cx - 3f, cy + 12f)
                lineTo(cx + 7f, cy - 1f)
                lineTo(cx, cy - 1f)
                close()
            }
            drawPath(path = boltPath, color = boltTint)

            // Charger cable from phone base to wall socket on far right (0.87w)
            val outletCenter = Offset(w * 0.88f, floorY - h * 0.20f)
            val cablePath = Path().apply {
                moveTo(cx, phoneTop + phoneH)
                cubicTo(
                    cx, floorY - h * 0.04f,
                    outletCenter.x - w * 0.08f, floorY - h * 0.03f,
                    outletCenter.x, outletCenter.y + 8f
                )
            }
            drawPath(
                path = cablePath,
                color = boltTint.copy(alpha = 0.85f),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )

            // Wall power outlet box
            drawRoundRect(
                color = Color(0xFF31395C),
                topLeft = Offset(outletCenter.x - 12f, outletCenter.y - 14f),
                size = Size(24f, 28f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawCircle(color = boltTint, radius = 3.5f, center = Offset(outletCenter.x - 4f, outletCenter.y - 3f))
            drawCircle(color = boltTint, radius = 3.5f, center = Offset(outletCenter.x + 4f, outletCenter.y - 3f))

            // Acoustic capture arcs bridging bed pillow <-> phone mic
            val waveOrigin = Offset(phoneLeft - 4f, phoneTop + phoneH * 0.45f)
            listOf(22f, 38f, 54f).forEachIndexed { idx, radius ->
                drawArc(
                    color = HorizonTeal.copy(alpha = 0.70f - idx * 0.18f),
                    startAngle = 140f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = Offset(waveOrigin.x - radius, waveOrigin.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                )
            }
        }
    }
}

@Composable
private fun SleepInductorCard(
    state: SleepInductorState,
    onStartInductor: (SleepInductorSound, Float) -> Unit,
    onUpdateVolume: (Float) -> Unit,
    onStopInductor: () -> Unit
) {
    var selectedSound by remember(state.sound, state.isPlaying) {
        mutableStateOf(state.sound)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(
            width = if (state.isPlaying) 1.5.dp else 1.dp,
            color = if (state.isPlaying) DawnAmber.copy(alpha = 0.75f) else MidnightBorder
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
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
                    Surface(
                        color = DawnAmber.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Spa,
                                contentDescription = null,
                                tint = DawnAmber
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.inductor_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )
                        Text(
                            text = stringResource(R.string.inductor_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MoonlitGray
                        )
                    }
                }
                if (state.isPlaying) {
                    Surface(
                        color = DawnAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = formatElapsed(state.remainingSeconds),
                            style = MaterialTheme.typography.labelLarge,
                            color = DawnGold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepInductorSound.entries.forEach { soundOption ->
                    val isSelected = selectedSound == soundOption
                    val isPlayingThis = state.isPlaying && state.sound == soundOption
                    Surface(
                        onClick = {
                            selectedSound = soundOption
                            if (state.isPlaying) {
                                onStartInductor(soundOption, state.volumeFraction)
                            }
                        },
                        color = if (isSelected) MidnightElevated else MidnightDeep.copy(alpha = 0.65f),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = when {
                                isPlayingThis -> DawnAmber
                                isSelected -> HorizonTeal
                                else -> MidnightBorder
                            }
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("inductor_option_${soundOption.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlayingThis) Icons.Rounded.GraphicEq else Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = when {
                                    isPlayingThis -> DawnAmber
                                    isSelected -> HorizonTeal
                                    else -> MoonlitGray
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(soundOption.titleRes),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = StarlightWhite,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Surface(
                                        color = MidnightSurface,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = soundOption.scienceBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isPlayingThis) DawnGold else HorizonTeal,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(soundOption.descRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MoonlitGray
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isPlayingThis) DawnAmber else HorizonTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = MoonlitGray,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Intensidade do som indutor",
                            style = MaterialTheme.typography.labelMedium,
                            color = MoonlitGray
                        )
                    }
                    Text(
                        text = "${(state.volumeFraction * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = DawnAmber
                    )
                }
                Slider(
                    value = state.volumeFraction,
                    onValueChange = onUpdateVolume,
                    valueRange = 0.15f..1.0f,
                    modifier = Modifier.testTag("sleep_inductor_volume_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = DawnAmber,
                        activeTrackColor = DawnAmber,
                        inactiveTrackColor = MidnightElevated
                    )
                )
            }

            if (state.isPlaying) {
                val progress = if (state.durationSeconds > 0L) {
                    (state.elapsedSeconds.toFloat() / state.durationSeconds.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = DawnAmber,
                    trackColor = MidnightElevated
                )
                Button(
                    onClick = onStopInductor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("stop_sleep_inductor_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DawnCoral,
                        contentColor = MidnightDeep
                    )
                ) {
                    Icon(imageVector = Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Parar indutor (${formatElapsed(state.remainingSeconds)} restantes)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = { onStartInductor(selectedSound, state.volumeFraction) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("start_sleep_inductor_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DawnAmber,
                        contentColor = MidnightDeep
                    )
                ) {
                    Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tocar ${stringResource(selectedSound.titleRes)} por 1h",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StartSleepAuditCard(
    hasMicPermission: Boolean,
    hasMicHardware: Boolean,
    permissionError: Boolean,
    hardwareError: Boolean,
    batteryPercent: Int,
    isCharging: Boolean,
    inductorPlaying: Boolean,
    inductorRemainingSeconds: Long,
    onStartClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, HorizonTeal.copy(alpha = 0.45f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = HorizonTeal.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Hearing,
                            contentDescription = null,
                            tint = HorizonTeal
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auditoria Acústica • Somente Ruídos",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite
                    )
                    Text(
                        text = "Elimina trechos de silêncio e destaca com gravuras: Ronco, Tosse, Fala ou Adverso.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MoonlitGray
                    )
                }
            }

            // Visual legend of the 4 acoustic signatures
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SleepSoundCategory.entries.forEach { cat ->
                    Surface(
                        color = MidnightElevated,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SleepEventGraphicBadge(category = cat, badgeSize = 34.dp)
                            Text(
                                text = cat.shortLabelPt,
                                style = MaterialTheme.typography.labelSmall,
                                color = StarlightWhite,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (inductorPlaying) {
                Surface(
                    color = DawnAmber.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, DawnAmber.copy(alpha = 0.45f)),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = DawnAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Indutor de sono ativo (${formatElapsed(inductorRemainingSeconds)} restantes): ao iniciar, o microfone aguardará o áudio terminar para evitar interferência.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DawnGold
                        )
                    }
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatteryChargingFull,
                        contentDescription = null,
                        tint = if (isCharging) SuccessSage else DawnAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isCharging) {
                            "No carregador ($batteryPercent%) • Deixe próximo à cama para captar os ruídos."
                        } else {
                            "Bateria: $batteryPercent% • Conecte ao carregador e deixe próximo à cama ao iniciar."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (!isCharging && batteryPercent < 40) DawnAmber else MoonlitGray
                    )
                }
            }

            if (!hasMicHardware || hardwareError) {
                Text(
                    text = "Microfone indisponível neste aparelho. Os alarmes progressivos continuam funcionando normalmente.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DawnCoral
                )
            } else if (!hasMicPermission || permissionError) {
                Text(
                    text = stringResource(R.string.sleep_audit_mic_permission),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DawnAmber
                )
            }

            Button(
                onClick = onStartClick,
                enabled = hasMicHardware,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("start_sleep_audit_button"),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HorizonTeal,
                    contentColor = MidnightDeep
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        !hasMicHardware -> "Microfone ausente"
                        inductorPlaying && hasMicPermission -> "Programar microfone após indutor"
                        hasMicPermission -> stringResource(R.string.sleep_audit_start)
                        else -> "Permitir microfone e iniciar"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun LiveSleepMonitorCard(
    state: ActiveSleepAuditState,
    playingClipPath: String?,
    onTogglePlayClip: (String) -> Unit,
    onStopInductorNow: () -> Unit,
    onStopAudit: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightElevated),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (state.isWaitingForInductor) DawnAmber else HorizonTeal
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (state.isWaitingForInductor) Icons.Rounded.HourglassTop else Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = if (state.isWaitingForInductor) DawnAmber else HorizonTeal
                    )
                    Text(
                        text = if (state.isWaitingForInductor) {
                            "Aguardando indutor terminar"
                        } else {
                            "Auditando (somente ruídos)"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite
                    )
                }
                Surface(
                    color = MidnightDeep,
                    shape = RoundedCornerShape(50)
                ) {
                    val badgeText = if (state.isWaitingForInductor) {
                        "${formatElapsed(state.inductorRemainingSeconds)} • ${state.batteryPercent}%"
                    } else {
                        "${formatElapsed(state.elapsedSeconds)} • ${state.batteryPercent}%"
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.isWaitingForInductor) DawnAmber else HorizonTeal,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            if (state.isWaitingForInductor) {
                Surface(
                    color = DawnAmber.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, DawnAmber.copy(alpha = 0.45f)),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Microfone em espera para evitar interferência",
                            style = MaterialTheme.typography.titleSmall,
                            color = DawnGold
                        )
                        Text(
                            text = "O som indutor (${state.inductorSound?.let { stringResource(it.titleRes) } ?: "ativo"}) está tocando no alto-falante. A captação do microfone iniciará automaticamente assim que os ${formatElapsed(state.inductorRemainingSeconds)} finais encerrarem.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StarlightWhite.copy(alpha = 0.88f)
                        )
                        OutlinedButton(
                            onClick = onStopInductorNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("stop_inductor_start_mic_button"),
                            border = BorderStroke(1.dp, HorizonTeal)
                        ) {
                            Text(
                                text = "Parar indutor e iniciar microfone agora",
                                color = HorizonTeal
                            )
                        }
                    }
                }
            } else {
                Surface(
                    color = MidnightDeep.copy(alpha = 0.72f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(
                        1.dp,
                        if (state.isCharging) SuccessSage.copy(alpha = 0.45f) else DawnAmber.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (state.isCharging) SuccessSage else DawnAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (state.isCharging) {
                                "Carregando (${state.batteryPercent}%) • Trechos silenciosos eliminados"
                            } else {
                                "Conecte o carregador • Trechos silenciosos eliminados"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.isCharging) SuccessSage else DawnAmber
                        )
                    }
                }

                LiveDecibelWaveform(
                    samples = state.recentDbSamples,
                    noiseFloorDb = state.noiseFloorDb,
                    currentDb = state.currentDb
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Atual: ${state.currentDb.toInt()} dB",
                        style = MaterialTheme.typography.labelLarge,
                        color = StarlightWhite
                    )
                    Text(
                        text = "Base do quarto: ${state.noiseFloorDb.toInt()} dB",
                        style = MaterialTheme.typography.labelMedium,
                        color = MoonlitGray
                    )
                    Text(
                        text = "Silêncio: ${state.quietPercent}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = SuccessSage
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AuditCategoryGraphicPill(SleepSoundCategory.RONCO, state.snoreCount, Modifier.weight(1f))
                AuditCategoryGraphicPill(SleepSoundCategory.TOSSE, state.coughCount, Modifier.weight(1f))
                AuditCategoryGraphicPill(SleepSoundCategory.FALA, state.speechCount, Modifier.weight(1f))
                AuditCategoryGraphicPill(SleepSoundCategory.ADVERSO, state.adverseCount, Modifier.weight(1f))
            }

            if (state.recentEvents.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ruídos gerados (silêncios descartados)",
                        style = MaterialTheme.typography.labelMedium,
                        color = DawnAmber
                    )
                    state.recentEvents.take(5).forEach { ev ->
                        SleepNoiseEventRow(
                            category = ev.category,
                            timestampMillis = ev.timestampMillis,
                            peakDb = ev.peakDb,
                            durationMillis = ev.durationMillis,
                            audioClipPath = ev.audioClipPath,
                            isPlayingClip = playingClipPath != null && playingClipPath == ev.audioClipPath,
                            onTogglePlay = { onTogglePlayClip(ev.audioClipPath) }
                        )
                    }
                }
            } else if (!state.isWaitingForInductor) {
                Text(
                    text = "Apenas silêncio no quarto até agora — nenhum ruído importante registrado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MoonlitGray
                )
            }

            Button(
                onClick = onStopAudit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("stop_sleep_audit_button"),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = DawnCoral,
                    contentColor = MidnightDeep
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.isWaitingForInductor) {
                        "Cancelar espera do microfone"
                    } else {
                        stringResource(R.string.sleep_audit_stop)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun LiveDecibelWaveform(
    samples: List<Float>,
    noiseFloorDb: Float,
    currentDb: Float
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
    ) {
        val w = size.width
        val h = size.height
        val barCount = 40
        val barSpacing = w / barCount
        val barWidth = (barSpacing * 0.58f).coerceAtLeast(3f)

        val floorNorm = ((noiseFloorDb - 25f) / 70f).coerceIn(0.05f, 0.9f)
        val floorY = h - floorNorm * h
        drawLine(
            color = DimSlate.copy(alpha = 0.6f),
            start = Offset(0f, floorY),
            end = Offset(w, floorY),
            strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        )

        val padded = if (samples.size < barCount) {
            List(barCount - samples.size) { noiseFloorDb } + samples
        } else {
            samples.takeLast(barCount)
        }

        padded.forEachIndexed { index, db ->
            val norm = ((db - 25f) / 70f).coerceIn(0.06f, 1f)
            val barH = norm * h * 0.92f
            val x = index * barSpacing
            val y = h - barH
            val barColor = when {
                db >= noiseFloorDb + 16f -> DawnCoral
                db >= noiseFloorDb + 12f -> DawnAmber
                else -> HorizonTeal.copy(alpha = 0.45f)
            }
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }
    }
}

@Composable
private fun AuditCategoryGraphicPill(
    category: SleepSoundCategory,
    count: Int,
    modifier: Modifier = Modifier
) {
    val tint = category.accentColor()
    Surface(
        color = MidnightDeep,
        border = BorderStroke(1.dp, if (count > 0) tint.copy(alpha = 0.5f) else MidnightBorder),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SleepEventGraphicBadge(category = category, badgeSize = 34.dp)
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = tint,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = category.shortLabelPt,
                style = MaterialTheme.typography.labelSmall,
                color = MoonlitGray,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SleepNoiseEventRow(
    category: SleepSoundCategory,
    timestampMillis: Long,
    peakDb: Float,
    durationMillis: Long,
    audioClipPath: String,
    isPlayingClip: Boolean,
    onTogglePlay: () -> Unit
) {
    val tint = category.accentColor()
    val timeText = remember(timestampMillis) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMillis))
    }
    val durationSec = "%.1fs".format(durationMillis / 1000.0)

    Surface(
        color = MidnightDeep.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SleepEventGraphicBadge(category = category, badgeSize = 42.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.labelPt,
                    style = MaterialTheme.typography.titleSmall,
                    color = StarlightWhite,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$timeText • ${peakDb.toInt()} dB • $durationSec",
                    style = MaterialTheme.typography.labelMedium,
                    color = tint
                )
            }
            if (audioClipPath.isNotBlank()) {
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("play_sleep_clip_${timestampMillis}")
                ) {
                    Icon(
                        imageVector = if (isPlayingClip) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlayingClip) "Parar trecho de ruído" else "Ouvir somente o ruído",
                        tint = tint
                    )
                }
            }
        }
    }
}

@Composable
private fun SleepSessionHistoryCard(
    session: SleepSessionEntity,
    playingClipPath: String?,
    onTogglePlayClip: (String) -> Unit,
    observeEvents: (Long) -> Flow<List<SleepSoundEventEntity>>
) {
    var expanded by remember { mutableStateOf(false) }
    val events by observeEvents(session.id).collectAsStateWithLifecycle(initialValue = emptyList())

    val scoreColor = when {
        session.qualityScore >= 85 -> SuccessSage
        session.qualityScore >= 70 -> HorizonTeal
        session.qualityScore >= 52 -> DawnAmber
        else -> ErrorCoral
    }

    val dateFormat = SimpleDateFormat("dd MMM • HH:mm", Locale.forLanguageTag("pt-BR"))
    val timeRange = "${dateFormat.format(Date(session.startedAtMillis))} (${session.formattedDuration()})"

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, MidnightBorder),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("sleep_session_card_${session.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = scoreColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = session.qualityScore.toString(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = scoreColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Column {
                        Text(
                            text = session.qualityLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )
                        Text(
                            text = timeRange,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MoonlitGray
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Recolher detalhes" else "Ver ruídos detectados",
                    tint = MoonlitGray
                )
            }

            LinearProgressIndicator(
                progress = { (session.quietPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = scoreColor,
                trackColor = MidnightElevated
            )

            Text(
                text = "Ronco ${session.snoreCount} • Tosse ${session.coughCount} • Fala ${session.speechCount} • Adverso ${session.displayAdverseCount} (Silêncio ${session.quietPercent}%)",
                style = MaterialTheme.typography.labelMedium,
                color = MoonlitGray
            )

            if (session.statusNote.isNotBlank() && session.statusNote != "Sessão em andamento") {
                Text(
                    text = session.statusNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = DawnAmber
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Somente ruídos gerados (silêncios eliminados • base ${session.avgNoiseFloorDb.toInt()} dB)",
                        style = MaterialTheme.typography.labelLarge,
                        color = DawnAmber
                    )
                    if (events.isEmpty()) {
                        Text(
                            text = "Nenhum ruído importante foi detectado — os trechos silenciosos foram descartados.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MoonlitGray
                        )
                    } else {
                        events.take(20).forEach { ev ->
                            SleepNoiseEventRow(
                                category = ev.category,
                                timestampMillis = ev.timestampMillis,
                                peakDb = ev.peakDb,
                                durationMillis = ev.durationMillis,
                                audioClipPath = ev.audioClipPath,
                                isPlayingClip = playingClipPath != null && playingClipPath == ev.audioClipPath,
                                onTogglePlay = { onTogglePlayClip(ev.audioClipPath) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatElapsed(seconds: Long): String {
    val h = seconds / 3600L
    val m = (seconds % 3600L) / 60L
    val s = seconds % 60L
    return if (h > 0) {
        "%02d:%02d:%02d".format(h, m, s)
    } else {
        "%02d:%02d".format(m, s)
    }
}
