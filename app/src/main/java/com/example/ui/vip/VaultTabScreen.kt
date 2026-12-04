package com.example.ui.vip

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.TimeFormatter
import com.example.vip.AnalyzedNumber
import com.example.vip.VipAnalysisResult
import com.example.vip.VipNumberMetrics
import com.example.vip.VipVaultEntry

@Composable
fun VaultTabScreen(
    vaultEntries: List<VipVaultEntry>,
    analysisResult: VipAnalysisResult?,
    metricsByNumber: Map<String, VipNumberMetrics> = emptyMap(),
    onInspectNumber: (AnalyzedNumber) -> Unit,
    onUpdateNote: (number: String, note: String) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onReserveNumber: (String) -> Unit,
    onCopied: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var searchQuery by remember { mutableStateOf("") }
    var availableOnly by remember { mutableStateOf(false) }
    var editingNoteEntry by remember { mutableStateOf<VipVaultEntry?>(null) }
    var noteDraft by remember { mutableStateOf("") }

    val analyzedMap = remember(analysisResult) {
        analysisResult?.analyzedNumbers?.associateBy { it.number }.orEmpty()
    }
    val hasLivePool = analysisResult != null && analysisResult.analyzedNumbers.isNotEmpty()
    val liveAvailableCount = remember(vaultEntries, analyzedMap) {
        vaultEntries.count { it.number in analyzedMap }
    }

    val filteredEntries = remember(vaultEntries, searchQuery, availableOnly, analyzedMap, hasLivePool) {
        val q = searchQuery.trim().lowercase()
        vaultEntries.filter { entry ->
            val matchesQuery = q.isEmpty() ||
                entry.number.contains(q) ||
                entry.note.lowercase().contains(q)
            val matchesAvail = !availableOnly || !hasLivePool || entry.number in analyzedMap
            matchesQuery && matchesAvail
        }
    }

    editingNoteEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { editingNoteEntry = null },
            title = {
                Text(
                    text = "ملاحظة للرقم ${target.number}",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it.take(80) },
                    label = { Text("اسم العميل أو ملاحظة الحجز") },
                    placeholder = { Text("مثلاً: عميل VIP - 5000") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_note_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateNote(target.number, noteDraft)
                        editingNoteEntry = null
                        onCopied("تم حفظ الملاحظة")
                    },
                    modifier = Modifier.testTag("vault_note_save_button"),
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteEntry = null }) {
                    Text("إلغاء")
                }
            },
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdded,
                                contentDescription = null,
                                tint = SignalAmber,
                            )
                            Column {
                                Text(
                                    text = "خزنة الأرقام المفضلة (${vaultEntries.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (hasLivePool) {
                                        "متاح الآن في الفرز الحالي: $liveAvailableCount رقم"
                                    } else {
                                        "محفوظة بشكل دائم لمتابعة توافرها وحجزها فوراً"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasLivePool && liveAvailableCount > 0) SignalEmerald
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (vaultEntries.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("بحث بالرقم أو الملاحظة…") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vault_search_input"),
                        )
                        if (hasLivePool) {
                            FilterChip(
                                selected = availableOnly,
                                onClick = { availableOnly = !availableOnly },
                                label = { Text("متاح ($liveAvailableCount)") },
                                modifier = Modifier.testTag("vault_available_only_chip"),
                            )
                        }
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = SignalAmber,
                                modifier = Modifier.size(38.dp),
                            )
                            Text(
                                text = if (vaultEntries.isEmpty()) {
                                    "الخزنة فارغة حالياً"
                                } else {
                                    "لا توجد أرقام مطابقة في الخزنة"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "اضغط أيقونة النجمة بجانب أي رقم في السجل لحفظه هنا بشكل دائم.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(filteredEntries, key = { it.number }) { entry ->
                    val liveMatch = analyzedMap[entry.number]
                    val isLiveAvailable = liveMatch != null
                    Card(
                        onClick = { if (liveMatch != null) onInspectNumber(liveMatch) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_card_${entry.number}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            1.dp,
                            if (isLiveAvailable) SignalEmerald.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = entry.number,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        )
                                    }
                                    if (hasLivePool) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isLiveAvailable) {
                                                SignalEmerald.copy(alpha = 0.16f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                        ) {
                                            Text(
                                                text = if (isLiveAvailable) "متاح الآن" else "غير مرصود",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isLiveAvailable) SignalEmerald
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }

                                val liveMetrics = metricsByNumber[entry.number]
                                val metaText = buildList {
                                    if (entry.groupCode.isNotBlank()) add(entry.groupCode)
                                    if (entry.ruleCode.isNotBlank()) add("بند ${entry.ruleCode}")
                                    if (liveMetrics != null) {
                                        add("ندرة ${liveMetrics.rarityScore}")
                                        add("نطق ${liveMetrics.phoneticScore}%")
                                    }
                                    add(TimeFormatter.formatDateTime12h(entry.savedAtMs))
                                }.joinToString(" • ")

                                Text(
                                    text = metaText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                if (entry.note.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = SignalAmber.copy(alpha = 0.14f),
                                    ) {
                                        Text(
                                            text = entry.note,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SignalAmber,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        editingNoteEntry = entry
                                        noteDraft = entry.note
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("vault_note_btn_${entry.number}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.EditNote,
                                        contentDescription = "تعديل الملاحظة",
                                        tint = SignalAmber,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(entry.number))
                                        onReserveNumber(entry.number)
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("vault_reserve_btn_${entry.number}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bolt,
                                        contentDescription = "حجز سريع ${entry.number}",
                                        tint = VipColors.GeminiSapphire,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(entry.number))
                                        onCopied("تم نسخ ${entry.number}")
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("vault_copy_btn_${entry.number}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "نسخ ${entry.number}",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onRemoveEntry(entry.number)
                                        onCopied("تمت إزالة ${entry.number} من الخزنة")
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("vault_delete_btn_${entry.number}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "إزالة من الخزنة",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
