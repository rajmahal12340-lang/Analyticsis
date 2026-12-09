package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AnalyTubeDarkColorScheme = darkColorScheme(
    primary = YouTubeRed,
    onPrimary = CrispWhite,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = YouTubeRedBright,
    secondary = ElectricBlue,
    onSecondary = ObsidianBlack,
    secondaryContainer = BlueSurface,
    onSecondaryContainer = ElectricBlue,
    tertiary = VioletPro,
    onTertiary = ObsidianBlack,
    tertiaryContainer = VioletSurface,
    onTertiaryContainer = VioletPro,
    background = ObsidianBlack,
    onBackground = CrispWhite,
    surface = DeepCharcoal,
    onSurface = CrispWhite,
    surfaceVariant = CharcoalSurface,
    onSurfaceVariant = SoftSilver,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = ElevatedCharcoal,
    surfaceContainerLowest = ObsidianBlack,
    outline = CharcoalBorder,
    outlineVariant = SubtleSlate,
    error = YouTubeRedBright,
    onError = ObsidianBlack,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrispWhite
)

private val AnalyTubeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun AnalyTubeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AnalyTubeDarkColorScheme,
        typography = AnalyTubeTypography,
        shapes = AnalyTubeShapes,
        content = content
    )
}
