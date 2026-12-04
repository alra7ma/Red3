package com.example.ui.vip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vip.AiAnalystUiState
import com.example.vip.VipAnalysisResult

private val BATCH_PRESET_PROMPTS = listOf(
    "أقوى ١٠ أرقام بالدفعة",
    "المقبول المزدوج P₃ و P₄",
    "سلاسل المجموعة الرابعة",
    "ملخص مقارنة الدفعة",
)

private val SPEC_PRESET_PROMPTS = listOf(
    "ترتيب المجموعات الأربع",
    "الأنماط السبعة",
    "الوحدات المرجعية الـ ٩٨",
    "تقسيم P₃ و P₄ و P₅",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAnalystTabScreen(
    analysisResult: VipAnalysisResult?,
    aiState: AiAnalystUiState,
    onAskQuestion: (String) -> Unit,
    onClearAi: () -> Unit,
) {
    var questionText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val isBusy = aiState is AiAnalystUiState.Loading || aiState is AiAnalystUiState.Streaming
    val prompts = if (analysisResult != null) BATCH_PRESET_PROMPTS else SPEC_PRESET_PROMPTS
    val dark = isSystemInDarkTheme()
    val geminiCardBg = if (dark) VipColors.GeminiSurfaceDark else VipColors.GeminiSurfaceLight

    LaunchedEffect(aiState) {
        if (aiState !is AiAnalystUiState.Idle) {
            listState.animateScrollToItem(3)
        }
    }

    fun submitQuestion(q: String) {
        val trimmed = q.trim()
        if (trimmed.isEmpty()) return
        keyboardController?.hide()
        focusManager.clearFocus()
        onAskQuestion(trimmed)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = geminiCardBg),
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            colors = listOf(
                                VipColors.GeminiSapphire.copy(alpha = 0.55f),
                                VipColors.GeminiViolet.copy(alpha = 0.55f),
                            )
                        ),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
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
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "المحلل الذكي",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (analysisResult == null) {
                                    "تحليل المواصفة والأرقام المميزة"
                                } else {
                                    "متصل: ${analysisResult.analyzedNumbers.size} فريد • ${analysisResult.acceptedCount} مقبول"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    prompts.forEachIndexed { idx, preset ->
                        AssistChip(
                            onClick = {
                                questionText = preset
                                submitQuestion(preset)
                            },
                            enabled = !isBusy,
                            label = { Text(preset) },
                            modifier = Modifier.testTag("ai_preset_chip_$idx"),
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = questionText,
                    onValueChange = { questionText = it },
                    label = { Text("اسأل عن الأرقام أو المواصفة…") },
                    minLines = 2,
                    maxLines = 4,
                    trailingIcon = {
                        if (questionText.isNotEmpty()) {
                            IconButton(onClick = { questionText = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "مسح")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_question_input"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { submitQuestion(questionText) },
                        enabled = questionText.isNotBlank() && !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VipColors.GeminiSapphire,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ai_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBusy) "جاري التحليل…" else "تحليل")
                    }
                    if (aiState !is AiAnalystUiState.Idle) {
                        OutlinedButton(
                            onClick = onClearAi,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text(if (isBusy) "إيقاف" else "مسح")
                        }
                    }
                }
            }

            item {
                when (aiState) {
                    is AiAnalystUiState.Idle -> Unit
                    is AiAnalystUiState.Loading -> {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = geminiCardBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_loading_card"),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = VipColors.GeminiSapphire,
                                )
                                Text("جاري التحليل…")
                            }
                        }
                    }
                    is AiAnalystUiState.Streaming -> {
                        AiOutputCard(text = aiState.text, isStreaming = true)
                    }
                    is AiAnalystUiState.Success -> {
                        AiOutputCard(text = aiState.text, isStreaming = false)
                    }
                    is AiAnalystUiState.Error -> {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_error_card"),
                        ) {
                            Text(
                                text = aiState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun AiOutputCard(
    text: String,
    isStreaming: Boolean,
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(text) { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, VipColors.GeminiSapphire.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_output_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isStreaming) "يكتب مباشرة…" else "النتيجة",
                    style = MaterialTheme.typography.labelSmall,
                    color = VipColors.GeminiSapphire,
                    fontWeight = FontWeight.Bold,
                )
                if (!isStreaming && text.isNotBlank()) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(text))
                            copied = true
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (copied) "تم النسخ" else "نسخ")
                    }
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
