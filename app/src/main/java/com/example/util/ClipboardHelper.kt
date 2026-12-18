package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

internal fun Context.copyPlainTextToClipboard(
    text: String,
    label: String = "VIP",
) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}
