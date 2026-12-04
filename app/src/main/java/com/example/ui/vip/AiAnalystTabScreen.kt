package com.example.ui.vip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.WorkspacePremium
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalOledProMode
import com.example.ui.theme.SignalEmerald
import com.example.vip.AiAnalystUiState
import com.example.vip.VipAnalysisResult

private data class TacticalAiAction(
    val title: String,
    val prompt: String,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String,
)

private val BATCH_TACTICAL_ACTIONS = listOf(
    TacticalAiAction(
        title = "رشّح أقوى ٥ أرقام الآن",
        prompt = "رشّح أقوى ٥ أرقام مميزة من الدفعة الحالية مرتبة من الأندر للأقل، واذكر لكل رقم سطراً واحداً واضحاً يوضح سبب تميزه دون إطالة.",
        icon = Icons.Filled.WorkspacePremium,
        accent = Color(0xFFF7BE48),
        testTag = "ai_preset_chip_0",
    ),
    TacticalAiAction(
        title = "اكتب رسالة تسويق للعملاء",
        prompt = "اكتب رسالة عرض تسويقية احترافية مختصرة وجذابة جاهزة للإرسال على واتساب، تضم أقوى أرقام المجموعة الأولى والثانية المتوفرة حرفياً في الدفعة دون أي اختراع.",
        icon = Icons.Filled.Campaign,
        accent = SignalEmerald,
        testTag = "ai_preset_chip_1",
    ),
    TacticalAiAction(
        title = "حلّل أندر توائم المجموعة ٤",
        prompt = "حلّل سلاسل +١ وأزواج +١ ومتواليات +١٠ في المجموعة الرابعة لهذه الدفعة، ورشّح أفضل ثنائي متقارب يمكن عرضه معاً للعملاء.",
        icon = Icons.Filled.Hub,
        accent = VipColors.GeminiSapphire,
        testTag = "ai_preset_chip_2",
    ),
)

private val SPEC_TACTICAL_ACTIONS = listOf(
    TacticalAiAction(
        title = "ترتيب المجموعات الأربع",
        prompt = "اشرح بإيجاز ترتيب المجموعات الأربع وأقوى بنود المجموعة الأولى في المواصفة.",
        icon = Icons.Filled.WorkspacePremium,
        accent = Color(0xFFF7BE48),
        testTag = "ai_preset_chip_0",
    ),
    TacticalAiAction(
        title = "الأنماط الهيكلية السبعة",
        prompt = "اشرح الأنماط الهيكلية السبعة بأمثلة رقمية سريعة وواضحة.",
        icon = Icons.Filled.AutoAwesome,
        accent = VipColors.GeminiViolet,
        testTag = "ai_preset_chip_1",
    ),
    TacticalAiAction(
        title = "توائم وسلاسل المجموعة ٤",
        prompt = "ما هي شروط السلاسل (+١) والأزواج (+١) ومتواليات (+١٠) في المجموعة الرابعة؟",
        icon = Icons.Filled.Hub,
        accent = VipColors.GeminiSapphire,
        testTag = "ai_preset_chip_2",
    ),
)

private val DETECTED_VIP_NUMBER_REGEX = Regex("""(?<!\d)010\d{8}(?!\d)""")

@Composable
fun AiAnalystTabScreen(
    analysisResult: VipAnalysisResult?,
    aiState: AiAnalystUiState,
    onAskQuestion: (String) -> Unit,
    onClearAi: () -> Unit,
    onReserveNumber: (String) -> Unit = {},
    onCopied: (String) -> Unit = {},
) {
    var questionText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val isBusy = aiState is AiAnalystUiState.Loading || aiState is AiAnalystUiState.Streaming
    val tacticalActions = if (analysisResult != null) BATCH_TACTICAL_ACTIONS else SPEC_TACTICAL_ACTIONS
    val dark = LocalIsDarkTheme.current
    val isOled = LocalOledProMode.current
    val geminiCardBg = when {
        isOled -> Color(0xFF060810)
        dark -> VipColors.GeminiSurfaceDark
        else -> VipColors.GeminiSurfaceLight
    }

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
                                VipColors.GeminiSapphire.copy(alpha = 0.65f),
                                VipColors.GeminiViolet.copy(alpha = 0.65f),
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
                                text = "توأم جيميناي التكتيكي",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (analysisResult == null) {
                                    "أوامر فورية بضغطة واحدة"
                                } else {
                                    "متصل بالدفعة: ${analysisResult.acceptedCount} رقم مقبول"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Zero-typing 1-tap tactical action cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tacticalActions.forEach { action ->
                        Surface(
                            onClick = {
                                if (!isBusy) {
                                    questionText = action.title
                                    submitQuestion(action.prompt)
                                }
                            },
                            enabled = !isBusy,
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, action.accent.copy(alpha = if (isOled) 0.55f else 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(action.testTag),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(action.accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = action.icon,
                                        contentDescription = null,
                                        tint = action.accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = action.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = null,
                                    tint = action.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = questionText,
                    onValueChange = { questionText = it },
                    label = { Text("أو اكتب سؤالاً مخصصاً…") },
                    singleLine = true,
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
                        Text(if (isBusy) "جاري التحليل…" else "تنفيذ")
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
                        AiOutputCard(
                            text = aiState.text,
                            isStreaming = true,
                            onReserveNumber = onReserveNumber,
                            onCopied = onCopied,
                        )
                    }
                    is AiAnalystUiState.Success -> {
                        AiOutputCard(
                            text = aiState.text,
                            isStreaming = false,
                            onReserveNumber = onReserveNumber,
                            onCopied = onCopied,
                        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiOutputCard(
    text: String,
    isStreaming: Boolean,
    onReserveNumber: (String) -> Unit,
    onCopied: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(text) { mutableStateOf(false) }
    val mentionedNumbers = remember(text) {
        DETECTED_VIP_NUMBER_REGEX.findAll(text).map { it.value }.distinct().take(12).toList()
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, VipColors.GeminiSapphire.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_output_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            onCopied("تم نسخ الرد")
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (copied) "تم النسخ" else "نسخ الرد")
                    }
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
            )

            if (!isStreaming && mentionedNumbers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "حجز أو نسخ سريع من الرد:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = VipColors.GeminiSapphire,
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            mentionedNumbers.forEach { num ->
                                Surface(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(num))
                                        onCopied("تم نسخ $num")
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    color = VipColors.GeminiSapphire.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, VipColors.GeminiSapphire.copy(alpha = 0.35f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = num,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        )
                                        IconButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(num))
                                                onReserveNumber(num)
                                            },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Bolt,
                                                contentDescription = "حجز سريع $num",
                                                tint = VipColors.GeminiSapphire,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
