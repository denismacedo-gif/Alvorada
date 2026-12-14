package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AlvoradaColorScheme = darkColorScheme(
    primary = DawnAmber,
    onPrimary = MidnightDeep,
    primaryContainer = DawnCoral.copy(alpha = 0.22f),
    onPrimaryContainer = DawnGold,
    secondary = DawnCoral,
    onSecondary = MidnightDeep,
    secondaryContainer = MidnightElevated,
    onSecondaryContainer = StarlightWhite,
    tertiary = HorizonTeal,
    onTertiary = MidnightDeep,
    background = MidnightDeep,
    onBackground = StarlightWhite,
    surface = MidnightSurface,
    onSurface = StarlightWhite,
    surfaceVariant = MidnightElevated,
    onSurfaceVariant = MoonlitGray,
    outline = MidnightBorder,
    outlineVariant = DimSlate.copy(alpha = 0.35f),
    error = ErrorCoral,
    onError = MidnightDeep
)

val AlvoradaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AlvoradaTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AlvoradaColorScheme,
        typography = AlvoradaTypography,
        shapes = AlvoradaShapes,
        content = content
    )
}
