package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.CounterProfile
import com.example.model.SniperRule

@Composable
fun SniperRuleDialog(
    counter: CounterProfile,
    onDismiss: () -> Unit,
    onSaveRule: (SniperRule) -> Unit,
    onTestAlarm: () -> Unit,
) {
    var enabled by remember(counter.key) { mutableStateOf(counter.sniperRule.enabled) }
    var targetText by remember(counter.key) {
        mutableStateOf(counter.sniperRule.targetCount?.toString().orEmpty())
    }
    var jumpText by remember(counter.key) {
        mutableStateOf(counter.sniperRule.minJumpDelta?.toString().orEmpty())
    }
    var bypassSilent by remember(counter.key) {
        mutableStateOf(counter.sniperRule.bypassSilent)
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    val accentColor = Color(counter.effectiveAccentColorArgb)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.GpsFixed,
                contentDescription = null,
                tint = accentColor,
            )
        },
        title = {
            Text(
                text = "وضع القناص • ${counter.shortTitle}",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "تفعيل الإنذار الحرج لهذا العداد",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "إطلاق جرس متواصل عند تحقق أحد الشرطين التاليين",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            errorText = null
                        },
                        modifier = Modifier.testTag("sniper_enable_switch"),
                    )
                }

                OutlinedTextField(
                    value = targetText,
                    onValueChange = { raw ->
                        targetText = raw.filter { it.isDigit() }
                        errorText = null
                    },
                    label = { Text("الوصول أو تجاوز رقم محدد (اختياري)") },
                    placeholder = { Text("مثلاً: 200") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sniper_target_input"),
                )

                OutlinedTextField(
                    value = jumpText,
                    onValueChange = { raw ->
                        jumpText = raw.filter { it.isDigit() }
                        errorText = null
                    },
                    label = { Text("أو زيادة مفاجئة بمقدار + (اختياري)") },
                    placeholder = { Text("مثلاً: 10") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { err -> { Text(err) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sniper_jump_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "تجاوز الوضع الصامت",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "تشغيل صوت المنبه المتواصل حتى لو الهاتف صامت",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = bypassSilent,
                        onCheckedChange = { bypassSilent = it },
                        modifier = Modifier.testTag("sniper_bypass_silent_switch"),
                    )
                }

                OutlinedButton(
                    onClick = onTestAlarm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("sniper_test_alarm_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("اختبار جرس القناص الآن")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = targetText.toLongOrNull()?.takeIf { it > 0L }
                    val jump = jumpText.toLongOrNull()?.takeIf { it > 0L }
                    if (enabled && target == null && jump == null) {
                        errorText = "أدخل رقماً مستهدفاً أو مقدار قفزة لتفعيل القناص"
                        return@Button
                    }
                    onSaveRule(
                        SniperRule(
                            enabled = enabled,
                            targetCount = target,
                            minJumpDelta = jump,
                            bypassSilent = bypassSilent,
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("sniper_save_button"),
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
    )
}
