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
import com.example.model.AppThemePalette

val LocalIsDarkTheme = compositionLocalOf { false }
val LocalOledProMode = compositionLocalOf { false }
val LocalThemePalette = compositionLocalOf { AppThemePalette.GEMINI_SAPPHIRE }

private data class PaletteAccentBundle(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val darkBg: Color,
    val darkSurface: Color,
    val darkSurfaceHigh: Color,
    val darkOutline: Color,
    val lightBg: Color,
    val lightSurface: Color,
    val lightSurfaceHigh: Color,
    val lightOutline: Color,
)

private fun resolvePaletteBundle(
    palette: AppThemePalette,
    counterAccent: Color,
): PaletteAccentBundle = when (palette) {
    AppThemePalette.GEMINI_SAPPHIRE -> PaletteAccentBundle(
        primary = counterAccent,
        secondary = SignalEmerald,
        tertiary = GeminiViolet,
        darkBg = ObsidianBg,
        darkSurface = ObsidianSurface,
        darkSurfaceHigh = ObsidianSurfaceHigh,
        darkOutline = ObsidianOutline,
        lightBg = AlabasterBg,
        lightSurface = AlabasterSurface,
        lightSurfaceHigh = AlabasterSurfaceHigh,
        lightOutline = AlabasterOutline,
    )
    AppThemePalette.ROYAL_GOLD -> PaletteAccentBundle(
        primary = Color(0xFFD99B00),
        secondary = Color(0xFF00C853),
        tertiary = Color(0xFFF5C451),
        darkBg = Color(0xFF0D0B07),
        darkSurface = Color(0xFF16130C),
        darkSurfaceHigh = Color(0xFF221D13),
        darkOutline = Color(0xFF3A3120),
        lightBg = Color(0xFFFDFBF5),
        lightSurface = Color(0xFFFFFFFF),
        lightSurfaceHigh = Color(0xFFF5EFE0),
        lightOutline = Color(0xFFE3D8BD),
    )
    AppThemePalette.CARBON_DARK -> PaletteAccentBundle(
        primary = Color(0xFF00B86B),
        secondary = Color(0xFF00BCD4),
        tertiary = Color(0xFFFF9100),
        darkBg = Color(0xFF0B0E11),
        darkSurface = Color(0xFF12171D),
        darkSurfaceHigh = Color(0xFF1A222B),
        darkOutline = Color(0xFF283442),
        lightBg = Color(0xFFF4F8F7),
        lightSurface = Color(0xFFFFFFFF),
        lightSurfaceHigh = Color(0xFFE8F0EE),
        lightOutline = Color(0xFFCFDDD9),
    )
    AppThemePalette.CRYSTAL_DAY -> PaletteAccentBundle(
        primary = Color(0xFF0284C7),
        secondary = Color(0xFF1A73E8),
        tertiary = Color(0xFF7C4DFF),
        darkBg = Color(0xFF09101B),
        darkSurface = Color(0xFF101928),
        darkSurfaceHigh = Color(0xFF18253A),
        darkOutline = Color(0xFF273955),
        lightBg = Color(0xFFF2F7FF),
        lightSurface = Color(0xFFFFFFFF),
        lightSurfaceHigh = Color(0xFFE6EFFD),
        lightOutline = Color(0xFFCDDDF7),
    )
}

private fun buildDarkColorScheme(bundle: PaletteAccentBundle) = darkColorScheme(
    primary = bundle.primary,
    onPrimary = Color.White,
    primaryContainer = lerp(bundle.darkSurfaceHigh, bundle.primary, 0.34f),
    onPrimaryContainer = lerp(bundle.primary, Color.White, 0.72f),
    secondary = bundle.secondary,
    onSecondary = Color.Black,
    secondaryContainer = SignalEmeraldDark,
    onSecondaryContainer = SignalEmeraldContainer,
    tertiary = bundle.tertiary,
    onTertiary = Color.Black,
    tertiaryContainer = SignalAmberDark,
    onTertiaryContainer = SignalAmberContainer,
    background = bundle.darkBg,
    onBackground = TextPrimaryDark,
    surface = bundle.darkSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = bundle.darkSurfaceHigh,
    onSurfaceVariant = TextSecondaryDark,
    outline = bundle.darkOutline,
    error = Color(0xFFFF5252),
    onError = Color.Black,
)

private fun buildOledColorScheme(bundle: PaletteAccentBundle) = darkColorScheme(
    primary = bundle.primary,
    onPrimary = Color.White,
    primaryContainer = lerp(Color(0xFF0A0D16), bundle.primary, 0.34f),
    onPrimaryContainer = lerp(bundle.primary, Color.White, 0.78f),
    secondary = bundle.secondary,
    onSecondary = Color.Black,
    secondaryContainer = SignalEmeraldDark,
    onSecondaryContainer = SignalEmeraldContainer,
    tertiary = bundle.tertiary,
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

private fun buildLightColorScheme(bundle: PaletteAccentBundle) = lightColorScheme(
    primary = bundle.primary,
    onPrimary = Color.White,
    primaryContainer = lerp(Color.White, bundle.primary, 0.14f),
    onPrimaryContainer = lerp(bundle.primary, Color.Black, 0.42f),
    secondary = lerp(bundle.secondary, Color.Black, 0.22f),
    onSecondary = Color.White,
    secondaryContainer = SignalEmeraldContainer,
    onSecondaryContainer = Color(0xFF00210B),
    tertiary = lerp(bundle.tertiary, Color.Black, 0.15f),
    onTertiary = Color.White,
    tertiaryContainer = SignalAmberContainer,
    onTertiaryContainer = Color(0xFF331500),
    background = bundle.lightBg,
    onBackground = TextPrimaryLight,
    surface = bundle.lightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = bundle.lightSurfaceHigh,
    onSurfaceVariant = TextSecondaryLight,
    outline = bundle.lightOutline,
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
    themePalette: AppThemePalette = AppThemePalette.GEMINI_SAPPHIRE,
    content: @Composable () -> Unit,
) {
    val effectiveDark = darkTheme || oledMode
    val bundle = resolvePaletteBundle(themePalette, accentColor)
    val animatedAccent by animateColorAsState(
        targetValue = bundle.primary,
        animationSpec = tween(durationMillis = 120),
        label = "theme_accent",
    )
    val animatedBundle = bundle.copy(primary = animatedAccent)

    val colorScheme = when {
        oledMode -> buildOledColorScheme(animatedBundle)
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        effectiveDark -> buildDarkColorScheme(animatedBundle)
        else -> buildLightColorScheme(animatedBundle)
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides effectiveDark,
        LocalOledProMode provides oledMode,
        LocalThemePalette provides themePalette,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
