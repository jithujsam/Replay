package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ReplayDarkColorScheme = darkColorScheme(
    primary = ElectricMint,
    onPrimary = ObsidianBg,
    primaryContainer = ElectricMintDim,
    onPrimaryContainer = ElectricMint,
    secondary = ElectricViolet,
    onSecondary = WarmChalk,
    secondaryContainer = ElectricVioletDim,
    onSecondaryContainer = WarmChalk,
    tertiary = SolarTangerine,
    onTertiary = ObsidianBg,
    tertiaryContainer = SolarTangerineDim,
    onTertiaryContainer = SolarTangerine,
    background = ObsidianBg,
    onBackground = WarmChalk,
    surface = CharcoalSurface,
    onSurface = WarmChalk,
    surfaceVariant = GraphiteSurface,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = GraphiteSurface,
    surfaceContainerHigh = ElevatedSurface,
    outline = HairlineOutline,
    outlineVariant = GraphiteSurface,
    error = ErrorCoral,
    onError = ObsidianBg,
    errorContainer = ErrorCoralDim,
    onErrorContainer = ErrorCoral
)

val ReplayShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ReplayTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ReplayDarkColorScheme,
        typography = Typography,
        shapes = ReplayShapes,
        content = content
    )
}
