package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FinanToolLightScheme = lightColorScheme(
    primary = Navy900,
    onPrimary = PureWhite,
    primaryContainer = Navy100,
    onPrimaryContainer = Navy900,
    secondary = Emerald600,
    onSecondary = PureWhite,
    secondaryContainer = Emerald50,
    onSecondaryContainer = Emerald700,
    tertiary = Sky600,
    onTertiary = PureWhite,
    tertiaryContainer = SkyContainer,
    onTertiaryContainer = Navy900,
    background = Slate50,
    onBackground = Slate900,
    surface = PureWhite,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate500,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = ColorTokens.SurfaceLow,
    surfaceContainer = Slate100,
    surfaceContainerHigh = Navy50,
    surfaceContainerHighest = Navy100,
    outline = Slate200,
    outlineVariant = ColorTokens.BorderSubtle,
    error = SoftRose,
    onError = PureWhite,
    errorContainer = SoftRoseContainer,
    onErrorContainer = SoftRose,
)

private val FinanToolDarkScheme = darkColorScheme(
    primary = Emerald400,
    onPrimary = Navy950,
    primaryContainer = Navy700,
    onPrimaryContainer = PureWhite,
    secondary = Emerald500,
    onSecondary = Navy950,
    secondaryContainer = ColorTokens.DarkEmeraldContainer,
    onSecondaryContainer = Emerald400,
    tertiary = Sky600,
    onTertiary = PureWhite,
    background = Navy950,
    onBackground = PureWhite,
    surface = Navy900,
    onSurface = PureWhite,
    surfaceVariant = Navy800,
    onSurfaceVariant = Slate400,
    surfaceContainerLowest = Navy950,
    surfaceContainerLow = Navy900,
    surfaceContainer = Navy800,
    surfaceContainerHigh = Navy700,
    surfaceContainerHighest = Navy600,
    outline = Navy600,
    outlineVariant = Navy700,
    error = ColorTokens.DarkError,
    onError = Navy950,
    errorContainer = ColorTokens.DarkErrorContainer,
    onErrorContainer = ColorTokens.DarkError,
)

private object ColorTokens {
    val SurfaceLow = androidx.compose.ui.graphics.Color(0xFFFAFBFD)
    val BorderSubtle = androidx.compose.ui.graphics.Color(0xFFEBF0F6)
    val DarkEmeraldContainer = androidx.compose.ui.graphics.Color(0xFF0A3229)
    val DarkError = androidx.compose.ui.graphics.Color(0xFFFCA5A5)
    val DarkErrorContainer = androidx.compose.ui.graphics.Color(0xFF450A0A)
}

val FinanToolShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FinanToolTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Keep intentional deep-navy/white/emerald branding instead of random wallpaper dynamic color
    val colorScheme = if (darkTheme) FinanToolDarkScheme else FinanToolLightScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = FinanToolTypography,
        shapes = FinanToolShapes,
        content = content,
    )
}
