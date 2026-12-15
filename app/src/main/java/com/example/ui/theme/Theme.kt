package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NeednestLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldPrimaryContainer,
    onPrimaryContainer = EmeraldOnPrimaryContainer,
    secondary = SageSecondary,
    onSecondary = SageOnSecondary,
    secondaryContainer = SageSecondaryContainer,
    onSecondaryContainer = SageOnSecondaryContainer,
    tertiary = WarmAmberTertiary,
    onTertiary = WarmAmberOnTertiary,
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = WarmAmberOnTertiaryContainer,
    error = NeednestError,
    onError = NeednestOnError,
    errorContainer = NeednestErrorContainer,
    onErrorContainer = NeednestOnErrorContainer,
    background = CreamBackground,
    onBackground = ForestInk,
    surface = CrispWhiteSurface,
    onSurface = ForestInk,
    surfaceVariant = SoftMintSurfaceVariant,
    onSurfaceVariant = MutedForestInk,
    outline = SoftBorderOutline,
    outlineVariant = SubtleOutlineVariant,
    surfaceContainerLowest = CrispWhiteSurface,
    surfaceContainerLow = ColorTokens.SurfaceLow,
    surfaceContainer = ColorTokens.SurfaceMid,
    surfaceContainerHigh = SoftMintSurfaceVariant
)

private object ColorTokens {
    val SurfaceLow = androidx.compose.ui.graphics.Color(0xFFF4FAF6)
    val SurfaceMid = androidx.compose.ui.graphics.Color(0xFFEEF6F1)
}

private val NeednestDarkColorScheme = darkColorScheme(
    primary = DarkEmeraldPrimary,
    onPrimary = DarkEmeraldOnPrimary,
    primaryContainer = DarkEmeraldPrimaryContainer,
    onPrimaryContainer = DarkEmeraldOnPrimaryContainer,
    secondary = DarkEmeraldPrimary,
    onSecondary = DarkEmeraldOnPrimary,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkOnSurface,
    tertiary = WarmAmberContainer,
    onTertiary = WarmAmberOnTertiaryContainer,
    error = NeednestErrorContainer,
    onError = NeednestOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = MutedForestInk
)

val NeednestShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun NeednestTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NeednestDarkColorScheme else NeednestLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NeednestTypography,
        shapes = NeednestShapes,
        content = content
    )
}
