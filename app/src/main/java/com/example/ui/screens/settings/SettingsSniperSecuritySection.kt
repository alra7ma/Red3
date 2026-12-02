package com.example.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CheckoutAutofillProfile
import com.example.model.MonitorPreferences

@Composable
fun SettingsSniperSecurityContent(
    prefs: MonitorPreferences,
    isCheckoutUnlocked: Boolean,
    onEnablePatternClick: () -> Unit,
    onDisablePatternClick: () -> Unit,
    onChangePatternClick: () -> Unit,
    onUnlockProfilesClick: () -> Unit,
    onLockSessionClick: () -> Unit,
    onAutoLockBackgroundChange: (Boolean) -> Unit,
    onSelectCheckoutProfile: (profileId: String) -> Unit,
    onEditCheckoutProfile: (CheckoutAutofillProfile) -> Unit,
    onDeleteCheckoutProfile: (profileId: String) -> Unit,
    onAddCheckoutProfileClick: () -> Unit,
    onOpenTurboCheckout: () -> Unit,
) {
    val profiles = prefs.checkoutProfiles
    val lockedOut = prefs.isCheckoutPatternEnabled && !isCheckoutUnlocked

    Text(
        text = "احفظ بيانات أكثر من شخص للتبديل بينهم بنقرة واحدة داخل متصفح الاقتناص السريع، مع حماية البيانات بقفل النقش.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    SettingSwitchRow(
        title = "حماية البيانات بقفل النقش (النمط)",
        subtitle = if (prefs.isCheckoutPatternEnabled) {
            "قفل النقش مفعل لحماية الأسماء والأرقام القومية"
        } else {
            "اطلب رسم نقش من ٤ نقاط على الأقل قبل عرض أو استخدام بيانات الحجز"
        },
        checked = prefs.isCheckoutPatternEnabled,
        onCheckedChange = { enable ->
            if (enable) onEnablePatternClick() else onDisablePatternClick()
        },
        testTag = "switch_checkout_pattern_lock",
    )

    if (prefs.isCheckoutPatternEnabled) {
        SettingSwitchRow(
            title = stringResource(R.string.settings_auto_lock_bg_title),
            subtitle = stringResource(R.string.settings_auto_lock_bg_desc),
            checked = prefs.autoLockCheckoutOnBackground,
            onCheckedChange = onAutoLockBackgroundChange,
            testTag = "switch_auto_lock_bg",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onChangePatternClick,
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("change_checkout_pattern_button"),
            ) {
                Text("تغيير النقش", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            FilledTonalButton(
                onClick = {
                    if (lockedOut) onUnlockProfilesClick() else onLockSessionClick()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("toggle_checkout_lock_session_button"),
            ) {
                Icon(
                    imageVector = if (lockedOut) Icons.Filled.LockOpen else Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (lockedOut) "فك القفل" else "قفل الآن",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    HorizontalDivider()

    if (lockedOut) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "تم إخفاء تفاصيل ${profiles.size} ملف بيانات حفاظاً على الخصوصية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onUnlockProfilesClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("settings_unlock_profiles_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ارسم النقش لعرض وتعديل الملفات")
                }
            }
        }
    } else {
        profiles.forEach { profileItem ->
            val isSelected = profileItem.id == prefs.activeCheckoutProfileId
            val subtitleText = if (profileItem.hasAnyField) {
                buildList {
                    if (profileItem.fullName.isNotBlank()) add(profileItem.fullName)
                    if (profileItem.phoneNumber.isNotBlank()) add(profileItem.phoneNumber)
                    if (profileItem.nationalId.isNotBlank()) add("${profileItem.nationalId.take(4)}••••")
                }.joinToString(" • ")
            } else {
                "لا توجد بيانات محفوظة بعد (${profileItem.configuredFieldCount} حقول)"
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectCheckoutProfile(profileItem.id) }
                    .testTag("checkout_profile_row_${profileItem.id}"),
                shape = MaterialTheme.shapes.medium,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
                border = BorderStroke(
                    1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = { onSelectCheckoutProfile(profileItem.id) },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profileItem.profileLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { onEditCheckoutProfile(profileItem) },
                        modifier = Modifier.testTag("edit_checkout_profile_${profileItem.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "تعديل ${profileItem.profileLabel}",
                        )
                    }
                    if (profiles.size > 1) {
                        IconButton(
                            onClick = { onDeleteCheckoutProfile(profileItem.id) },
                            modifier = Modifier.testTag("delete_checkout_profile_${profileItem.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "حذف ${profileItem.profileLabel}",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = onAddCheckoutProfileClick,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("add_checkout_profile_button"),
            ) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "إضافة ملف شخص", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = onOpenTurboCheckout,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("test_turbo_checkout_button"),
            ) {
                Icon(imageVector = Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "فتح الاقتناص", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
