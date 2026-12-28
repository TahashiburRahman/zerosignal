package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class SignalExtras(
    val liveGreen: Color,
    val liveGreenContainer: Color,
    val warningAmber: Color,
    val warningAmberContainer: Color,
    val subtleOutline: Color,
    val surfaceElevated: Color,
)

val LocalSignalExtras = staticCompositionLocalOf {
    SignalExtras(
        liveGreen = SignalGreen,
        liveGreenContainer = SignalGreenContainer,
        warningAmber = SignalAmber,
        warningAmberContainer = SignalAmberContainer,
        subtleOutline = OutlineSubtleDark,
        surfaceElevated = CharcoalContainerHigh,
    )
}

private val ZeroSignalDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = SignalGreen,
    onSecondary = OnSignalGreen,
    secondaryContainer = SignalGreenContainer,
    onSecondaryContainer = SignalGreen,
    tertiary = SignalAmber,
    onTertiary = Color(0xFF2B1C00),
    tertiaryContainer = SignalAmberContainer,
    onTertiaryContainer = SignalAmber,
    error = SignalRed,
    onError = Color(0xFF2A0000),
    errorContainer = SignalRedContainer,
    onErrorContainer = SignalRed,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = CharcoalSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = CharcoalContainer,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = CharcoalContainerLowest,
    surfaceContainerLow = CharcoalContainerLow,
    surfaceContainer = CharcoalContainer,
    surfaceContainerHigh = CharcoalContainerHigh,
    surfaceContainerHighest = CharcoalContainerHighest,
    outline = OutlineDark,
    outlineVariant = OutlineSubtleDark,
)

private val ZeroSignalLightColorScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = OnCyanContainerLight,
    secondary = GreenSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = GreenContainerLight,
    onSecondaryContainer = OnGreenContainerLight,
    tertiary = Color(0xFF8C6200),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE6A8),
    onTertiaryContainer = Color(0xFF2B1C00),
    error = Color(0xFFC62828),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = SlateBgLight,
    onBackground = TextPrimaryLight,
    surface = SurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = ContainerLight,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = SurfaceLight,
    surfaceContainerLow = ContainerLowLight,
    surfaceContainer = ContainerLight,
    surfaceContainerHigh = ContainerHighLight,
    surfaceContainerHighest = ContainerHighestLight,
    outline = OutlineLight,
    outlineVariant = OutlineSubtleLight,
)

val ZeroSignalShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ZeroSignalTheme(
    themeMode: String = "DARK",
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        "LIGHT" -> false
        "SYSTEM" -> isSystemInDarkTheme()
        else -> true
    }

    val colorScheme = if (isDark) ZeroSignalDarkColorScheme else ZeroSignalLightColorScheme
    val extras = if (isDark) {
        SignalExtras(
            liveGreen = SignalGreen,
            liveGreenContainer = SignalGreenContainer,
            warningAmber = SignalAmber,
            warningAmberContainer = SignalAmberContainer,
            subtleOutline = OutlineSubtleDark,
            surfaceElevated = CharcoalContainerHigh,
        )
    } else {
        SignalExtras(
            liveGreen = GreenSecondaryLight,
            liveGreenContainer = GreenContainerLight,
            warningAmber = Color(0xFF9C6B00),
            warningAmberContainer = Color(0xFFFFE8AD),
            subtleOutline = OutlineSubtleLight,
            surfaceElevated = ContainerHighLight,
        )
    }

    CompositionLocalProvider(LocalSignalExtras provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ZeroSignalTypography,
            shapes = ZeroSignalShapes,
            content = content,
        )
    }
}
