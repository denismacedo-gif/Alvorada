package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SleepSessionEntity
import com.example.data.WakeEnergyLevel
import com.example.data.WakeSessionEntity
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnCoral
import com.example.ui.theme.HorizonTeal
import com.example.ui.theme.MidnightBorder
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MoonlitGray
import com.example.ui.theme.StarlightWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InsightsScreen(
    sessions: List<WakeSessionEntity>,
    sleepSessions: List<SleepSessionEntity>,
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
                    Text(
                        text = stringResource(R.string.insights_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = StarlightWhite
                    )
                    if (sessions.isNotEmpty()) {
                        TextButton(
                            onClick = onClearHistory,
                            modifier = Modifier.testTag("clear_history_button")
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

            if (sleepSessions.isNotEmpty()) {
                val latestSleep = sleepSessions.first()
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = HorizonTeal.copy(alpha = 0.12f)),
                        border = BorderStroke(1.dp, HorizonTeal.copy(alpha = 0.45f)),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NightlightRound,
                                contentDescription = null,
                                tint = HorizonTeal,
                                modifier = Modifier.size(30.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Última auditoria do sono: ${latestSleep.qualityScore}/100 (${latestSleep.qualityLabel})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite
                                )
                                Text(
                                    text = "${latestSleep.formattedDuration()} • Silêncio ${latestSleep.quietPercent}% • ${latestSleep.totalNoiseEvents} ruído(s)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MoonlitGray
                                )
                            }
                        }
                    }
                }
            }

            if (sessions.isEmpty()) {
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
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WbSunny,
                                contentDescription = null,
                                tint = DawnAmber,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = stringResource(R.string.insights_empty_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = StarlightWhite,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.insights_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MoonlitGray,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                item {
                    val avgMinute = sessions.map { it.wokenAtElapsedMinutes }.average().toInt()
                    val restedCount = sessions.count { it.energyLevel != WakeEnergyLevel.TIRED }
                    val restedPct = ((restedCount * 100f) / sessions.size).toInt()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InsightStatCard(
                            title = stringResource(R.string.insights_avg_minute),
                            value = "${avgMinute} min",
                            tint = DawnAmber,
                            modifier = Modifier.weight(1f)
                        )
                        InsightStatCard(
                            title = stringResource(R.string.insights_avg_energy),
                            value = "$restedPct%",
                            tint = HorizonTeal,
                            modifier = Modifier.weight(1f)
                        )
                        InsightStatCard(
                            title = stringResource(R.string.insights_total_wakes),
                            value = sessions.size.toString(),
                            tint = DawnCoral,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.insights_recent_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = StarlightWhite
                    )
                }

                items(sessions, key = { it.id }) { session ->
                    SessionHistoryCard(session = session)
                }
            }
        }
    }
}

@Composable
private fun InsightStatCard(
    title: String,
    value: String,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, MidnightBorder),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = tint
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MoonlitGray
            )
        }
    }
}

@Composable
private fun SessionHistoryCard(session: WakeSessionEntity) {
    val (icon, tint) = when (session.energyLevel) {
        WakeEnergyLevel.ENERGIZED -> Icons.Rounded.Bolt to DawnAmber
        WakeEnergyLevel.GOOD -> Icons.Rounded.WbSunny to HorizonTeal
        WakeEnergyLevel.TIRED -> Icons.Rounded.Bedtime to DawnCoral
    }
    val dateLabel = SimpleDateFormat("dd MMM • HH:mm", Locale.forLanguageTag("pt-BR"))
        .format(Date(session.completedAtMillis))

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, MidnightBorder),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = MidnightElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(imageVector = icon, contentDescription = null, tint = tint)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${session.alarmLabel} (${"%02d:%02d".format(session.targetHour, session.targetMinute)})",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite
                )
                Text(
                    text = "Despertou aos ${session.wokenAtElapsedMinutes}/${session.windowMinutes} min • Volume ${session.finalVolumePercent}%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MoonlitGray
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$dateLabel • ${stringResource(session.energyLevel.labelRes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tint
                )
            }
        }
    }
}
