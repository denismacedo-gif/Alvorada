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
import androidx.compose.ui.geometry.Offset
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
            val steps = 40
            val curvePath = Path()
            val fillPath = Path()

            fillPath.moveTo(0f, h)

            var markerPoint = Offset(0f, h)
            val clampedLive = liveProgress?.coerceIn(0f, 1f)

            for (i in 0..steps) {
                val p = i.toFloat() / steps.toFloat()
                val vol = ProgressiveVolumeCurve.computeVolumeFraction(p, maxVolumePercent)
                val x = p * w
                val y = h - (vol * (h * 0.86f)) - (h * 0.06f)
                if (i == 0) {
                    curvePath.moveTo(x, y)
                } else {
                    curvePath.lineTo(x, y)
                }
                fillPath.lineTo(x, y)
            }

            fillPath.lineTo(w, h)
            fillPath.close()

            // Subtle phase guide lines at 1/3 and 2/3 of the 30-min window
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
                        DawnAmber.copy(alpha = 0.36f),
                        DawnCoral.copy(alpha = 0.14f),
                        HorizonTeal.copy(alpha = 0.03f)
                    )
                )
            )

            drawPath(
                path = curvePath,
                brush = Brush.horizontalGradient(
                    colors = listOf(HorizonTeal, DawnCoral, DawnAmber)
                ),
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )

            if (clampedLive != null) {
                val liveVol = ProgressiveVolumeCurve.computeVolumeFraction(clampedLive, maxVolumePercent)
                markerPoint = Offset(
                    x = clampedLive * w,
                    y = h - (liveVol * (h * 0.86f)) - (h * 0.06f)
                )
                drawLine(
                    color = StarlightWhite.copy(alpha = 0.5f),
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
