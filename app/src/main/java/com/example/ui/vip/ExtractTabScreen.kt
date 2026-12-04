package com.example.ui.vip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GeminiCosmicDark
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.vip.AcceptanceStatus
import com.example.vip.VipBatchScrollScript
import com.example.vip.VipNumbersUiState
import com.example.vip.VipNumbersViewModel

@Composable
fun ExtractTabScreen(
    uiState: VipNumbersUiState,
    viewModel: VipNumbersViewModel,
    onOpenRegistry: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Unified Gemini Extraction Cockpit
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = GeminiCosmicDark),
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            colors = listOf(
                                VipColors.GeminiSapphire.copy(alpha = 0.65f),
                                VipColors.GeminiViolet.copy(alpha = 0.55f),
                            )
                        ),
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        VipColors.GeminiSapphire.copy(alpha = 0.18f),
                                        VipColors.GeminiViolet.copy(alpha = 0.14f),
                                        Color(0xF00A0D16),
                                    )
                                )
                            )
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(VipColors.GeminiSapphire, VipColors.GeminiViolet)
                                            )
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = "فرز الأرقام المميزة",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = uiState.extractionMode.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        if (uiState.pageLoadPercent in 1..99 && !uiState.progress.isRunning) {
                            LinearProgressIndicator(
                                progress = { uiState.pageLoadPercent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = VipColors.GeminiSapphire,
                                trackColor = Color.White.copy(alpha = 0.12f),
                            )
                        }

                        if (uiState.progress.isRunning || uiState.isAnalyzing) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (uiState.isAnalyzing) {
                                            "جاري الفرز والتصنيف…"
                                        } else {
                                            uiState.progress.statusText.ifBlank { "جاري الفرز…" }
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (uiState.progress.isRunning) {
                                        TextButton(
                                            onClick = viewModel::stopBatchScrollExtraction,
                                            colors = ButtonDefaults.textButtonColors(
                                                contentColor = Color(0xFFFF8A80),
                                            ),
                                            modifier = Modifier.testTag("vip_banner_stop_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Stop,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("إيقاف")
                                        }
                                    }
                                }
                                val activeTarget = uiState.progress.targetCount?.takeIf { it > 0L }
                                if (!uiState.isAnalyzing && activeTarget != null && uiState.progress.detectedCount > 0) {
                                    LinearProgressIndicator(
                                        progress = {
                                            (uiState.progress.detectedCount.toFloat() / activeTarget.toFloat())
                                                .coerceIn(0f, 1f)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = VipColors.GeminiSapphire,
                                        trackColor = Color.White.copy(alpha = 0.12f),
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = VipColors.GeminiSapphire,
                                        trackColor = Color.White.copy(alpha = 0.12f),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val detectedLabel = uiState.progress.targetCount?.takeIf { it > 0L }?.let { target ->
                                "${uiState.pageDetectedNumbersCount}/$target"
                            } ?: uiState.pageDetectedNumbersCount.toString()
                            CockpitMetricTile(
                                label = "المرصود",
                                value = detectedLabel,
                                modifier = Modifier.weight(1f),
                            )
                            val activeGoal = uiState.progress.targetCount?.takeIf { it > 0L }
                            CockpitMetricTile(
                                label = if (activeGoal != null) "الهدف" else "الثبات",
                                value = activeGoal?.toString()
                                    ?: "${uiState.progress.stagnantCount}/${VipBatchScrollScript.STAGNANT_SCROLL_LIMIT}",
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Button(
                            onClick = {
                                if (uiState.progress.isRunning) {
                                    viewModel.stopBatchScrollExtraction()
                                } else {
                                    viewModel.startBatchScrollExtraction()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(
                                    if (uiState.progress.isRunning) {
                                        Brush.linearGradient(
                                            colors = listOf(Color(0xFFD32F2F), Color(0xFFB71C1C))
                                        )
                                    } else {
                                        Brush.linearGradient(
                                            colors = listOf(VipColors.GeminiSapphire, VipColors.GeminiViolet)
                                        )
                                    }
                                )
                                .testTag("vip_start_batch_scroll_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = if (uiState.progress.isRunning) Icons.Filled.Stop else Icons.Filled.Bolt,
                                contentDescription = null,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.progress.isRunning) {
                                    "إيقاف الاستخراج"
                                } else {
                                    uiState.extractionMode.arabicTitle
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        OutlinedButton(
                            onClick = viewModel::reloadAndStartExtraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("vip_reload_and_extract_button"),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تحديث وإعادة الفرز",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Error Card
            uiState.progress.errorText?.let { err ->
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            // Completion Banner
            uiState.progress.completionNotice?.let { notice ->
                val result = uiState.analysisResult
                if (!uiState.progress.isRunning && result != null) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = VipColors.statusPalette(AcceptanceStatus.ACCEPTED_REFERENCE_ONLY).container,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = VipColors.statusPalette(AcceptanceStatus.ACCEPTED_REFERENCE_ONLY).content,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = notice,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "فريد: ${result.analyzedNumbers.size} • مقبول: ${result.acceptedCount} • مستبعد: ${result.rejectedCount}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                FilledTonalButton(onClick = onOpenRegistry) {
                                    Text("السجل")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CockpitMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB8C0D4),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
