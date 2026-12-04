package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val LocalIsDarkTheme = compositionLocalOf { false }
val LocalOledProMode = compositionLocalOf { false }

private fun buildDarkColorScheme(accent: Color) = darkColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = lerp(Color(0xFF191B23), accent, 0.34f),
    onPrimaryContainer = lerp(accent, Color.White, 0.72f),
    secondary = SignalEmerald,
    onSecondary = Color.Black,
    secondaryContainer = SignalEmeraldDark,
    onSecondaryContainer = SignalEmeraldContainer,
    tertiary = SignalAmber,
    onTertiary = Color.Black,
    tertiaryContainer = SignalAmberDark,
    onTertiaryContainer = SignalAmberContainer,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondaryDark,
    outline = ObsidianOutline,
    error = Color(0xFFFF5252),
    onError = Color.Black,
)

private fun buildOledColorScheme(accent: Color) = darkColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = lerp(Color(0xFF0A0D16), accent, 0.34f),
    onPrimaryContainer = lerp(accent, Color.White, 0.78f),
    secondary = SignalEmerald,
    onSecondary = Color.Black,
    secondaryContainer = SignalEmeraldDark,
    onSecondaryContainer = SignalEmeraldContainer,
    tertiary = SignalAmber,
    onTertiary = Color.Black,
    tertiaryContainer = SignalAmberDark,
    onTertiaryContainer = SignalAmberContainer,
    background = OledPureBlack,
    onBackground = TextPrimaryDark,
    surface = OledSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = OledSurfaceHigh,
    onSurfaceVariant = TextSecondaryDark,
    outline = OledOutline,
    error = Color(0xFFFF5252),
    onError = Color.Black,
)

private fun buildLightColorScheme(accent: Color) = lightColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = lerp(Color.White, accent, 0.14f),
    onPrimaryContainer = lerp(accent, Color.Black, 0.42f),
    secondary = Color(0xFF008738),
    onSecondary = Color.White,
    secondaryContainer = SignalEmeraldContainer,
    onSecondaryContainer = Color(0xFF00210B),
    tertiary = Color(0xFFC75B00),
    onTertiary = Color.White,
    tertiaryContainer = SignalAmberContainer,
    onTertiaryContainer = Color(0xFF331500),
    background = AlabasterBg,
    onBackground = TextPrimaryLight,
    surface = AlabasterSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = AlabasterSurfaceHigh,
    onSurfaceVariant = TextSecondaryLight,
    outline = AlabasterOutline,
    error = VodafoneDeepRed,
    onError = Color.White,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun RedCounterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    oledMode: Boolean = false,
    dynamicColor: Boolean = false,
    accentColor: Color = VodafoneCrimson,
    content: @Composable () -> Unit,
) {
    val effectiveDark = darkTheme || oledMode
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 120),
        label = "theme_accent",
    )

    val colorScheme = when {
        oledMode -> buildOledColorScheme(animatedAccent)
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        effectiveDark -> buildDarkColorScheme(animatedAccent)
        else -> buildLightColorScheme(animatedAccent)
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides effectiveDark,
        LocalOledProMode provides oledMode,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
