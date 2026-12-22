package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.webkit.MimeTypeMap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale

data class BackupAlertToneData(
    val fileName: String,
    val mimeType: String,
    val base64Data: String,
)

object AlertToneStorageHelper {
    private const val TONES_DIR_NAME = "alert_tones"
    private const val STORED_TONE_BASE_NAME = "custom_alert_tone"
    const val MAX_EMBEDDED_TONE_BYTES = 10 * 1024 * 1024 // 10 MB

    private val mimeToExt = mapOf(
        "audio/mpeg" to "mp3",
        "audio/mp3" to "mp3",
        "audio/mp4" to "m4a",
        "audio/x-m4a" to "m4a",
        "audio/aac" to "aac",
        "audio/ogg" to "ogg",
        "audio/opus" to "opus",
        "audio/wav" to "wav",
        "audio/x-wav" to "wav",
        "audio/flac" to "flac",
        "audio/amr" to "amr",
        "audio/3gpp" to "3gp",
        "audio/webm" to "webm",
    )

    private val allowedExtensions = setOf(
        "mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "amr", "3gp", "webm", "mid", "midi",
    )

    private fun tonesDir(context: Context): File =
        File(context.applicationContext.filesDir, TONES_DIR_NAME)

    fun clearStoredToneFile(context: Context) {
        runCatching {
            val dir = tonesDir(context)
            if (dir.isDirectory) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.startsWith(STORED_TONE_BASE_NAME)) {
                        file.delete()
                    }
                }
            }
        }
    }

    fun isFileUri(uriString: String): Boolean =
        uriString.startsWith("file://", ignoreCase = true)

    fun resolveLocalFile(uriString: String): File? {
        if (!isFileUri(uriString)) return null
        val path = runCatching { Uri.parse(uriString).path }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return null
        return File(path)
    }

    fun isStoredInternalToneUri(context: Context, uriString: String): Boolean {
        val file = resolveLocalFile(uriString) ?: return false
        val dirPath = runCatching { tonesDir(context).canonicalPath }.getOrNull() ?: return false
        val filePath = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return filePath.startsWith(dirPath + File.separator)
    }

    fun canPlayToneUri(context: Context, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        if (isFileUri(uriString)) {
            val file = resolveLocalFile(uriString) ?: return false
            return runCatching { file.isFile && file.canRead() && file.length() > 0L }.getOrDefault(false)
        }
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length != 0L
            } ?: context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(16)
                stream.read(buf) > 0
            } ?: false
        }.getOrDefault(false)
    }

    fun copyToneToInternalStorage(
        context: Context,
        sourceUri: Uri,
        displayName: String? = null,
    ): String? {
        val resolvedName = displayName?.takeIf { it.isNotBlank() }
            ?: SystemSettingsHelper.readUriDisplayName(context, sourceUri)
            ?: "custom_tone.mp3"
        val mimeType = resolveMimeType(context, sourceUri, resolvedName)
        val ext = resolveExtension(resolvedName, mimeType)
        val bytes = readBytesFromUri(context, sourceUri, MAX_EMBEDDED_TONE_BYTES) ?: return null
        return writeInternalToneBytes(context, bytes, ext)
    }

    fun encodeToneForBackup(
        context: Context,
        alertToneUriString: String,
        fallbackDisplayName: String = "",
    ): BackupAlertToneData? {
        if (alertToneUriString.isBlank()) return null
        val uri = runCatching { Uri.parse(alertToneUriString) }.getOrNull() ?: return null
        val bytes = readBytesFromUri(context, uri, MAX_EMBEDDED_TONE_BYTES) ?: return null
        if (bytes.isEmpty()) return null
        val fileName = fallbackDisplayName
            .takeIf { it.isNotBlank() && it != "النغمة الافتراضية" }
            ?: SystemSettingsHelper.readUriDisplayName(context, uri)
            ?: "alert_tone.mp3"
        val mimeType = resolveMimeType(context, uri, fileName)
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return BackupAlertToneData(
            fileName = fileName,
            mimeType = mimeType,
            base64Data = encoded,
        )
    }

    fun restoreToneFromBackup(
        context: Context,
        toneData: BackupAlertToneData,
    ): String? {
        if (toneData.base64Data.isBlank()) return null
        val bytes = runCatching {
            Base64.decode(toneData.base64Data, Base64.DEFAULT)
        }.getOrNull() ?: return null
        if (bytes.isEmpty() || bytes.size > MAX_EMBEDDED_TONE_BYTES) return null
        val ext = resolveExtension(toneData.fileName, toneData.mimeType)
        return writeInternalToneBytes(context, bytes, ext)
    }

    private fun writeInternalToneBytes(
        context: Context,
        bytes: ByteArray,
        extension: String,
    ): String? = runCatching {
        val dir = tonesDir(context)
        if (!dir.exists() && !dir.mkdirs()) return@runCatching null
        val safeExt = extension.lowercase(Locale.ROOT).takeIf { it in allowedExtensions } ?: "mp3"
        val target = File(dir, "$STORED_TONE_BASE_NAME.$safeExt")
        val tmp = File(dir, "$STORED_TONE_BASE_NAME.$safeExt.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
        // Remove stale copies with different extensions.
        dir.listFiles()?.forEach { existing ->
            if (existing.isFile &&
                existing.name.startsWith("$STORED_TONE_BASE_NAME.") &&
                existing.name != target.name &&
                !existing.name.endsWith(".tmp")
            ) {
                existing.delete()
            }
        }
        Uri.fromFile(target).toString()
    }.getOrNull()

    private fun readBytesFromUri(
        context: Context,
        uri: Uri,
        maxBytes: Int,
    ): ByteArray? = runCatching {
        val stream = if (uri.scheme.equals("file", ignoreCase = true) && !uri.path.isNullOrBlank()) {
            val file = File(uri.path!!)
            if (!file.isFile || !file.canRead() || file.length() <= 0L || file.length() > maxBytes) {
                return@runCatching null
            }
            FileInputStream(file)
        } else {
            context.contentResolver.openInputStream(uri) ?: return@runCatching null
        }
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return@runCatching null
                out.write(buffer, 0, read)
            }
            out.toByteArray().takeIf { it.isNotEmpty() }
        }
    }.getOrNull()

    private fun resolveMimeType(context: Context, uri: Uri, fileName: String): String {
        if (!uri.scheme.equals("file", ignoreCase = true)) {
            runCatching { context.contentResolver.getType(uri) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && it.startsWith("audio/", ignoreCase = true) }
                ?.let { return it }
        }
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?.takeIf { it.startsWith("audio/", ignoreCase = true) }
                ?.let { return it }
            mimeToExt.entries.firstOrNull { it.value == ext }?.key?.let { return it }
        }
        return "audio/mpeg"
    }

    private fun resolveExtension(fileName: String, mimeType: String): String {
        val nameExt = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (nameExt in allowedExtensions) return nameExt
        val normMime = mimeType.lowercase(Locale.ROOT).substringBefore(';').trim()
        mimeToExt[normMime]?.let { return it }
        MimeTypeMap.getSingleton().getExtensionFromMimeType(normMime)
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it in allowedExtensions }
            ?.let { return it }
        return "mp3"
    }
}
