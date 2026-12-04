package com.example.ui.vip

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.vip.AcceptanceStatus

data class VipStatusPalette(
    val content: Color,
    val container: Color,
)

object VipColors {
    val CrimsonPrimary = Color(0xFFB71C1C)
    val CrimsonDeep = Color(0xFF7F0000)
    val AmberGold = Color(0xFF8C5D00)

    val EmeraldLight = Color(0xFF1B7A4B)
    val EmeraldContainerLight = Color(0xFFD5F5E3)
    val EmeraldDark = Color(0xFF6FE3A4)
    val EmeraldContainerDark = Color(0xFF0E3D25)

    val DualGoldLight = Color(0xFF9E6B00)
    val DualGoldContainerLight = Color(0xFFFFF0C2)
    val DualGoldDark = Color(0xFFF7BE48)
    val DualGoldContainerDark = Color(0xFF4A3200)

    val PatternIndigoLight = Color(0xFF2E4D9E)
    val PatternIndigoContainerLight = Color(0xFFDCE4FF)
    val PatternIndigoDark = Color(0xFFAEC6FF)
    val PatternIndigoContainerDark = Color(0xFF1C2D5A)

    val GeminiSapphire = Color(0xFF1A73E8)
    val GeminiViolet = Color(0xFF7C4DFF)
    val GeminiSurfaceLight = Color(0xFFF1F5FF)
    val GeminiSurfaceDark = Color(0xFF181E30)

    @Composable
    fun statusPalette(status: AcceptanceStatus, darkTheme: Boolean = isSystemInDarkTheme()): VipStatusPalette {
        return when (status) {
            AcceptanceStatus.ACCEPTED_REFERENCE_ONLY -> if (darkTheme) {
                VipStatusPalette(EmeraldDark, EmeraldContainerDark)
            } else {
                VipStatusPalette(EmeraldLight, EmeraldContainerLight)
            }
            AcceptanceStatus.ACCEPTED_DUAL -> if (darkTheme) {
                VipStatusPalette(DualGoldDark, DualGoldContainerDark)
            } else {
                VipStatusPalette(DualGoldLight, DualGoldContainerLight)
            }
            AcceptanceStatus.ACCEPTED_PATTERN_ONLY -> if (darkTheme) {
                VipStatusPalette(PatternIndigoDark, PatternIndigoContainerDark)
            } else {
                VipStatusPalette(PatternIndigoLight, PatternIndigoContainerLight)
            }
            AcceptanceStatus.REJECTED -> VipStatusPalette(
                content = MaterialTheme.colorScheme.error,
                container = MaterialTheme.colorScheme.errorContainer,
            )
        }
    }
}
