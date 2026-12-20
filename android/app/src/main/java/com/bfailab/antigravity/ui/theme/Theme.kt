package com.bfailab.antigravity.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AntigravityDarkScheme = darkColorScheme(
    primary = AgyColors.OrbitalIndigo,
    onPrimary = AgyColors.TextPrimary,
    primaryContainer = AgyColors.OrbitalIndigoContainer,
    onPrimaryContainer = AgyColors.OrbitalIndigoSoft,
    secondary = AgyColors.PlasmaCyan,
    onSecondary = AgyColors.ObsidianBg,
    secondaryContainer = AgyColors.PlasmaCyanContainer,
    onSecondaryContainer = AgyColors.PlasmaCyan,
    tertiary = AgyColors.SignalEmerald,
    background = AgyColors.ObsidianBg,
    onBackground = AgyColors.TextPrimary,
    surface = AgyColors.CardSurface,
    onSurface = AgyColors.TextPrimary,
    surfaceVariant = AgyColors.ElevatedSurface,
    onSurfaceVariant = AgyColors.TextSecondary,
    outline = AgyColors.HairlineBorder,
    outlineVariant = AgyColors.SubtleBorder,
    error = AgyColors.CrimsonAlert,
    errorContainer = AgyColors.CrimsonContainer,
)

@Composable
fun AntigravityTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AntigravityDarkScheme,
        typography = AntigravityTypography,
        content = content,
    )
}
