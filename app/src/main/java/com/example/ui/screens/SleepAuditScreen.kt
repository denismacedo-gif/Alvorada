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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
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
import com.example.sleep.SleepSoundCategory
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnCoral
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
    hasMicPermission: Boolean,
    hasMicHardware: Boolean,
    batteryPercent: Int,
    isCharging: Boolean,
    observeSessionEvents: (Long) -> Flow<List<SleepSoundEventEntity>>,
    onRequestMicPermissionAndStart: () -> Unit,
    onStartAudit: () -> Unit,
    onStopAudit: () -> Unit,
    onClearHistory: () -> Unit,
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
                            modifier = Modifier.testTag("clear_sleep_audit_button")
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
                        onStartClick = {
                            if (hasMicPermission) onStartAudit() else onRequestMicPermissionAndStart()
                        }
                    )
                }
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
                        observeEvents = observeSessionEvents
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
                        text = "Auditoria Acústica Eco-DSP",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite
                    )
                    Text(
                        text = "Detecta ronco, agitação e ruídos localmente com checkpoints a cada 60s para evitar perda de dados.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MoonlitGray
                    )
                }
            }

            Surface(
                color = MidnightElevated,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isCharging) {
                        "Bateria: $batteryPercent% (carregando) • Pausa silenciosa automática aos 15% se desconectado."
                    } else if (batteryPercent < 40) {
                        "Bateria em $batteryPercent%: recomendamos conectar o carregador. Abaixo de 15% a auditoria pausa em silêncio sem acordar você."
                    } else {
                        "Bateria: $batteryPercent% • Modo econômico ignora análise espectral durante o silêncio e pausa em silêncio aos 15%."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (!isCharging && batteryPercent < 40) DawnAmber else MoonlitGray,
                    modifier = Modifier.padding(12.dp)
                )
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
    onStopAudit: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightElevated),
        border = BorderStroke(1.5.dp, HorizonTeal),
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
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = HorizonTeal
                    )
                    Text(
                        text = "Auditando em tempo real",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite
                    )
                }
                Surface(
                    color = MidnightDeep,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "${formatElapsed(state.elapsedSeconds)} • ${state.batteryPercent}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = HorizonTeal,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AuditCounterPill("Roncos", state.snoreCount, DawnAmber, Modifier.weight(1f))
                AuditCounterPill("Movimentos", state.movementCount, HorizonTeal, Modifier.weight(1f))
                AuditCounterPill("Ruídos", state.noiseCount, DawnCoral, Modifier.weight(1f))
            }

            if (state.recentEvents.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Últimos sons detectados",
                        style = MaterialTheme.typography.labelMedium,
                        color = MoonlitGray
                    )
                    state.recentEvents.take(3).forEach { ev ->
                        val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                            .format(Date(ev.timestampMillis))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "• ${ev.category.labelPt}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StarlightWhite
                            )
                            Text(
                                text = "$timeText • ${ev.peakDb.toInt()} dB",
                                style = MaterialTheme.typography.labelMedium,
                                color = DawnAmber
                            )
                        }
                    }
                }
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
                    text = stringResource(R.string.sleep_audit_stop),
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
                db >= noiseFloorDb + 14f -> DawnCoral
                db >= noiseFloorDb + 9f -> DawnAmber
                else -> HorizonTeal.copy(alpha = 0.72f)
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
private fun AuditCounterPill(
    label: String,
    count: Int,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MidnightDeep,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = tint,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MoonlitGray
            )
        }
    }
}

@Composable
private fun SleepSessionHistoryCard(
    session: SleepSessionEntity,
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
                    contentDescription = if (expanded) "Recolher detalhes" else "Ver eventos detectados",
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
                text = "Silêncio ${session.quietPercent}% • ${session.snoreCount} ronco(s) • ${session.movementCount} mov. • ${session.noiseCount} ruído(s)",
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
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Linha do tempo acústica (Base: ${session.avgNoiseFloorDb.toInt()} dB)",
                        style = MaterialTheme.typography.labelLarge,
                        color = DawnAmber
                    )
                    if (events.isEmpty()) {
                        Text(
                            text = "Nenhum evento sonoro significativo acima do ruído base.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MoonlitGray
                        )
                    } else {
                        events.take(12).forEach { ev ->
                            val t = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                                .format(Date(ev.timestampMillis))
                            val evTint = when (ev.category) {
                                SleepSoundCategory.RONCO -> DawnAmber
                                SleepSoundCategory.MOVIMENTO -> HorizonTeal
                                SleepSoundCategory.RUIDO_AMBIENTE -> DawnCoral
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$t • ${ev.category.labelPt}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StarlightWhite
                                )
                                Text(
                                    text = "${ev.peakDb.toInt()} dB (${(ev.durationMillis / 1000.0).let { "%.1fs".format(it) }})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = evTint
                                )
                            }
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
