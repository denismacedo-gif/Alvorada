package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.sleep.SleepSoundCategory
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.DawnCoral
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HorizonTeal

fun SleepSoundCategory.accentColor(): Color = when (this) {
    SleepSoundCategory.RONCO -> DawnAmber
    SleepSoundCategory.TOSSE -> DawnCoral
    SleepSoundCategory.FALA -> HorizonTeal
    SleepSoundCategory.ADVERSO -> ErrorCoral
}

/**
 * Custom graphic-visual icon vignette for each sleep sound category:
 * - RONCO: sleeping crescent eye + nasal breathing wave arcs + Z mark
 * - TOSSE: sharp vocal burst cone + explosive acoustic shockwaves
 * - FALA: speech bubble + harmonic vocal equalizer bars
 * - ADVERSO: open door leaf + impact shockwave rings (door opening / dropped object)
 */
@Composable
fun SleepEventGraphicBadge(
    category: SleepSoundCategory,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 44.dp
) {
    val tint = category.accentColor()
    Surface(
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .size(badgeSize)
            .semantics { contentDescription = category.labelPt }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(7.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val stroke = (w * 0.085f).coerceIn(2f, 4f)

                when (category) {
                    SleepSoundCategory.RONCO -> {
                        // Sleeping closed eye arc on bottom-left
                        drawArc(
                            color = tint,
                            startAngle = 15f,
                            sweepAngle = 150f,
                            useCenter = false,
                            topLeft = Offset(w * 0.10f, h * 0.36f),
                            size = Size(w * 0.42f, h * 0.34f),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        // Subtle nasal vibration arcs radiating right
                        drawArc(
                            color = tint.copy(alpha = 0.85f),
                            startAngle = -45f,
                            sweepAngle = 90f,
                            useCenter = false,
                            topLeft = Offset(w * 0.36f, h * 0.36f),
                            size = Size(w * 0.28f, h * 0.44f),
                            style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = tint.copy(alpha = 0.55f),
                            startAngle = -45f,
                            sweepAngle = 90f,
                            useCenter = false,
                            topLeft = Offset(w * 0.48f, h * 0.26f),
                            size = Size(w * 0.38f, h * 0.62f),
                            style = Stroke(width = stroke * 0.8f, cap = StrokeCap.Round)
                        )
                        // Stylized "Z" mark top-right
                        val zPath = Path().apply {
                            moveTo(w * 0.62f, h * 0.14f)
                            lineTo(w * 0.86f, h * 0.14f)
                            lineTo(w * 0.62f, h * 0.36f)
                            lineTo(w * 0.86f, h * 0.36f)
                        }
                        drawPath(
                            path = zPath,
                            color = tint,
                            style = Stroke(
                                width = stroke * 0.82f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    SleepSoundCategory.TOSSE -> {
                        // Head/mouth profile silhouette on left
                        val mouthPath = Path().apply {
                            moveTo(w * 0.12f, h * 0.22f)
                            quadraticTo(w * 0.36f, h * 0.24f, w * 0.34f, h * 0.48f)
                            lineTo(w * 0.22f, h * 0.55f)
                            lineTo(w * 0.35f, h * 0.64f)
                            quadraticTo(w * 0.33f, h * 0.84f, w * 0.14f, h * 0.84f)
                        }
                        drawPath(
                            path = mouthPath,
                            color = tint,
                            style = Stroke(
                                width = stroke,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        // Three sharp explosive cough burst lines
                        drawLine(
                            color = tint,
                            start = Offset(w * 0.45f, h * 0.46f),
                            end = Offset(w * 0.86f, h * 0.24f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = tint,
                            start = Offset(w * 0.48f, h * 0.55f),
                            end = Offset(w * 0.92f, h * 0.55f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = tint,
                            start = Offset(w * 0.45f, h * 0.64f),
                            end = Offset(w * 0.84f, h * 0.84f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                        // Acoustic pulse dots
                        drawCircle(color = tint, radius = stroke * 0.65f, center = Offset(w * 0.72f, h * 0.16f))
                        drawCircle(color = tint.copy(alpha = 0.75f), radius = stroke * 0.55f, center = Offset(w * 0.90f, h * 0.40f))
                    }

                    SleepSoundCategory.FALA -> {
                        // Crisp speech bubble outline with tail
                        val bubblePath = Path().apply {
                            moveTo(w * 0.22f, h * 0.16f)
                            lineTo(w * 0.78f, h * 0.16f)
                            quadraticTo(w * 0.92f, h * 0.16f, w * 0.92f, h * 0.32f)
                            lineTo(w * 0.92f, h * 0.62f)
                            quadraticTo(w * 0.92f, h * 0.76f, w * 0.78f, h * 0.76f)
                            lineTo(w * 0.42f, h * 0.76f)
                            lineTo(w * 0.20f, h * 0.90f)
                            lineTo(w * 0.24f, h * 0.76f)
                            quadraticTo(w * 0.10f, h * 0.76f, w * 0.10f, h * 0.62f)
                            lineTo(w * 0.10f, h * 0.32f)
                            quadraticTo(w * 0.10f, h * 0.16f, w * 0.22f, h * 0.16f)
                            close()
                        }
                        drawPath(
                            path = bubblePath,
                            color = tint,
                            style = Stroke(
                                width = stroke * 0.92f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        // Active vocal equalizer bars inside speech bubble
                        drawLine(
                            color = tint,
                            start = Offset(w * 0.34f, h * 0.38f),
                            end = Offset(w * 0.34f, h * 0.56f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = tint,
                            start = Offset(w * 0.51f, h * 0.30f),
                            end = Offset(w * 0.51f, h * 0.62f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = tint,
                            start = Offset(w * 0.68f, h * 0.36f),
                            end = Offset(w * 0.68f, h * 0.58f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                    }

                    SleepSoundCategory.ADVERSO -> {
                        // Ajar door frame + angled door leaf on left
                        drawRoundRect(
                            color = tint.copy(alpha = 0.45f),
                            topLeft = Offset(w * 0.12f, h * 0.14f),
                            size = Size(w * 0.34f, h * 0.68f),
                            cornerRadius = CornerRadius(4f, 4f),
                            style = Stroke(width = stroke * 0.78f)
                        )
                        val doorLeaf = Path().apply {
                            moveTo(w * 0.12f, h * 0.14f)
                            lineTo(w * 0.36f, h * 0.24f)
                            lineTo(w * 0.36f, h * 0.88f)
                            lineTo(w * 0.12f, h * 0.82f)
                            close()
                        }
                        drawPath(
                            path = doorLeaf,
                            color = tint,
                            style = Stroke(width = stroke * 0.85f, join = StrokeJoin.Round)
                        )
                        // Door handle dot
                        drawCircle(
                            color = tint,
                            radius = stroke * 0.48f,
                            center = Offset(w * 0.30f, h * 0.54f)
                        )

                        // Falling object / impact star shockwave on bottom-right
                        val impactCenter = Offset(w * 0.72f, h * 0.68f)
                        drawCircle(
                            color = tint,
                            radius = stroke * 1.15f,
                            center = impactCenter
                        )
                        drawArc(
                            color = tint.copy(alpha = 0.85f),
                            startAngle = 200f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(impactCenter.x - w * 0.18f, impactCenter.y - h * 0.18f),
                            size = Size(w * 0.36f, h * 0.36f),
                            style = Stroke(width = stroke * 0.78f, cap = StrokeCap.Round)
                        )
                        // Downward fall motion trail
                        drawLine(
                            color = tint.copy(alpha = 0.7f),
                            start = Offset(w * 0.72f, h * 0.18f),
                            end = Offset(w * 0.72f, h * 0.44f),
                            strokeWidth = stroke * 0.8f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}
