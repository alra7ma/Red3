package com.example.ui.vip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.icons.AppIcons
import com.example.util.copyPlainTextToClipboard
import com.example.vip.AnalyzedNumber
import com.example.vip.VipAnalysisResult
import com.example.vip.VipMetricsCalculator

@Composable
fun FamiliesTabScreen(
    analysisResult: VipAnalysisResult?,
    newlyArrivedNumbers: Set<String> = emptySet(),
    starredNumbers: Set<String> = emptySet(),
    onToggleStar: (AnalyzedNumber) -> Unit = {},
    onReserveNumber: (String) -> Unit = {},
    onCopied: (String) -> Unit = {},
) {
    if (analysisResult == null || analysisResult.analyzedNumbers.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = AppIcons.Filled.Layers,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    text = "لا توجد عائلات بعد",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "ابدأ الفرز من تبويب الاستخراج أولاً.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    val context = LocalContext.current
    var familyStepFilter by remember { mutableStateOf(FamilyStepFilter.ALL) }
    var includeAllNumbers by remember { mutableStateOf(false) }

    val analyzedNumbersByNumber = remember(analysisResult) {
        analysisResult.analyzedNumbers.associateBy { it.number }
    }

    val familyBuckets = remember(analysisResult, includeAllNumbers) {
        val sourceNums = analysisResult.analyzedNumbers
            .asSequence()
            .filter { includeAllNumbers || it.isAccepted }
            .map { it.number }
            .toList()
        VipMetricsCalculator.computeFamilyStepBuckets(sourceNums)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("vip_families_tab_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            familyExplorerItems(
                familyBuckets = familyBuckets,
                familyStepFilter = familyStepFilter,
                onSelectFilter = { familyStepFilter = it },
                onCopyNumber = { num ->
                    context.copyPlainTextToClipboard(num)
                    onCopied("تم نسخ $num")
                },
                analyzedNumbersByNumber = analyzedNumbersByNumber,
                newlyArrivedNumbers = newlyArrivedNumbers,
                starredNumbers = starredNumbers,
                onToggleStar = onToggleStar,
                onReserveNumber = onReserveNumber,
                includeAllNumbers = includeAllNumbers,
                onToggleIncludeAllNumbers = { includeAllNumbers = !includeAllNumbers },
            )

            item(key = "families_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
