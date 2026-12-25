package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

val LocalOledMode = compositionLocalOf { false }

private val AxonDarkColorScheme = darkColorScheme(
    primary = LabCyan,
    onPrimary = LabBgDeep,
    primaryContainer = LabCyanDim,
    onPrimaryContainer = LabTextPrimary,
    secondary = LabEmerald,
    onSecondary = LabBgDeep,
    secondaryContainer = LabEmeraldDim,
    onSecondaryContainer = LabTextPrimary,
    tertiary = LabAmber,
    onTertiary = LabBgDeep,
    tertiaryContainer = LabAmberDim,
    onTertiaryContainer = LabTextPrimary,
    error = LabCoral,
    onError = LabBgDeep,
    errorContainer = LabCoralDim,
    onErrorContainer = LabTextPrimary,
    background = LabBgDeep,
    onBackground = LabTextPrimary,
    surface = LabSurface,
    onSurface = LabTextPrimary,
    surfaceVariant = LabSurfaceElevated,
    onSurfaceVariant = LabTextSecondary,
    surfaceContainerLowest = LabBgDeep,
    surfaceContainerLow = LabSurface,
    surfaceContainer = LabSurfaceElevated,
    surfaceContainerHigh = LabSurfaceHighest,
    surfaceContainerHighest = LabSurfaceHighest,
    outline = LabBorderSubtle,
    outlineVariant = LabBorderSubtle.copy(alpha = 0.55f)
)

private val AxonOledColorScheme = darkColorScheme(
    primary = LabCyan,
    onPrimary = OledBgPure,
    primaryContainer = LabCyanDim,
    onPrimaryContainer = LabTextPrimary,
    secondary = LabEmerald,
    onSecondary = OledBgPure,
    secondaryContainer = LabEmeraldDim,
    onSecondaryContainer = LabTextPrimary,
    tertiary = LabAmber,
    onTertiary = OledBgPure,
    tertiaryContainer = LabAmberDim,
    onTertiaryContainer = LabTextPrimary,
    error = LabCoral,
    onError = OledBgPure,
    errorContainer = LabCoralDim,
    onErrorContainer = LabTextPrimary,
    background = OledBgPure,
    onBackground = LabTextPrimary,
    surface = OledSurface,
    onSurface = LabTextPrimary,
    surfaceVariant = OledSurfaceElevated,
    onSurfaceVariant = LabTextSecondary,
    surfaceContainerLowest = OledBgPure,
    surfaceContainerLow = OledSurface,
    surfaceContainer = OledSurfaceElevated,
    surfaceContainerHigh = OledSurfaceHighest,
    surfaceContainerHighest = OledSurfaceHighest,
    outline = OledBorderCrisp,
    outlineVariant = OledBorderCrisp.copy(alpha = 0.75f)
)

val AxonShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AxonLabTheme(
    oledMode: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalOledMode provides oledMode) {
        MaterialTheme(
            colorScheme = if (oledMode) AxonOledColorScheme else AxonDarkColorScheme,
            typography = AxonTypography,
            shapes = AxonShapes,
            content = content
        )
    }
}
