package com.example.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.icons.AppIcons
import com.example.util.PaymentProofOption
import com.example.util.ReserveUserProfile
import com.example.util.ReserveUsersStore

@Composable
fun SettingsUsersContent() {
    val context = LocalContext.current
    val store = remember(context) { ReserveUsersStore(context.applicationContext) }

    var hasPin by remember { mutableStateOf(store.hasPin()) }
    var isUnlocked by remember { mutableStateOf(false) }
    var users by remember { mutableStateOf(store.loadUsers()) }

    // Refresh when a backup import updates stored users/PIN and auto re-lock on leaving Settings
    DisposableEffect(store) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            hasPin = store.hasPin()
            users = store.loadUsers()
        }
        store.registerChangeListener(listener)
        onDispose {
            store.unregisterChangeListener(listener)
            isUnlocked = false
        }
    }

    val triggerAutoBackup = {
        (context.applicationContext as? com.example.RedCounterApp)?.scheduleAutoBackup(immediate = false)
    }

    var pinEntry by remember { mutableStateOf("") }
    var confirmPinEntry by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    var editingUser by remember { mutableStateOf<ReserveUserProfile?>(null) }
    var showUserDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var revealedUserIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SettingsSectionHeader(
                icon = Icons.Filled.Person,
                title = "المستخدمون",
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isUnlocked) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = if (isUnlocked) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = when {
                            !hasPin -> "إعداد قفل"
                            isUnlocked -> "مفتوح"
                            else -> "مقفول"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isUnlocked) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        if (!hasPin) {
            Text(
                text = "أنشئ رقماً سرياً (4 إلى 8 أرقام) لقفل بيانات المستخدمين (الرقم القومي والاسم الأول والأخير).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = pinEntry,
                onValueChange = { raw ->
                    pinEntry = raw.filter { it.isDigit() }.take(ReserveUsersStore.MAX_PIN_LENGTH)
                    pinError = null
                },
                label = { Text("الرقم السري الجديد") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("users_setup_pin_input"),
            )
            OutlinedTextField(
                value = confirmPinEntry,
                onValueChange = { raw ->
                    confirmPinEntry = raw.filter { it.isDigit() }.take(ReserveUsersStore.MAX_PIN_LENGTH)
                    pinError = null
                },
                label = { Text("تأكيد الرقم السري") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                isError = pinError != null,
                supportingText = pinError?.let { msg -> { Text(msg) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("users_setup_pin_confirm_input"),
            )
            Button(
                onClick = {
                    when {
                        !ReserveUsersStore.isValidPin(pinEntry) -> {
                            pinError = "أدخل رقماً سرياً من 4 إلى 8 أرقام"
                        }
                        pinEntry != confirmPinEntry -> {
                            pinError = "الرقمان غير متطابقين"
                        }
                        store.setPin(pinEntry) -> {
                            hasPin = true
                            isUnlocked = true
                            pinEntry = ""
                            confirmPinEntry = ""
                            pinError = null
                            users = store.loadUsers()
                            triggerAutoBackup()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("users_setup_pin_button"),
            ) {
                Icon(imageVector = Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("تعيين الرقم السري وفتح القسم")
            }
        } else if (!isUnlocked) {
            Text(
                text = "هذا القسم محمي برقم سري • عدد المستخدمين المحفوظين: ${users.size}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = pinEntry,
                onValueChange = { raw ->
                    pinEntry = raw.filter { it.isDigit() }.take(ReserveUsersStore.MAX_PIN_LENGTH)
                    pinError = null
                },
                label = { Text("أدخل الرقم السري") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                isError = pinError != null,
                supportingText = pinError?.let { msg -> { Text(msg) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("users_pin_input"),
            )
            Button(
                onClick = {
                    if (store.verifyPin(pinEntry)) {
                        isUnlocked = true
                        pinEntry = ""
                        pinError = null
                        users = store.loadUsers()
                    } else {
                        pinError = "الرقم السري غير صحيح"
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("users_unlock_button"),
            ) {
                Icon(imageVector = Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("فتح قسم المستخدمين")
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { showChangePinDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("users_change_pin_button"),
                ) {
                    Text("تغيير الرقم السري")
                }
                OutlinedButton(
                    onClick = {
                        isUnlocked = false
                        revealedUserIds = emptySet()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("users_lock_button"),
                ) {
                    Icon(imageVector = Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("قفل")
                }
            }

            if (users.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "لا يوجد مستخدمون محفوظون بعد. اضغط «إضافة مستخدم» لإضافة الرقم القومي والاسم الأول والأخير.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                users.forEach { user ->
                    val isRevealed = user.id in revealedUserIds
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reserve_user_card_${user.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.fullName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                TextButton(
                                    onClick = {
                                        revealedUserIds = if (isRevealed) {
                                            revealedUserIds - user.id
                                        } else {
                                            revealedUserIds + user.id
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        text = if (isRevealed) user.nationalId else user.maskedNationalId(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    text = "إثبات الدفع: ${user.paymentProofOption.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("reserve_user_payment_option_${user.id}"),
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingUser = user
                                    showUserDialog = true
                                },
                                modifier = Modifier.testTag("reserve_user_edit_${user.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "تعديل المستخدم",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(
                                onClick = {
                                    users = store.deleteUser(user.id)
                                    revealedUserIds = revealedUserIds - user.id
                                    triggerAutoBackup()
                                },
                                modifier = Modifier.testTag("reserve_user_delete_${user.id}"),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.DeleteOutline,
                                    contentDescription = "حذف المستخدم",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    editingUser = null
                    showUserDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("users_add_button"),
            ) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("إضافة مستخدم")
            }
        }
    }

    if (showUserDialog) {
        ReserveUserEditDialog(
            initialUser = editingUser,
            onDismiss = {
                showUserDialog = false
                editingUser = null
            },
            onSave = { profile ->
                users = store.upsertUser(profile)
                showUserDialog = false
                editingUser = null
                triggerAutoBackup()
            },
        )
    }

    if (showChangePinDialog) {
        ChangeUsersPinDialog(
            store = store,
            onDismiss = { showChangePinDialog = false },
            onChanged = {
                showChangePinDialog = false
                triggerAutoBackup()
            },
        )
    }
}

@Composable
private fun ReserveUserEditDialog(
    initialUser: ReserveUserProfile?,
    onDismiss: () -> Unit,
    onSave: (ReserveUserProfile) -> Unit,
) {
    var nationalId by remember(initialUser) { mutableStateOf(initialUser?.nationalId.orEmpty()) }
    var firstName by remember(initialUser) { mutableStateOf(initialUser?.firstName.orEmpty()) }
    var lastName by remember(initialUser) { mutableStateOf(initialUser?.lastName.orEmpty()) }
    var paymentProofOption by remember(initialUser) {
        mutableStateOf(initialUser?.paymentProofOption ?: PaymentProofOption.DOCUMENTS)
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialUser == null) "إضافة مستخدم" else "تعديل بيانات المستخدم")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nationalId,
                    onValueChange = { raw ->
                        nationalId = raw.filter { it.isDigit() }.take(ReserveUsersStore.NATIONAL_ID_LENGTH)
                        errorText = null
                    },
                    label = { Text("الرقم القومي (14 رقم)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_national_id_input"),
                )
                OutlinedTextField(
                    value = firstName,
                    onValueChange = {
                        firstName = it
                        errorText = null
                    },
                    label = { Text("الاسم الأول") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_first_name_input"),
                )
                OutlinedTextField(
                    value = lastName,
                    onValueChange = {
                        lastName = it
                        errorText = null
                    },
                    label = { Text("الاسم الأخير") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_last_name_input"),
                )
                Spacer(modifier = Modifier.padding(top = 2.dp))
                Text(
                    text = "بيانات دعم الدفع",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                PaymentProofOption.entries.forEach { option ->
                    val selected = paymentProofOption == option
                    Surface(
                        onClick = { paymentProofOption = option },
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("user_payment_option_${option.name}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { paymentProofOption = option },
                            )
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                errorText?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanId = nationalId.filter { it.isDigit() }
                    val cleanFirst = firstName.trim()
                    val cleanLast = lastName.trim()
                    when {
                        !ReserveUsersStore.isValidNationalId(cleanId) -> {
                            errorText = "الرقم القومي يجب أن يتكون من 14 رقماً"
                        }
                        cleanFirst.isEmpty() -> {
                            errorText = "أدخل الاسم الأول"
                        }
                        cleanLast.isEmpty() -> {
                            errorText = "أدخل الاسم الأخير"
                        }
                        else -> onSave(
                            ReserveUserProfile(
                                id = initialUser?.id ?: java.util.UUID.randomUUID().toString(),
                                nationalId = cleanId,
                                firstName = cleanFirst,
                                lastName = cleanLast,
                                paymentProofOption = paymentProofOption,
                            ),
                        )
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("user_save_button"),
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("إلغاء")
            }
        },
    )
}

@Composable
private fun ChangeUsersPinDialog(
    store: ReserveUsersStore,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تغيير الرقم السري") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = {
                        currentPin = it.filter { ch -> ch.isDigit() }.take(ReserveUsersStore.MAX_PIN_LENGTH)
                        errorText = null
                    },
                    label = { Text("الرقم السري الحالي") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = {
                        newPin = it.filter { ch -> ch.isDigit() }.take(ReserveUsersStore.MAX_PIN_LENGTH)
                        errorText = null
                    },
                    label = { Text("الرقم السري الجديد") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        confirmPin = it.filter { ch -> ch.isDigit() }.take(ReserveUsersStore.MAX_PIN_LENGTH)
                        errorText = null
                    },
                    label = { Text("تأكيد الرقم السري الجديد") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                errorText?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        !ReserveUsersStore.isValidPin(newPin) -> {
                            errorText = "الرقم السري الجديد يجب أن يكون 4 إلى 8 أرقام"
                        }
                        newPin != confirmPin -> {
                            errorText = "الرقمان غير متطابقين"
                        }
                        !store.changePin(currentPin, newPin) -> {
                            errorText = "الرقم السري الحالي غير صحيح"
                        }
                        else -> onChanged()
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("إلغاء")
            }
        },
    )
}
