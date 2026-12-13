package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ReplayLightColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = Color.White,
    primaryContainer = LavenderTint,
    onPrimaryContainer = IndigoDeep,
    secondary = PeachAccent,
    onSecondary = CharcoalInk,
    secondaryContainer = PeachTint,
    onSecondaryContainer = PeachDeep,
    tertiary = ElectricViolet,
    onTertiary = Color.White,
    tertiaryContainer = ElectricVioletDim,
    onTertiaryContainer = ElectricViolet,
    background = SoftCanvas,
    onBackground = CharcoalInk,
    surface = PureSurface,
    onSurface = CharcoalInk,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = PureSurface,
    surfaceContainerLow = SoftCanvas,
    surfaceContainer = SoftSurfaceVariant,
    surfaceContainerHigh = Color(0xFFEAE9F5),
    outline = SoftHairline,
    outlineVariant = Color(0xFFF0EFF8),
    error = ErrorCoral,
    onError = Color.White,
    errorContainer = ErrorCoralDim,
    onErrorContainer = ErrorCoral
)

val ReplayShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ReplayTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ReplayLightColorScheme,
        typography = Typography,
        shapes = ReplayShapes,
        content = content
    )
}
