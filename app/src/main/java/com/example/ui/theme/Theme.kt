package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ApexDarkColorScheme = darkColorScheme(
    primary = ApexCrimson,
    onPrimary = AsphaltWhite,
    primaryContainer = ApexCrimsonDark,
    onPrimaryContainer = AsphaltWhite,
    secondary = NitroCyan,
    onSecondary = ObsidianVoid,
    secondaryContainer = NitroCyanDark,
    onSecondaryContainer = AsphaltWhite,
    tertiary = SolarGold,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = AsphaltWhite,
    surface = CarbonSurface,
    onSurface = AsphaltWhite,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = HudMuted,
    outline = HudOutline
)

private val ApexShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ApexDarkColorScheme,
        typography = AppTypography,
        shapes = ApexShapes,
        content = content
    )
}
