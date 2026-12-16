package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.alarm.ProgressiveVolumeCurve
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnCoral
import com.example.ui.theme.DimSlate
import com.example.ui.theme.HorizonTeal
import com.example.ui.theme.MoonlitGray
import com.example.ui.theme.StarlightWhite

@Composable
fun ProgressiveCurveCanvas(
    windowStartLabel: String,
    targetTimeLabel: String,
    maxVolumePercent: Int,
    modifier: Modifier = Modifier,
    windowMinutes: Int = 30,
    liveProgress: Float? = null,
    showPhaseLabels: Boolean = true
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .padding(horizontal = 4.dp, vertical = 6.dp)
        ) {
            val w = size.width
            val h = size.height
            val windowMillis = windowMinutes.coerceAtLeast(1) * 60_000L
            val baseStepped = ProgressiveVolumeCurve.computeSteppedState(0L, windowMinutes, maxVolumePercent)
            val totalStages = baseStepped.totalStages
            val curvePath = Path()
            val fillPath = Path()

            fillPath.moveTo(0f, h)

            var markerPoint = Offset(0f, h)
            val clampedLive = liveProgress?.coerceIn(0f, 1f)

            for (stage in 0 until totalStages) {
                val vol = ProgressiveVolumeCurve.computeStageVolumeFraction(stage, totalStages, maxVolumePercent)
                val p = if (totalStages > 1) stage.toFloat() / (totalStages - 1).toFloat() else 1f
                val x = p * w
                val y = h - (vol * (h * 0.86f)) - (h * 0.06f)
                if (stage == 0) {
                    curvePath.moveTo(x, y)
                } else {
                    curvePath.lineTo(x, y)
                }
                fillPath.lineTo(x, y)
            }

            fillPath.lineTo(w, h)
            fillPath.close()

            // Subtle phase guide lines at 1/3 and 2/3 of the window
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            listOf(0.34f, 0.68f).forEach { mark ->
                val xMark = w * mark
                drawLine(
                    color = DimSlate.copy(alpha = 0.35f),
                    start = Offset(xMark, 4f),
                    end = Offset(xMark, h),
                    strokeWidth = 2f,
                    pathEffect = dashEffect
                )
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        DawnAmber.copy(alpha = 0.24f),
                        DawnCoral.copy(alpha = 0.10f),
                        HorizonTeal.copy(alpha = 0.02f)
                    )
                )
            )

            drawPath(
                path = curvePath,
                brush = Brush.horizontalGradient(
                    colors = listOf(HorizonTeal, DawnCoral, DawnAmber)
                ),
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )

            // Draw each 1-minute active ring stage plateau along the window
            val barWidth = (w * (ProgressiveVolumeCurve.RING_DURATION_MILLIS.toFloat() / windowMillis.toFloat()))
                .coerceIn(10f, 24f)
            for (stage in 0 until totalStages) {
                val vol = ProgressiveVolumeCurve.computeStageVolumeFraction(stage, totalStages, maxVolumePercent)
                val p = if (totalStages > 1) stage.toFloat() / (totalStages - 1).toFloat() else 1f
                val barX = (p * (w - barWidth)).coerceIn(0f, (w - barWidth).coerceAtLeast(0f))
                val barTop = h - (vol * (h * 0.86f)) - (h * 0.06f)
                val barColor = when {
                    p < 0.34f -> HorizonTeal
                    p < 0.68f -> DawnCoral
                    else -> DawnAmber
                }
                drawRoundRect(
                    color = barColor.copy(alpha = 0.88f),
                    topLeft = Offset(barX, barTop),
                    size = Size(barWidth, (h - barTop).coerceAtLeast(6f)),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }

            if (clampedLive != null) {
                val liveElapsed = (clampedLive * windowMillis.toFloat()).toLong()
                val liveStepped = ProgressiveVolumeCurve.computeSteppedState(liveElapsed, windowMinutes, maxVolumePercent)
                val liveVol = liveStepped.volumeFraction
                markerPoint = Offset(
                    x = clampedLive * w,
                    y = h - (liveVol * (h * 0.86f)) - (h * 0.06f)
                )
                drawLine(
                    color = StarlightWhite.copy(alpha = 0.55f),
                    start = Offset(markerPoint.x, 0f),
                    end = Offset(markerPoint.x, h),
                    strokeWidth = 2.5f
                )
                drawCircle(
                    color = DawnAmber.copy(alpha = 0.35f),
                    radius = 16f,
                    center = markerPoint
                )
                drawCircle(
                    color = StarlightWhite,
                    radius = 8f,
                    center = markerPoint
                )
            }
        }

        if (showPhaseLabels) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$windowStartLabel • Suave",
                    style = MaterialTheme.typography.labelSmall,
                    color = HorizonTeal
                )
                Text(
                    text = "Transição",
                    style = MaterialTheme.typography.labelSmall,
                    color = DawnCoral
                )
                Text(
                    text = "$targetTimeLabel • $maxVolumePercent%",
                    style = MaterialTheme.typography.labelSmall,
                    color = DawnAmber
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = windowStartLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MoonlitGray
                )
                Text(
                    text = targetTimeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = DawnAmber
                )
            }
        }
    }
}
