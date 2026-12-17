package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CounterAccentPalette
import com.example.model.CounterCategory
import com.example.model.CounterConfig
import com.example.ui.icons.AppIcons
import com.example.ui.screens.settings.iconVector
import com.example.ui.theme.JetBrainsMonoFamily

private val EGYPT_POPULATION_URL = "https://www.indexmundi.com/clocks/indicator/population/egypt"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomCounterEditDialog(
    isEditing: Boolean,
    initialName: String,
    initialUrl: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, normalizedUrl: String, initialConfig: CounterConfig) -> Unit,
) {
    var nameInput by remember(isEditing, initialName) { mutableStateOf(initialName) }
    var urlInput by remember(isEditing, initialUrl) { mutableStateOf(initialUrl) }
    var selectedCategory by remember(isEditing) { mutableStateOf(CounterCategory.CUSTOM) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var urlError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "تعديل العداد المخصص" else "إضافة عداد مخصص جديد",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (isEditing) {
                        "تعديل الاسم أو الرابط"
                    } else {
                        "أدخل اسم العداد ورابط الصفحة، ثم افتح الصفحة مباشرة لتحديد الرقم باللمس."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!isEditing) {
                    FilterChip(
                        selected = urlInput.trim() == EGYPT_POPULATION_URL,
                        onClick = {
                            nameInput = "الساعة السكانية - مصر"
                            urlInput = EGYPT_POPULATION_URL
                            selectedCategory = CounterCategory.POPULATION
                            nameError = null
                            urlError = null
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = AppIcons.Filled.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text("الساعة السكانية - مصر (IndexMundi)") },
                        modifier = Modifier.testTag("custom_preset_egypt_population_chip"),
                    )
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        nameError = null
                    },
                    label = { Text("اسم العداد") },
                    placeholder = { Text("مثلاً: الساعة السكانية - مصر") },
                    isError = nameError != null,
                    supportingText = nameError?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_setup_name_input"),
                )

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        urlError = null
                    },
                    label = { Text("رابط الصفحة") },
                    placeholder = { Text("https://example.com/counter") },
                    isError = urlError != null,
                    supportingText = urlError?.let { err -> { Text(err) } },
                    singleLine = false,
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_setup_url_input"),
                )

                if (!isEditing) {
                    Text(
                        text = "التصنيف",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CounterCategory.entries.forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                leadingIcon = {
                                    Icon(
                                        imageVector = category.iconVector(),
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = nameInput.trim()
                    val normalizedUrl = normalizeCustomHttpsUrl(urlInput)
                    if (cleanName.isEmpty()) {
                        nameError = "يرجى إدخال اسم واضح للعداد"
                    } else if (normalizedUrl == null) {
                        urlError = "يرجى إدخال رابط موقع صحيح (مثل https://example.com)"
                    } else {
                        val isPopulation = selectedCategory == CounterCategory.POPULATION ||
                            normalizedUrl.contains("indexmundi.com/clocks", ignoreCase = true) ||
                            normalizedUrl.contains("population", ignoreCase = true)
                        val effectiveCategory = if (isPopulation && selectedCategory == CounterCategory.CUSTOM) {
                            CounterCategory.POPULATION
                        } else {
                            selectedCategory
                        }
                        val initialConfig = if (isPopulation) {
                            CounterConfig(
                                intervalSecondsOverride = 15,
                                minAlertDelta = 1L,
                                alertCooldownSeconds = 30,
                                accentColorArgb = CounterAccentPalette.TEAL_ARGB,
                                category = effectiveCategory,
                            )
                        } else {
                            CounterConfig(category = effectiveCategory)
                        }
                        onConfirm(cleanName, normalizedUrl, initialConfig)
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("custom_setup_next_button"),
            ) {
                Text(if (isEditing) "حفظ التعديلات" else "التالي: فتح الصفحة وتحديد الرقم")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("custom_setup_cancel_button"),
            ) {
                Text("إلغاء")
            }
        },
    )
}

fun normalizeCustomHttpsUrl(raw: String): String? {
    val trimmed = raw.trim().trim('"', '\'', '<', '>')
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
    val lower = trimmed.lowercase()
    if (lower.startsWith("javascript:") ||
        lower.startsWith("file:") ||
        lower.startsWith("data:") ||
        lower.startsWith("intent:") ||
        lower.startsWith("mailto:") ||
        lower.startsWith("tel:")
    ) {
        return null
    }
    val candidate = when {
        lower.startsWith("https://") -> "https://" + trimmed.substring(8)
        lower.startsWith("http://") -> "https://" + trimmed.substring(7)
        trimmed.contains("://") -> return null
        else -> "https://$trimmed"
    }
    val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
    val host = uri.host?.trim().orEmpty()
    return if (host.isNotEmpty() && host.contains('.') && !host.startsWith('.') && !host.endsWith('.')) {
        candidate
    } else {
        null
    }
}
