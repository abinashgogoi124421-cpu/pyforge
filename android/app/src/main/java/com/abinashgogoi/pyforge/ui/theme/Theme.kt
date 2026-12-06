package com.abinashgogoi.pyforge.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val PfGreen = Color(0xFF43E19B)
val PfBlue = Color(0xFF7CC7FF)
val PfAmber = Color(0xFFF2B84B)
val PfRed = Color(0xFFFF6B6B)

private val DarkColors = darkColorScheme(
    primary = PfGreen,
    onPrimary = Color(0xFF04110B),
    primaryContainer = Color(0xFF123326),
    onPrimaryContainer = Color(0xFFA9F5D4),
    secondary = PfBlue,
    onSecondary = Color(0xFF04121C),
    secondaryContainer = Color(0xFF152E3E),
    onSecondaryContainer = Color(0xFFCBE8FF),
    tertiary = PfAmber,
    onTertiary = Color(0xFF1D1403),
    tertiaryContainer = Color(0xFF3A2A0C),
    onTertiaryContainer = Color(0xFFFFE3AE),
    error = PfRed,
    onError = Color(0xFF2A0505),
    errorContainer = Color(0xFF3A1111),
    onErrorContainer = Color(0xFFFFD4D4),
    background = Color(0xFF0B0F14),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF0F151C),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1B2530),
    onSurfaceVariant = Color(0xFF9FB0C0),
    surfaceContainer = Color(0xFF131B23),
    surfaceContainerHigh = Color(0xFF18222C),
    surfaceContainerHighest = Color(0xFF1D2833),
    outline = Color(0xFF2A3644),
    outlineVariant = Color(0xFF1F2A35),
    inverseSurface = Color(0xFFE6EDF3),
    inverseOnSurface = Color(0xFF111820),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0C7C55),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBDF2DA),
    onPrimaryContainer = Color(0xFF002518),
    secondary = Color(0xFF1B6A9C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1E8FA),
    onSecondaryContainer = Color(0xFF001E31),
    tertiary = Color(0xFF8A6100),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE3AE),
    onTertiaryContainer = Color(0xFF2A1D00),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF6F8FA),
    onBackground = Color(0xFF101820),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101820),
    surfaceVariant = Color(0xFFE9EEF4),
    onSurfaceVariant = Color(0xFF4A5A68),
    surfaceContainer = Color(0xFFF0F4F8),
    surfaceContainerHigh = Color(0xFFE8EEF4),
    surfaceContainerHighest = Color(0xFFE1E8EF),
    outline = Color(0xFFB9C4CE),
    outlineVariant = Color(0xFFD7DFE6),
    inverseSurface = Color(0xFF1B2530),
    inverseOnSurface = Color(0xFFF1F5F9),
)

private val PfTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.6.sp,
    ),
)

val MonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 13.sp,
    lineHeight = 19.sp,
)

@Composable
fun PyForgeTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = PfTypography,
        content = content,
    )
}
