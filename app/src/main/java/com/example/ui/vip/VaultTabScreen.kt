package com.example.ui.vip

import com.example.ui.icons.AppIcons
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.vip.SpecAnalyzer
import com.example.vip.VipAnalysisResult
import com.example.vip.VipVaultEntry
import com.example.vip.isFlexVipSource

@Composable
fun VaultTabScreen(
    vaultEntries: List<VipVaultEntry>,
    analysisResult: VipAnalysisResult?,
    onUpdateNote: (number: String, note: String) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onClearVault: () -> Unit = {},
    onReserveNumber: (number: String, sourceUrl: String) -> Unit = { _, _ -> },
    onCopied: (String) -> Unit,
) {
    val isDarkTheme = LocalIsDarkTheme.current
    var pendingRemoveEntry by remember { mutableStateOf<VipVaultEntry?>(null) }
    var showConfirmRemoveUnavailable by remember { mutableStateOf(false) }
    var showConfirmClearAll by remember { mutableStateOf(false) }

    val analyzedMap = remember(analysisResult) {
        analysisResult?.analyzedNumbers?.associateBy { it.number }.orEmpty()
    }
    val hasLivePool = analysisResult != null && analysisResult.analyzedNumbers.isNotEmpty()
    val liveAvailableCount = remember(vaultEntries, analyzedMap) {
        vaultEntries.count { it.number in analyzedMap }
    }
    val unavailableEntries = remember(vaultEntries, analyzedMap, hasLivePool) {
        if (!hasLivePool) emptyList()
        else vaultEntries.filter { it.number !in analyzedMap }
    }

    pendingRemoveEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemoveEntry = null },
            title = {
                Text(
                    text = "حذف من الخزنة نهائياً",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text("هل تريد الحذف نهائياً؟ سيتم حذف الرقم ${target.number} من الخزنة.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveEntry(target.number)
                        onCopied("تمت إزالة ${target.number} من الخزنة")
                        pendingRemoveEntry = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("vault_confirm_delete_btn"),
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveEntry = null }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showConfirmRemoveUnavailable && unavailableEntries.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showConfirmRemoveUnavailable = false },
            title = {
                Text(
                    text = "حذف الأرقام التي لم تعد متوفرة",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text("هل تريد حذف ${unavailableEntries.size} رقم لم يعد متوفراً من الخزنة نهائياً؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targets = unavailableEntries.map { it.number }
                        targets.forEach { onRemoveEntry(it) }
                        showConfirmRemoveUnavailable = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("vault_confirm_remove_unavailable_btn"),
                ) {
                    Text("حذف الكل")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRemoveUnavailable = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showConfirmClearAll && vaultEntries.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showConfirmClearAll = false },
            title = {
                Text(
                    text = "حذف كل الخزنة",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text("سيقوم التطبيق بحذف جميع الأرقام الموجودة في الخزنة (${vaultEntries.size} رقم) نهائياً. هل توافق على المتابعة؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearVault()
                        showConfirmClearAll = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("vault_confirm_clear_all_btn"),
                ) {
                    Text("حذف الكل")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearAll = false }) {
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
            item(key = "vault_header_card") {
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
                                imageVector = AppIcons.Filled.BookmarkAdded,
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
                                        "محفوظة بشكل دائم لمتابعة توافرها بسهولة"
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
                item(key = "vault_clear_all_button") {
                    OutlinedButton(
                        onClick = { showConfirmClearAll = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("vault_clear_all_btn"),
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "حذف كل الأرقام من الخزنة",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (unavailableEntries.isNotEmpty()) {
                item(key = "vault_remove_unavailable_button") {
                    Button(
                        onClick = { showConfirmRemoveUnavailable = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("vault_remove_unavailable_btn"),
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "حذف الأرقام التي لم تعد متوفرة",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (vaultEntries.isEmpty()) {
                item(key = "vault_empty_card") {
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
                                text = "الخزنة فارغة حالياً",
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
                items(vaultEntries, key = { "${it.sourceUrl}|${it.number}" }) { entry ->
                    val isLiveAvailable = entry.number in analyzedMap
                    val isUnavailable = hasLivePool && !isLiveAvailable
                    val cardContainerColor = when {
                        isUnavailable && isDarkTheme -> Color(0xFF2B1216)
                        isUnavailable -> Color(0xFFFEE2E2)
                        else -> MaterialTheme.colorScheme.surface
                    }
                    val cardBorderColor = when {
                        isUnavailable && isDarkTheme -> Color(0xFFEF4444).copy(alpha = 0.72f)
                        isUnavailable -> Color(0xFFDC2626).copy(alpha = 0.65f)
                        isLiveAvailable -> SignalEmerald.copy(alpha = 0.65f)
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    }
                    val numberTextColor = when {
                        isUnavailable && isDarkTheme -> Color(0xFFFCA5A5)
                        isUnavailable -> Color(0xFF7F1D1D)
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    val deleteIconColor = when {
                        isUnavailable && isDarkTheme -> Color(0xFFEF4444)
                        isUnavailable -> Color(0xFFB91C1C)
                        else -> MaterialTheme.colorScheme.error
                    }
                    val analyzedItem = remember(entry.number, entry.sourceUrl, analyzedMap) {
                        analyzedMap[entry.number] ?: SpecAnalyzer.analyzeSingleNumber(
                            rawInput = entry.number,
                            includeExtendedPartitions = isFlexVipSource(entry.sourceUrl),
                        )
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_card_${entry.number}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = cardContainerColor),
                        border = BorderStroke(
                            width = if (isUnavailable) 1.2.dp else 1.dp,
                            color = cardBorderColor,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (analyzedItem != null) {
                                    VisualNumberAnatomyRow(item = analyzedItem)
                                } else {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = entry.number,
                                            color = numberTextColor,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        )
                                    }
                                }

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

                            if (!isUnavailable) {
                                ReserveNumberChipButton(
                                    number = entry.number,
                                    onClick = { onReserveNumber(entry.number, entry.sourceUrl) },
                                    tag = "vault_reserve_btn_${entry.number}",
                                )
                            }

                            IconButton(
                                onClick = { pendingRemoveEntry = entry },
                                modifier = Modifier.testTag("vault_delete_btn_${entry.number}"),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.DeleteOutline,
                                    contentDescription = "إزالة من الخزنة",
                                    tint = deleteIconColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "vault_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
