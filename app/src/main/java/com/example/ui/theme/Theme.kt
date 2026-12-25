package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val APKJetDarkColorScheme = darkColorScheme(
    primary = AccentWhite,
    onPrimary = OnAccent,
    primaryContainer = BgElevated,
    onPrimaryContainer = TextPrimary,
    secondary = TextSecondary,
    onSecondary = OnAccent,
    secondaryContainer = BgSecondary,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusRunning,
    onTertiary = OnAccent,
    background = BgPrimary,
    onBackground = TextPrimary,
    surface = BgPrimary,
    onSurface = TextPrimary,
    surfaceVariant = BgSecondary,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = BgCode,
    surfaceContainerLow = BgChrome,
    surfaceContainer = BgSecondary,
    surfaceContainerHigh = BgInput,
    surfaceContainerHighest = BgElevated,
    outline = BorderSubtle,
    outlineVariant = BorderStrong,
    error = StatusDeleted,
    onError = OnAccent,
    errorContainer = StatusDeletedBg,
    onErrorContainer = StatusDeleted
)

private val APKJetLightColorScheme = lightColorScheme(
    primary = OnAccent,
    onPrimary = AccentWhite,
    primaryContainer = LightBgInput,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightTextSecondary,
    onSecondary = AccentWhite,
    secondaryContainer = LightBgSecondary,
    onSecondaryContainer = LightTextPrimary,
    background = LightBgPrimary,
    onBackground = LightTextPrimary,
    surface = LightBgPrimary,
    onSurface = LightTextPrimary,
    surfaceVariant = LightBgSecondary,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightBgSecondary,
    surfaceContainerLow = LightBgPrimary,
    surfaceContainer = LightBgSecondary,
    surfaceContainerHigh = LightBgInput,
    surfaceContainerHighest = LightBorder,
    outline = LightBorder,
    outlineVariant = LightTextSecondary,
    error = StatusDeleted,
    onError = AccentWhite
)

val APKJetShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun APKJetTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) APKJetDarkColorScheme else APKJetLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = APKJetTypography,
        shapes = APKJetShapes,
        content = content
    )
}
