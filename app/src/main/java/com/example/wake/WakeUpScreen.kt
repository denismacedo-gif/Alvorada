package com.example.wake

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.ActiveWakeState
import com.example.alarm.WakePhase
import com.example.data.WakeChallengeType
import com.example.data.WakeEnergyLevel
import com.example.ui.components.ProgressiveCurveCanvas
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnCoral
import com.example.ui.theme.DawnGold
import com.example.ui.theme.HorizonTeal
import com.example.ui.theme.MidnightDeep
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MoonlitGray
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.SuccessSage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WakeUpScreen(
    activeState: ActiveWakeState?,
    onSilenceAlarmOnly: (ActiveWakeState) -> Unit,
    onCompleteWithEnergy: (ActiveWakeState, WakeEnergyLevel) -> Unit,
    onSnooze: (ActiveWakeState) -> Unit,
    onCloseScreen: () -> Unit
) {
    var completedSnapshot by remember { mutableStateOf<ActiveWakeState?>(null) }
    var currentClockText by remember { mutableStateOf(formatNow()) }

    LaunchedEffect(Unit) {
        while (true) {
            currentClockText = formatNow()
            delay(1000L)
        }
    }

    val displayState = activeState ?: completedSnapshot
    if (displayState == null) {
        LaunchedEffect(Unit) {
            onCloseScreen()
        }
        return
    }

    BackHandler(enabled = true) {
        if (completedSnapshot != null) {
            onCloseScreen()
        } else if (displayState.isPreview) {
            onSilenceAlarmOnly(displayState)
            onCloseScreen()
        }
    }

    val progress = displayState.progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(450),
        label = "wake_progress"
    )

    val topSkyColor by animateColorAsState(
        targetValue = when {
            animatedProgress < 0.35f -> lerp(MidnightDeep, Color(0xFF221A3E), animatedProgress / 0.35f)
            animatedProgress < 0.70f -> lerp(Color(0xFF221A3E), Color(0xFF6B2D46), (animatedProgress - 0.35f) / 0.35f)
            else -> lerp(Color(0xFF6B2D46), Color(0xFFBF6336), (animatedProgress - 0.70f) / 0.30f)
        },
        animationSpec = tween(600),
        label = "top_sky"
    )

    val bottomHorizonColor by animateColorAsState(
        targetValue = when {
            animatedProgress < 0.35f -> lerp(MidnightSurface, Color(0xFF3E2448), animatedProgress / 0.35f)
            animatedProgress < 0.70f -> lerp(Color(0xFF3E2448), Color(0xFFD46A43), (animatedProgress - 0.35f) / 0.35f)
            else -> lerp(Color(0xFFD46A43), DawnAmber, (animatedProgress - 0.70f) / 0.30f)
        },
        animationSpec = tween(600),
        label = "bottom_horizon"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "sun_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(topSkyColor, bottomHorizonColor, MidnightDeep)
                )
            )
    ) {
        // Sunrise orb glow rising across the screen during the 30-min window
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sunY = size.height * (0.72f - animatedProgress * 0.44f)
            val sunRadius = size.minDimension * (0.28f + animatedProgress * 0.25f) * pulseScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        DawnGold.copy(alpha = 0.38f + 0.32f * animatedProgress),
                        DawnCoral.copy(alpha = 0.16f + 0.18f * animatedProgress),
                        Color.Transparent
                    ),
                    center = Offset(size.width / 2f, sunY),
                    radius = sunRadius * 1.9f
                ),
                radius = sunRadius * 1.9f,
                center = Offset(size.width / 2f, sunY)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: phase pill on left + small discreet dismiss button on top-right
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val phaseLabel = if (displayState.isPostWindowMaxPhase) {
                    stringResource(R.string.wake_phase_max_safety)
                } else {
                    when (displayState.phase) {
                        WakePhase.GENTLE_START -> stringResource(R.string.wake_phase_gentle)
                        WakePhase.DAWN_TRANSITION -> stringResource(R.string.wake_phase_dawn)
                        WakePhase.FULL_AWAKENING -> stringResource(R.string.wake_phase_full)
                    }
                }
                val phaseTint = if (displayState.isPostWindowMaxPhase) {
                    DawnAmber
                } else {
                    when (displayState.phase) {
                        WakePhase.GENTLE_START -> HorizonTeal
                        WakePhase.DAWN_TRANSITION -> DawnCoral
                        WakePhase.FULL_AWAKENING -> DawnGold
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MidnightDeep.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WbSunny,
                                contentDescription = null,
                                tint = phaseTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = phaseLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = StarlightWhite,
                                maxLines = 1
                            )
                        }
                    }

                    if (completedSnapshot == null) {
                        Surface(
                            onClick = {
                                completedSnapshot = displayState
                                onSilenceAlarmOnly(displayState)
                            },
                            shape = RoundedCornerShape(50),
                            color = MidnightDeep.copy(alpha = 0.36f),
                            border = BorderStroke(1.dp, StarlightWhite.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dismiss_alarm_top_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AlarmOff,
                                    contentDescription = null,
                                    tint = StarlightWhite.copy(alpha = 0.72f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.wake_dismiss_top),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StarlightWhite.copy(alpha = 0.82f)
                                )
                            }
                        }
                    }
                }

                if (displayState.isPreview) {
                    Surface(
                        color = MidnightDeep.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, DawnAmber.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = stringResource(R.string.wake_preview_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = DawnGold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Center clock + live 30-min curve
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = displayState.label,
                    style = MaterialTheme.typography.titleLarge,
                    color = StarlightWhite.copy(alpha = 0.9f)
                )
                Text(
                    text = currentClockText,
                    style = MaterialTheme.typography.displayLarge,
                    color = StarlightWhite
                )
                Text(
                    text = "Alvo ${"%02d:%02d".format(displayState.targetHour, displayState.targetMinute)} • Janela ${displayState.windowMinutes} min (+30 min máx.)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StarlightWhite.copy(alpha = 0.8f)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MidnightDeep.copy(alpha = 0.68f)
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val mins = displayState.phaseRemainingSeconds / 60
                            val secs = displayState.phaseRemainingSeconds % 60
                            val countdown = "%02d:%02d".format(mins, secs)

                            Text(
                                text = when {
                                    displayState.isPostWindowMaxPhase && displayState.isRinging ->
                                        "Reforço +${displayState.extraMaxCycle} • Tocando ($countdown)"
                                    displayState.isPostWindowMaxPhase ->
                                        "Soneca 3 min (Máximo) • Volta em $countdown"
                                    displayState.isRinging ->
                                        "Etapa ${displayState.currentStage}/${displayState.totalStages} • Tocando ($countdown)"
                                    else ->
                                        "Pausa ${displayState.autoPauseMinutes} min • Volta em $countdown"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (displayState.isRinging) StarlightWhite else HorizonTeal
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = if (displayState.isRinging) DawnAmber else MoonlitGray,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (displayState.isRinging) {
                                        val boostSuffix = if (displayState.boosterActive) " +Booster" else ""
                                        if (displayState.systemVolumeAdjusted) {
                                            "${displayState.currentVolumePercent}%$boostSuffix • Sist. ${displayState.systemVolumeStep}/${displayState.systemVolumeMaxStep}"
                                        } else {
                                            "${displayState.currentVolumePercent}%$boostSuffix"
                                        }
                                    } else {
                                        "Próx. ${displayState.nextStageVolumePercent}%"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (displayState.isRinging) DawnAmber else MoonlitGray
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val startH = ((displayState.targetHour * 60 + displayState.targetMinute - displayState.windowMinutes + 1440) % 1440) / 60
                        val startM = ((displayState.targetHour * 60 + displayState.targetMinute - displayState.windowMinutes + 1440) % 1440) % 60
                        ProgressiveCurveCanvas(
                            windowStartLabel = "%02d:%02d".format(startH, startM),
                            targetTimeLabel = "%02d:%02d".format(displayState.targetHour, displayState.targetMinute),
                            maxVolumePercent = displayState.maxVolumePercent,
                            windowMinutes = displayState.windowMinutes,
                            liveProgress = animatedProgress,
                            showPhaseLabels = false
                        )

                        if (displayState.watchVibratedName != null) {
                            Spacer(modifier = Modifier.height(6.dp))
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
                                    text = "Pulso de vibração enviado para ${displayState.watchVibratedName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HorizonTeal
                                )
                            }
                        }
                    }
                }
            }

            // Bottom area: challenge (if math/motion) + Slide-to-Snooze bar, or Post-Wake Energy Check-In
            if (completedSnapshot == null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val onSolved: () -> Unit = {
                        completedSnapshot = displayState
                        onSilenceAlarmOnly(displayState)
                    }

                    when (displayState.challengeType) {
                        WakeChallengeType.DESLIZAR -> Unit
                        WakeChallengeType.MATEMATICA -> MathChallengeCard(onSolved = onSolved)
                        WakeChallengeType.MOVIMENTO -> MotionChallengeCard(onCompleted = onSolved)
                    }

                    SlideToSnoozeCard(
                        snoozeMinutes = displayState.gentleSnoozeMinutes,
                        onSnooze = { onSnooze(displayState) }
                    )
                }
            } else {
                PostWakeCheckInCard(
                    onSelectEnergy = { level ->
                        onCompleteWithEnergy(completedSnapshot!!, level)
                        onCloseScreen()
                    },
                    onSkip = onCloseScreen
                )
            }
        }
    }
}

@Composable
private fun SlideToSnoozeCard(
    snoozeMinutes: Int,
    onSnooze: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val thumbSize = 56.dp
    val horizontalPadding = 6.dp
    val density = LocalDensity.current
    val dragOffset = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }

    val handleDragComplete: (Float) -> Unit = { maxSlidePx ->
        scope.launch {
            if (!triggered && dragOffset.value >= maxSlidePx * 0.75f) {
                triggered = true
                dragOffset.animateTo(maxSlidePx, tween(150))
                onSnooze()
            } else if (!triggered) {
                dragOffset.animateTo(0f, spring())
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(34.dp))
            .background(MidnightDeep.copy(alpha = 0.78f))
            .border(1.5.dp, HorizonTeal.copy(alpha = 0.55f), RoundedCornerShape(34.dp))
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.CenterStart
    ) {
        val maxSlidePx = with(density) {
            (maxWidth - thumbSize - horizontalPadding * 2).toPx().coerceAtLeast(1f)
        }
        val promptText = stringResource(R.string.wake_slide_snooze_prompt, snoozeMinutes)

        Text(
            text = promptText,
            style = MaterialTheme.typography.titleMedium,
            color = StarlightWhite.copy(alpha = (1f - (dragOffset.value / maxSlidePx) * 1.1f).coerceIn(0f, 1f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 60.dp, end = 16.dp),
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(HorizonTeal, DawnAmber)))
                .testTag("slide_to_snooze_thumb")
                .pointerInput(maxSlidePx) {
                    detectHorizontalDragGestures(
                        onDragEnd = { handleDragComplete(maxSlidePx) },
                        onDragCancel = { handleDragComplete(maxSlidePx) },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            if (!triggered) {
                                scope.launch {
                                    val next = (dragOffset.value + dragAmount).coerceIn(0f, maxSlidePx)
                                    dragOffset.snapTo(next)
                                }
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Snooze,
                contentDescription = promptText,
                tint = MidnightDeep,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

private data class MathPrompt(
    val a: Int,
    val b: Int,
    val answer: Int,
    val options: List<Int>
)

private fun generateMathPrompt(): MathPrompt {
    val a = Random.nextInt(11, 29)
    val b = Random.nextInt(6, 19)
    val ans = a + b
    val distractors = mutableSetOf(ans)
    while (distractors.size < 4) {
        val offset = listOf(-4, -3, -2, -1, 1, 2, 3, 4, 10, -10).random()
        val candidate = (ans + offset).coerceAtLeast(2)
        distractors.add(candidate)
    }
    return MathPrompt(a = a, b = b, answer = ans, options = distractors.shuffled())
}

@Composable
private fun MathChallengeCard(onSolved: () -> Unit) {
    var step by remember { mutableIntStateOf(1) }
    var prompt by remember { mutableStateOf(generateMathPrompt()) }
    var wrongFeedback by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightDeep.copy(alpha = 0.84f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.wake_math_prompt, step, 2),
                style = MaterialTheme.typography.labelLarge,
                color = DawnAmber
            )
            Text(
                text = "${prompt.a} + ${prompt.b} = ?",
                style = MaterialTheme.typography.displayMedium,
                color = if (wrongFeedback) DawnCoral else StarlightWhite
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                prompt.options.forEach { opt ->
                    FilledTonalButton(
                        onClick = {
                            if (opt == prompt.answer) {
                                wrongFeedback = false
                                if (step >= 2) {
                                    onSolved()
                                } else {
                                    step += 1
                                    prompt = generateMathPrompt()
                                }
                            } else {
                                wrongFeedback = true
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("math_option_$opt"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MidnightElevated,
                            contentColor = StarlightWhite
                        )
                    ) {
                        Text(
                            text = opt.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MotionChallengeCard(onCompleted: () -> Unit) {
    val context = LocalContext.current
    var motionCount by remember { mutableIntStateOf(0) }
    var hasAccelerometer by remember { mutableStateOf(true) }
    val targetCount = 10

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        hasAccelerometer = accel != null
        var lastPeakTime = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val magnitude = sqrt(x * x + y * y + z * z)
                val delta = kotlin.math.abs(magnitude - SensorManager.GRAVITY_EARTH)
                val now = System.currentTimeMillis()
                if (delta > 3.2f && now - lastPeakTime > 280L) {
                    lastPeakTime = now
                    val next = (motionCount + 1).coerceAtMost(targetCount)
                    motionCount = next
                    if (next >= targetCount) {
                        onCompleted()
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (accel != null) {
            sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightDeep.copy(alpha = 0.84f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    contentDescription = null,
                    tint = HorizonTeal
                )
                Text(
                    text = stringResource(R.string.wake_motion_prompt),
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite
                )
            }

            if (hasAccelerometer) {
                LinearProgressIndicator(
                    progress = { motionCount.toFloat() / targetCount.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    color = HorizonTeal,
                    trackColor = MidnightElevated
                )

                Text(
                    text = "$motionCount / $targetCount movimentos detectados",
                    style = MaterialTheme.typography.labelLarge,
                    color = MoonlitGray
                )
            } else {
                Text(
                    text = "Acelerômetro ausente neste aparelho — toque abaixo para confirmar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DawnAmber,
                    textAlign = TextAlign.Center
                )
            }

            OutlinedButton(
                onClick = onCompleted,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("motion_manual_confirm")
            ) {
                Text(text = stringResource(R.string.wake_motion_fallback))
            }
        }
    }
}

@Composable
private fun PostWakeCheckInCard(
    onSelectEnergy: (WakeEnergyLevel) -> Unit,
    onSkip: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightDeep.copy(alpha = 0.9f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = SuccessSage,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = stringResource(R.string.wake_checkin_title),
                style = MaterialTheme.typography.headlineMedium,
                color = StarlightWhite,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.wake_checkin_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MoonlitGray,
                textAlign = TextAlign.Center
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EnergyChoiceButton(
                    label = stringResource(R.string.wake_energy_energized),
                    icon = Icons.Rounded.Bolt,
                    tint = DawnAmber,
                    modifier = Modifier.weight(1f).testTag("energy_energized"),
                    onClick = { onSelectEnergy(WakeEnergyLevel.ENERGIZED) }
                )
                EnergyChoiceButton(
                    label = stringResource(R.string.wake_energy_good),
                    icon = Icons.Rounded.WbSunny,
                    tint = HorizonTeal,
                    modifier = Modifier.weight(1f).testTag("energy_good"),
                    onClick = { onSelectEnergy(WakeEnergyLevel.GOOD) }
                )
                EnergyChoiceButton(
                    label = stringResource(R.string.wake_energy_tired),
                    icon = Icons.Rounded.Bedtime,
                    tint = DawnCoral,
                    modifier = Modifier.weight(1f).testTag("energy_tired"),
                    onClick = { onSelectEnergy(WakeEnergyLevel.TIRED) }
                )
            }

            TextButton(onClick = onSkip, modifier = Modifier.height(48.dp)) {
                Text(text = stringResource(R.string.wake_checkin_skip), color = MoonlitGray)
            }
        }
    }
}

@Composable
private fun EnergyChoiceButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(72.dp),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = MidnightElevated,
            contentColor = StarlightWhite
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

private fun formatNow(): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
