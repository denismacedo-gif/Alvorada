package com.example.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.ProgressiveVolumeCurve
import com.example.data.AlarmEntity
import com.example.data.DayMask
import com.example.data.SoundProfile
import com.example.data.WakeChallengeType
import com.example.ui.components.ProgressiveCurveCanvas
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnGold
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HorizonTeal
import com.example.ui.theme.MidnightBorder
import com.example.ui.theme.MidnightDeep
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MoonlitGray
import com.example.ui.theme.StarlightWhite

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlarmEditorScreen(
    existingAlarm: AlarmEntity?,
    defaultWindowMinutes: Int,
    previewingSound: SoundProfile?,
    onToggleSoundPreview: (SoundProfile) -> Unit,
    onStopSoundPreview: () -> Unit,
    onSave: (AlarmEntity) -> Unit,
    onDelete: ((AlarmEntity) -> Unit)?,
    onNavigateBack: () -> Unit
) {
    DisposableEffect(Unit) {
        onDispose { onStopSoundPreview() }
    }

    val context = LocalContext.current
    val initialHour = existingAlarm?.targetHour ?: 7
    val initialMinute = existingAlarm?.targetMinute ?: 0
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = DateFormat.is24HourFormat(context)
    )

    var label by remember(existingAlarm) {
        mutableStateOf(existingAlarm?.label ?: "Despertar Suave")
    }
    var windowMinutes by remember(existingAlarm, defaultWindowMinutes) {
        mutableIntStateOf(existingAlarm?.windowMinutes ?: defaultWindowMinutes)
    }
    var repeatMask by remember(existingAlarm) {
        mutableIntStateOf(existingAlarm?.repeatDaysBitmask ?: DayMask.WEEKDAYS)
    }
    var selectedSound by remember(existingAlarm) {
        mutableStateOf(existingAlarm?.soundProfile ?: SoundProfile.MELODIA_ANTI_INERCIA)
    }
    var selectedChallenge by remember(existingAlarm) {
        mutableStateOf(existingAlarm?.challengeType ?: WakeChallengeType.DESLIZAR)
    }
    var maxVolumePercent by remember(existingAlarm) {
        mutableIntStateOf(existingAlarm?.maxVolumePercent ?: 100)
    }
    var vibrateEnabled by remember(existingAlarm) {
        mutableStateOf(existingAlarm?.vibrateEnabled ?: true)
    }

    val targetHour = timePickerState.hour
    val targetMinute = timePickerState.minute
    val previewAlarm = AlarmEntity(
        id = existingAlarm?.id ?: 0L,
        targetHour = targetHour,
        targetMinute = targetMinute,
        label = label.ifBlank { "Despertar Suave" },
        isEnabled = true,
        repeatDaysBitmask = repeatMask,
        windowMinutes = windowMinutes,
        soundProfileName = selectedSound.name,
        maxVolumePercent = maxVolumePercent,
        vibrateEnabled = vibrateEnabled,
        challengeTypeName = selectedChallenge.name,
        createdAtMillis = existingAlarm?.createdAtMillis ?: System.currentTimeMillis()
    )

    Scaffold(
        containerColor = MidnightDeep,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingAlarm == null) {
                            stringResource(R.string.editor_new_alarm)
                        } else {
                            stringResource(R.string.editor_edit_alarm)
                        },
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar",
                            tint = StarlightWhite
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MidnightDeep,
                    titleContentColor = StarlightWhite
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Target Wake Time Picker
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
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.editor_target_time),
                                style = MaterialTheme.typography.labelLarge,
                                color = DawnGold
                            )

                            TimePicker(
                                state = timePickerState,
                                colors = TimePickerDefaults.colors(
                                    clockDialColor = MidnightElevated,
                                    selectorColor = DawnAmber,
                                    containerColor = MidnightSurface,
                                    timeSelectorSelectedContainerColor = DawnAmber.copy(alpha = 0.25f),
                                    timeSelectorUnselectedContainerColor = MidnightElevated,
                                    timeSelectorSelectedContentColor = DawnAmber,
                                    timeSelectorUnselectedContentColor = StarlightWhite,
                                    clockDialSelectedContentColor = MidnightDeep,
                                    clockDialUnselectedContentColor = StarlightWhite
                                )
                            )

                            val pauseMins = ProgressiveVolumeCurve.autoPauseMinutesForWindow(windowMinutes)
                            ProgressiveCurveCanvas(
                                windowStartLabel = previewAlarm.formattedWindowStartTime(),
                                targetTimeLabel = previewAlarm.formattedTargetTime(),
                                maxVolumePercent = maxVolumePercent,
                                windowMinutes = windowMinutes
                            )

                            Text(
                                text = stringResource(
                                    R.string.editor_window_description,
                                    windowMinutes,
                                    previewAlarm.formattedWindowStartTime(),
                                    previewAlarm.formattedTargetTime(),
                                    pauseMins,
                                    maxVolumePercent
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MoonlitGray
                            )
                        }
                    }
                }

                // Progressive Window Selector (Default 30 min)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.editor_window_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(15, 20, 30, 45).forEach { mins ->
                                val selected = windowMinutes == mins
                                FilterChip(
                                    selected = selected,
                                    onClick = { windowMinutes = mins },
                                    label = {
                                        Text(
                                            text = "$mins min",
                                            maxLines = 1,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("window_chip_$mins"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DawnAmber,
                                        selectedLabelColor = MidnightDeep,
                                        containerColor = MidnightSurface,
                                        labelColor = MoonlitGray
                                    )
                                )
                            }
                        }
                    }
                }

                // Alarm Label & Repeat Days
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text(stringResource(R.string.editor_label_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("alarm_label_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = DawnAmber,
                                unfocusedBorderColor = MidnightBorder,
                                focusedTextColor = StarlightWhite,
                                unfocusedTextColor = StarlightWhite,
                                focusedLabelColor = DawnAmber,
                                unfocusedLabelColor = MoonlitGray
                            )
                        )

                        Text(
                            text = stringResource(R.string.editor_days_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DayMask.orderedDays.forEach { (bit, letter) ->
                                val isSelected = (repeatMask and bit) != 0
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .widthIn(max = 44.dp)
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .background(if (isSelected) DawnAmber else MidnightElevated)
                                        .clickable {
                                            repeatMask = if (isSelected) repeatMask and bit.inv() else repeatMask or bit
                                        }
                                        .testTag("day_toggle_$bit"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = letter,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) MidnightDeep else MoonlitGray
                                    )
                                }
                            }
                        }
                    }
                }

                // Soundscape Selection with Preview
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.editor_sound_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )
                        SoundProfile.entries.forEach { profile ->
                            val isSelected = selectedSound == profile
                            val isPreviewing = previewingSound == profile
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MidnightElevated else MidnightSurface
                                ),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) DawnAmber else MidnightBorder
                                ),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedSound = profile }
                                    .testTag("sound_option_${profile.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = if (isSelected) DawnAmber else MoonlitGray
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(profile.titleRes),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = StarlightWhite
                                        )
                                        Text(
                                            text = stringResource(profile.descRes),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MoonlitGray
                                        )
                                    }
                                    IconButton(
                                        onClick = { onToggleSoundPreview(profile) },
                                        modifier = Modifier.testTag("preview_sound_${profile.name}")
                                    ) {
                                        Icon(
                                            imageVector = if (isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPreviewing) {
                                                stringResource(R.string.editor_stop_preview)
                                            } else {
                                                stringResource(R.string.editor_preview_sound)
                                            },
                                            tint = if (isPreviewing) HorizonTeal else DawnAmber
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Wake Confirmation Challenge ("até que eu desperte completamente")
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.editor_challenge_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite
                        )
                        WakeChallengeType.entries.forEach { challenge ->
                            val isSelected = selectedChallenge == challenge
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MidnightElevated else MidnightSurface
                                ),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) HorizonTeal else MidnightBorder
                                ),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedChallenge = challenge }
                                    .testTag("challenge_option_${challenge.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(challenge.titleRes),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = StarlightWhite
                                        )
                                        Text(
                                            text = stringResource(challenge.descRes),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MoonlitGray
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = HorizonTeal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Max Volume & Gradual Vibration
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                        border = BorderStroke(1.dp, MidnightBorder),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.editor_max_volume_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite
                                )
                                Text(
                                    text = "$maxVolumePercent%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DawnAmber
                                )
                            }
                            Slider(
                                value = maxVolumePercent.toFloat(),
                                onValueChange = { maxVolumePercent = it.toInt() },
                                valueRange = 40f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = DawnAmber,
                                    activeTrackColor = DawnAmber,
                                    inactiveTrackColor = MidnightElevated
                                )
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Vibration,
                                        contentDescription = null,
                                        tint = DawnAmber
                                    )
                                    Column {
                                        Text(
                                            text = stringResource(R.string.editor_vibrate_label),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = StarlightWhite
                                        )
                                        Text(
                                            text = stringResource(R.string.editor_vibrate_subtitle),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MoonlitGray
                                        )
                                    }
                                }
                                Switch(
                                    checked = vibrateEnabled,
                                    onCheckedChange = { vibrateEnabled = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MidnightDeep,
                                        checkedTrackColor = DawnAmber
                                    )
                                )
                            }
                        }
                    }
                }

                // Save & Optional Delete
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(bottom = 24.dp)
                    ) {
                        Button(
                            onClick = { onSave(previewAlarm) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("save_alarm_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DawnAmber,
                                contentColor = MidnightDeep
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.editor_save),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (existingAlarm != null && onDelete != null) {
                            OutlinedButton(
                                onClick = { onDelete(existingAlarm) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("delete_alarm_button"),
                                border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = ErrorCoral,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.editor_delete),
                                    color = ErrorCoral
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
