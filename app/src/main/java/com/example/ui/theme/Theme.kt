package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FinancialOsColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = OnEmerald,
    primaryContainer = EmeraldMutedBg,
    onPrimaryContainer = EmeraldBright,
    secondary = CyanInfo,
    onSecondary = NavyMidnight,
    secondaryContainer = CyanMutedBg,
    onSecondaryContainer = CyanInfo,
    tertiary = AmberWarning,
    onTertiary = NavyMidnight,
    tertiaryContainer = AmberMutedBg,
    onTertiaryContainer = AmberWarning,
    error = CoralAlert,
    onError = IvoryText,
    errorContainer = CoralMutedBg,
    onErrorContainer = CoralAlert,
    background = NavyMidnight,
    onBackground = IvoryText,
    surface = SlateElevated,
    onSurface = IvoryText,
    surfaceVariant = SlateContainer,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = NavyMidnight,
    surfaceContainerLow = NavyDeep,
    surfaceContainer = SlateElevated,
    surfaceContainerHigh = SlateContainer,
    surfaceContainerHighest = SlateCardHighest,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
)

private val FinancialOsShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun FinancialOsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FinancialOsColorScheme,
        typography = FinancialTypography,
        shapes = FinancialOsShapes,
        content = content
    )
}
