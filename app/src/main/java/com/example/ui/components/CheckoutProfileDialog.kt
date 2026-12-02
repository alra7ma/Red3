package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.CheckoutAutofillProfile

@Composable
fun CheckoutProfileDialog(
    initialProfile: CheckoutAutofillProfile,
    isNewProfile: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (CheckoutAutofillProfile) -> Unit,
) {
    var profileLabel by remember(initialProfile) {
        mutableStateOf(
            if (isNewProfile && initialProfile.profileLabel == "الملف الرئيسي") ""
            else initialProfile.profileLabel
        )
    }
    var fullName by remember(initialProfile) { mutableStateOf(initialProfile.fullName) }
    var nationalId by remember(initialProfile) { mutableStateOf(initialProfile.nationalId) }
    var phoneNumber by remember(initialProfile) { mutableStateOf(initialProfile.phoneNumber) }
    var email by remember(initialProfile) { mutableStateOf(initialProfile.email) }
    var notes by remember(initialProfile) { mutableStateOf(initialProfile.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = if (isNewProfile) "إضافة ملف بيانات حجز جديد" else "تعديل بيانات الملء التلقائي",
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
                    text = "تُحفظ هذه البيانات محلياً على جهازك فقط ويمكنك التبديل بينها بنقرة واحدة أثناء الحجز.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                OutlinedTextField(
                    value = profileLabel,
                    onValueChange = { profileLabel = it },
                    label = { Text("اسم الملف (لتمييز الشخص)") },
                    placeholder = { Text("مثلاً: ملفي الشخصي، أخي، عميل ١") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_profile_label_input"),
                )

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("الاسم بالكامل") },
                    placeholder = { Text("الاسم الثلاثي أو الرباعي") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_profile_name_input"),
                )

                OutlinedTextField(
                    value = nationalId,
                    onValueChange = { nationalId = it.filter { ch -> ch.isDigit() } },
                    label = { Text("الرقم القومي") },
                    placeholder = { Text("14 رقم") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_profile_nid_input"),
                )

                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { phoneNumber = it.filter { ch -> ch.isDigit() || ch == '+' } },
                    label = { Text("رقم الموبايل") },
                    placeholder = { Text("010xxxxxxxx") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_profile_phone_input"),
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("البريد الإلكتروني (اختياري)") },
                    placeholder = { Text("name@example.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_profile_email_input"),
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("العنوان أو ملاحظات إضافية (اختياري)") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkout_profile_notes_input"),
                )

                if (fullName.isNotBlank() || nationalId.isNotBlank() || phoneNumber.isNotBlank() || email.isNotBlank() || notes.isNotBlank()) {
                    TextButton(
                        onClick = {
                            fullName = ""
                            nationalId = ""
                            phoneNumber = ""
                            email = ""
                            notes = ""
                        },
                        modifier = Modifier.testTag("checkout_profile_clear_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مسح الحقول")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolvedId = if (isNewProfile) {
                        "p_${System.currentTimeMillis()}"
                    } else {
                        initialProfile.id
                    }
                    val resolvedLabel = profileLabel.trim().ifEmpty {
                        fullName.trim().ifEmpty { "ملف اقتناص" }
                    }
                    onSave(
                        CheckoutAutofillProfile(
                            id = resolvedId,
                            profileLabel = resolvedLabel,
                            fullName = fullName.trim(),
                            nationalId = nationalId.trim(),
                            phoneNumber = phoneNumber.trim(),
                            email = email.trim(),
                            notes = notes.trim(),
                        )
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("checkout_profile_save_button"),
            ) {
                Text("حفظ البيانات")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) {
                    Text("إلغاء")
                }
            }
        },
    )
}
