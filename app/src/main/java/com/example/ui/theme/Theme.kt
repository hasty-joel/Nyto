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
import com.example.core.model.ThemeMode

data class NytoExtraColors(
    val isDark: Boolean,
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val cardBorder: Color,
    val cardBorderAccent: Color,
    val binaryCyan: Color,
    val binaryBlue: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val warningContainer: Color,
    val dangerContainer: Color,
    val dimText: Color
)

private val DarkExtraColors = NytoExtraColors(
    isDark = true,
    glassSurface = Color(0xCC0B1526),
    glassSurfaceStrong = Color(0xEB0B1526),
    cardBorder = NytoBorderDark,
    cardBorderAccent = NytoBorderCyanGlow,
    binaryCyan = NytoElectricCyan,
    binaryBlue = NytoBlue,
    success = NytoSuccess,
    warning = NytoWarning,
    danger = NytoDanger,
    warningContainer = NytoWarningContainer,
    dangerContainer = NytoDangerContainer,
    dimText = NytoDimSlate
)

private val LightExtraColors = NytoExtraColors(
    isDark = false,
    glassSurface = Color(0xEBF8FAFD),
    glassSurfaceStrong = Color(0xF7FFFFFF),
    cardBorder = NytoLightBorder,
    cardBorderAccent = Color(0x550891B2),
    binaryCyan = NytoLightCyanAccent,
    binaryBlue = NytoLightBlueAccent,
    success = Color(0xFF0D9488),
    warning = Color(0xFFD97706),
    danger = Color(0xFFE11D48),
    warningContainer = Color(0xFFFEF3C7),
    dangerContainer = Color(0xFFFFE4E6),
    dimText = Color(0xFF6B7C93)
)

val LocalNytoColors = staticCompositionLocalOf { DarkExtraColors }

private val NytoDarkColorScheme = darkColorScheme(
    primary = NytoElectricCyan,
    onPrimary = NytoNearBlack,
    primaryContainer = NytoCyanContainerDark,
    onPrimaryContainer = NytoElectricCyan,
    secondary = NytoBlue,
    onSecondary = NytoWhite,
    secondaryContainer = NytoBlueContainerDark,
    onSecondaryContainer = NytoWhite,
    tertiary = NytoSuccess,
    onTertiary = NytoNearBlack,
    background = NytoNearBlack,
    onBackground = NytoWhite,
    surface = NytoDarkNavy,
    onSurface = NytoWhite,
    surfaceVariant = NytoSurfaceElevated,
    onSurfaceVariant = NytoMutedSlate,
    surfaceContainerLowest = NytoNearBlack,
    surfaceContainerLow = NytoDarkNavy,
    surfaceContainer = NytoSurfaceElevated,
    surfaceContainerHigh = NytoSurfaceHigh,
    surfaceContainerHighest = Color(0xFF1C2E4E),
    outline = NytoBorderDark,
    outlineVariant = Color(0xFF15253E),
    error = NytoDanger,
    onError = NytoNearBlack,
    errorContainer = NytoDangerContainer,
    onErrorContainer = NytoDanger
)

private val NytoLightColorScheme = lightColorScheme(
    primary = NytoLightBlueAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDF3FA),
    onPrimaryContainer = Color(0xFF063747),
    secondary = NytoLightCyanAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEBFF),
    onSecondaryContainer = Color(0xFF0B2E58),
    tertiary = Color(0xFF0D9488),
    onTertiary = Color.White,
    background = NytoLightBg,
    onBackground = NytoLightInk,
    surface = NytoLightSurface,
    onSurface = NytoLightInk,
    surfaceVariant = NytoLightSurfaceVariant,
    onSurfaceVariant = NytoLightMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFE),
    surfaceContainer = NytoLightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFDCE5F2),
    surfaceContainerHighest = Color(0xFFCFDAEB),
    outline = NytoLightBorder,
    outlineVariant = Color(0xFFE3EAF4),
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337)
)

val NytoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NytoTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (isDark) NytoDarkColorScheme else NytoLightColorScheme
    val extraColors = if (isDark) DarkExtraColors else LightExtraColors

    CompositionLocalProvider(LocalNytoColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NytoTypography,
            shapes = NytoShapes,
            content = content
        )
    }
}
