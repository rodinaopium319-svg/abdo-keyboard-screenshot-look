package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SemanticColors(
    val success: Color = SuccessGreenLight,
    val warning: Color = WarningAmberLight,
    val navyBanner: Color = DeepNavy,
    val navyBannerSecondary: Color = SlateBlue
)

val LocalSemanticColors = staticCompositionLocalOf { SemanticColors() }

private val DarkColorScheme = darkColorScheme(
    primary = CobaltBlueDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0A2E5C),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = TealAccent,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF173642),
    onSecondaryContainer = Color(0xFFCFF4FB),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    outline = DarkOutline,
    error = DangerRedDark,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = CobaltBlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF002B5E),
    secondary = TealAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9F3F8),
    onSecondaryContainer = Color(0xFF073B47),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = LightOutline,
    error = DangerRedLight,
    onError = Color.White
)

@Composable
fun AbdoPoliceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semantic = if (darkTheme) {
        SemanticColors(
            success = SuccessGreenDark,
            warning = WarningAmberDark,
            navyBanner = DeepNavy,
            navyBannerSecondary = SlateBlue
        )
    } else {
        SemanticColors(
            success = SuccessGreenLight,
            warning = WarningAmberLight,
            navyBanner = DeepNavy,
            navyBannerSecondary = SlateBlue
        )
    }

    CompositionLocalProvider(LocalSemanticColors provides semantic) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
