package com.example.ui.vip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalOledProMode
import com.example.vip.AnalyzedNumber
import com.example.vip.PatternId
import com.example.vip.ReferenceUnitCategory

enum class AnatomyTone {
    PREFIX,
    GOLD,
    VIOLET,
    EMERALD,
    CYAN,
    NEUTRAL,
}

data class AnatomySegment(
    val text: String,
    val label: String,
    val tone: AnatomyTone,
)

object VisualAnatomyBuilder {

    fun buildSegments(item: AnalyzedNumber): List<AnatomySegment> {
        val part = item.bestPartition
        if (part != null) {
            return part.units.map { unit ->
                val (label, tone) = when (unit.category) {
                    ReferenceUnitCategory.SPECIAL -> "بادئة" to AnatomyTone.PREFIX
                    ReferenceUnitCategory.SEXTUPLE -> "سداسي" to AnatomyTone.GOLD
                    ReferenceUnitCategory.QUINT -> "خماسي" to AnatomyTone.GOLD
                    ReferenceUnitCategory.QUAD -> "رباعي" to AnatomyTone.VIOLET
                    ReferenceUnitCategory.TRIPLE -> "ثلاثي" to AnatomyTone.EMERALD
                    ReferenceUnitCategory.DOUBLE -> "ثنائي" to AnatomyTone.CYAN
                    ReferenceUnitCategory.SINGLE -> "آحاد" to AnatomyTone.NEUTRAL
                }
                AnatomySegment(text = unit.code, label = label, tone = tone)
            }
        }

        val s = item.number
        val pat = item.matchedPatterns.firstOrNull()
        if (s.length == 11 && pat != null) {
            return when (pat) {
                PatternId.PATTERN_4 -> listOf(
                    AnatomySegment(s.substring(0, 3), "بادئة", AnatomyTone.PREFIX),
                    AnatomySegment(s.substring(3, 5), "AA", AnatomyTone.GOLD),
                    AnatomySegment(s.substring(5, 7), "BB", AnatomyTone.EMERALD),
                    AnatomySegment(s.substring(7, 9), "CC", AnatomyTone.VIOLET),
                    AnatomySegment(s.substring(9, 11), "DD", AnatomyTone.CYAN),
                )
                PatternId.PATTERN_3 -> listOf(
                    AnatomySegment(s.substring(0, 3), "بادئة", AnatomyTone.PREFIX),
                    AnatomySegment(s.substring(3, 5), "AB", AnatomyTone.GOLD),
                    AnatomySegment(s.substring(5, 7), "AB", AnatomyTone.GOLD),
                    AnatomySegment(s.substring(7, 9), "CD", AnatomyTone.EMERALD),
                    AnatomySegment(s.substring(9, 11), "CD", AnatomyTone.EMERALD),
                )
                PatternId.PATTERN_2 -> listOf(
                    AnatomySegment(s.substring(0, 3), "بادئة", AnatomyTone.PREFIX),
                    AnatomySegment(s.substring(3, 7), "ABCD", AnatomyTone.GOLD),
                    AnatomySegment(s.substring(7, 11), "ABCD", AnatomyTone.GOLD),
                )
                PatternId.PATTERN_5 -> listOf(
                    AnatomySegment(s.substring(0, 3), "بادئة", AnatomyTone.PREFIX),
                    AnatomySegment(s.substring(3, 7), "مرآة ↗", AnatomyTone.VIOLET),
                    AnatomySegment(s.substring(7, 11), "↙ مرآة", AnatomyTone.CYAN),
                )
                PatternId.PATTERN_6 -> listOf(
                    AnatomySegment(s.substring(0, 3), "بادئة", AnatomyTone.PREFIX),
                    AnatomySegment(s.substring(3, 8), "تناظر", AnatomyTone.GOLD),
                    AnatomySegment(s.substring(8, 11), "ختام", AnatomyTone.PREFIX),
                )
                PatternId.PATTERN_1 -> listOf(
                    AnatomySegment(s.substring(0, 6), "ستي", AnatomyTone.GOLD),
                    AnatomySegment(s.substring(6, 11), "متغير", AnatomyTone.NEUTRAL),
                )
                PatternId.PATTERN_7 -> {
                    val has5Asc = s[6].code + 1 == s[7].code &&
                        s[7].code + 1 == s[8].code &&
                        s[8].code + 1 == s[9].code &&
                        s[9].code + 1 == s[10].code
                    if (has5Asc) {
                        listOf(
                            AnatomySegment(s.substring(0, 3), "بادئة", AnatomyTone.PREFIX),
                            AnatomySegment(s.substring(3, 6), "وسط", AnatomyTone.NEUTRAL),
                            AnatomySegment(s.substring(6, 11), "تصاعدي", AnatomyTone.EMERALD),
                        )
                    } else {
                        listOf(
                            AnatomySegment(s.substring(0, 3), "بادئة", AnatomyTone.PREFIX),
                            AnatomySegment(s.substring(3, 7), "وسط", AnatomyTone.NEUTRAL),
                            AnatomySegment(s.substring(7, 11), "تصاعدي", AnatomyTone.EMERALD),
                        )
                    }
                }
            }
        }

        return if (s.length == 11) {
            listOf(
                AnatomySegment(s.substring(0, 3), "بادئة", AnatomyTone.PREFIX),
                AnatomySegment(s.substring(3, 11), "رقم", AnatomyTone.NEUTRAL),
            )
        } else {
            listOf(AnatomySegment(s, "رقم", AnatomyTone.NEUTRAL))
        }
    }
}

@Composable
private fun anatomyColors(tone: AnatomyTone): Pair<Color, Color> {
    val isDark = LocalIsDarkTheme.current
    val isOled = LocalOledProMode.current
    val bgAlpha = if (isOled) 0.20f else if (isDark) 0.18f else 0.12f

    return when (tone) {
        AnatomyTone.PREFIX -> {
            val fg = if (isDark) Color(0xFF7CB2FF) else Color(0xFF1557B0)
            fg to fg.copy(alpha = bgAlpha)
        }
        AnatomyTone.GOLD -> {
            val fg = if (isDark) Color(0xFFFFCA45) else Color(0xFF9C6400)
            fg to fg.copy(alpha = bgAlpha)
        }
        AnatomyTone.VIOLET -> {
            val fg = if (isDark) Color(0xFFC49BFF) else Color(0xFF6200EA)
            fg to fg.copy(alpha = bgAlpha)
        }
        AnatomyTone.EMERALD -> {
            val fg = if (isDark) Color(0xFF6FE3A4) else Color(0xFF147244)
            fg to fg.copy(alpha = bgAlpha)
        }
        AnatomyTone.CYAN -> {
            val fg = if (isDark) Color(0xFF5CE1E6) else Color(0xFF007680)
            fg to fg.copy(alpha = bgAlpha)
        }
        AnatomyTone.NEUTRAL -> {
            val fg = MaterialTheme.colorScheme.onSurfaceVariant
            fg to MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isOled) 0.65f else 0.55f)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualNumberAnatomyRow(
    item: AnalyzedNumber,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val segments = remember(item) { VisualAnatomyBuilder.buildSegments(item) }
    val chipHorizontalPadding = if (compact) 4.dp else 6.dp
    val chipVerticalPadding = if (compact) 3.dp else 3.dp
    val chipSpacing = if (compact) 2.dp else 3.dp
    val fontSize: TextUnit = if (compact) 13.5.sp else 15.sp
    val letterSpacing: TextUnit = if (compact) 0.2.sp else 0.6.sp

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        if (compact && segments.size <= 5) {
            Row(
                modifier = modifier,
                horizontalArrangement = Arrangement.spacedBy(chipSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                segments.forEach { seg ->
                    AnatomySegmentChip(
                        seg = seg,
                        horizontalPadding = chipHorizontalPadding,
                        verticalPadding = chipVerticalPadding,
                        fontSize = fontSize,
                        letterSpacing = letterSpacing,
                    )
                }
            }
        } else {
            FlowRow(
                modifier = modifier,
                horizontalArrangement = Arrangement.spacedBy(chipSpacing),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                segments.forEach { seg ->
                    AnatomySegmentChip(
                        seg = seg,
                        horizontalPadding = chipHorizontalPadding,
                        verticalPadding = chipVerticalPadding,
                        fontSize = fontSize,
                        letterSpacing = letterSpacing,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnatomySegmentChip(
    seg: AnatomySegment,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    verticalPadding: androidx.compose.ui.unit.Dp,
    fontSize: TextUnit,
    letterSpacing: TextUnit,
) {
    val (fg, bg) = anatomyColors(seg.tone)
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = bg,
        border = BorderStroke(0.75.dp, fg.copy(alpha = 0.35f)),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
        ) {
            Text(
                text = seg.text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = fontSize,
                    letterSpacing = letterSpacing,
                ),
                color = fg,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
