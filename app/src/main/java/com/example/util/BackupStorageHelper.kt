package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupSaveResult(
    val success: Boolean,
    val fileName: String = "",
    val folderDisplayPath: String = BackupStorageHelper.BACKUP_FOLDER_DISPLAY_PATH,
    val errorMessage: String? = null,
)

object BackupStorageHelper {
    const val BACKUP_FOLDER_NAME = "عداد الأرقام"
    const val BACKUP_FOLDER_DISPLAY_PATH = "الذاكرة الداخلية / عداد الأرقام"
    const val AUTO_BACKUP_FILE_NAME = "auto_backup_latest.json"

    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
    private const val PREFS_NAME = "red_counter_backup_storage"
    private const val KEY_BACKUP_TREE_URI = "backup_tree_uri"
    private const val KEY_LAST_BACKUP_FILE = "last_backup_file"
    private const val KEY_LAST_BACKUP_TIME_MS = "last_backup_time_ms"
    private const val KEY_VIP_AUTO_RESTORE_HANDLED = "vip_auto_restore_handled"
    private const val KEY_FRESH_INSTALL_IMPORT_PROMPTED = "fresh_install_import_prompted"

    fun buildBackupFileName(date: Date = Date()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(date)
        return "$stamp.json"
    }

    fun resolveBackupFolderDocUri(context: Context): Uri {
        val persisted = readBackupTreeUri(context)
        if (persisted != null) {
            ensureBackupFolderDocUri(context, persisted)?.let { return it }
            runCatching {
                return DocumentsContract.buildDocumentUriUsingTree(
                    persisted,
                    DocumentsContract.getTreeDocumentId(persisted),
                )
            }
        }
        return buildInitialBackupFolderUri()
    }

    fun openBackupFolder(context: Context, folderDocUri: Uri? = null): Boolean {
        val candidateUris = buildList {
            if (folderDocUri != null) add(folderDocUri)
            val fallbackUri = buildInitialBackupFolderUri()
            if (fallbackUri != folderDocUri) add(fallbackUri)
            val primaryFolderUri = DocumentsContract.buildDocumentUri(
                EXTERNAL_STORAGE_AUTHORITY,
                "primary:$BACKUP_FOLDER_NAME",
            )
            if (primaryFolderUri !in this) add(primaryFolderUri)
        }
        val mimeTypes = listOf(
            DocumentsContract.Document.MIME_TYPE_DIR,
            "resource/folder",
        )
        for (uri in candidateUris) {
            for (mime in mimeTypes) {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (context !is android.app.Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                val launched = runCatching {
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
        }
        return false
    }

    fun buildInitialBackupFolderUri(): Uri {
        val folderExists = runCatching {
            val root = Environment.getExternalStorageDirectory()
            File(root, BACKUP_FOLDER_NAME).isDirectory
        }.getOrDefault(false)
        val docId = if (folderExists) "primary:$BACKUP_FOLDER_NAME" else "primary:"
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, docId)
    }

    fun buildImportInitialUri(context: Context): Uri {
        val persisted = readBackupTreeUri(context)
        if (persisted != null) {
            runCatching {
                return DocumentsContract.buildDocumentUriUsingTree(
                    persisted,
                    DocumentsContract.getTreeDocumentId(persisted),
                )
            }
        }
        return buildInitialBackupFolderUri()
    }

    fun readBackupTreeUri(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BACKUP_TREE_URI, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        if (!hasPersistedWritePermission(context, uri)) {
            clearBackupTreeUri(context)
            return null
        }
        return uri
    }

    fun saveBackupTreeUri(context: Context, treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_BACKUP_TREE_URI, treeUri.toString())
        }
    }

    fun clearBackupTreeUri(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            remove(KEY_BACKUP_TREE_URI)
        }
    }

    fun readLastBackupMeta(context: Context): Pair<String, Long>? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fileName = prefs.getString(KEY_LAST_BACKUP_FILE, null)?.takeIf { it.isNotBlank() }
            ?: return null
        val timeMs = prefs.getLong(KEY_LAST_BACKUP_TIME_MS, 0L)
        return fileName to timeMs
    }

    private fun recordLastBackupMeta(context: Context, fileName: String, timeMs: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_LAST_BACKUP_FILE, fileName)
            putLong(KEY_LAST_BACKUP_TIME_MS, timeMs)
        }
    }

    fun hasHandledVipAutoRestore(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_VIP_AUTO_RESTORE_HANDLED, false)

    fun markVipAutoRestoreHandled(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_VIP_AUTO_RESTORE_HANDLED, true)
        }
    }

    fun hasPromptedFreshInstallImport(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FRESH_INSTALL_IMPORT_PROMPTED, false)

    fun markFreshInstallImportPrompted(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_FRESH_INSTALL_IMPORT_PROMPTED, true)
        }
    }

    fun hasPersistedWritePermission(context: Context, treeUri: Uri): Boolean =
        runCatching {
            context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == treeUri && perm.isWritePermission
            }
        }.getOrDefault(false)

    fun resolveInternalRootBackupFolder(): File =
        File(Environment.getExternalStorageDirectory(), BACKUP_FOLDER_NAME)

    fun canWriteDirectlyToInternalRoot(): Boolean = runCatching {
        val dir = resolveInternalRootBackupFolder()
        if (!dir.exists() && !dir.mkdirs()) return@runCatching false
        dir.isDirectory && dir.canWrite()
    }.getOrDefault(false)

    fun trySaveDirectlyToInternalRoot(
        context: Context,
        fileName: String,
        jsonContent: String,
    ): BackupSaveResult? = runCatching {
        val dir = resolveInternalRootBackupFolder()
        if (!dir.exists() && !dir.mkdirs()) return@runCatching null
        if (!dir.isDirectory || !dir.canWrite()) return@runCatching null
        var targetFile = File(dir, fileName)
        if (targetFile.exists()) {
            val base = fileName.removeSuffix(".json")
            var idx = 1
            while (targetFile.exists()) {
                targetFile = File(dir, "${base}_$idx.json")
                idx++
            }
        }
        targetFile.writeText(jsonContent, Charsets.UTF_8)
        recordLastBackupMeta(context, targetFile.name, System.currentTimeMillis())
        BackupSaveResult(
            success = true,
            fileName = targetFile.name,
            folderDisplayPath = BACKUP_FOLDER_DISPLAY_PATH,
        )
    }.getOrNull()

    fun saveJsonBackupToTree(
        context: Context,
        treeUri: Uri,
        fileName: String,
        jsonContent: String,
    ): BackupSaveResult = runCatching {
        val resolver = context.contentResolver
        val folderDocUri = ensureBackupFolderDocUri(context, treeUri)
            ?: return BackupSaveResult(
                success = false,
                errorMessage = "تعذر الوصول إلى مجلد «$BACKUP_FOLDER_NAME»",
            )
        val createdDocUri = DocumentsContract.createDocument(
            resolver,
            folderDocUri,
            "application/json",
            fileName,
        ) ?: return BackupSaveResult(
            success = false,
            errorMessage = "تعذر إنشاء ملف النسخة الاحتياطية",
        )
        resolver.openOutputStream(createdDocUri)?.use { stream ->
            stream.write(jsonContent.toByteArray(Charsets.UTF_8))
            stream.flush()
        } ?: return BackupSaveResult(
            success = false,
            errorMessage = "تعذر الكتابة إلى ملف النسخة الاحتياطية",
        )
        val actualName = SystemSettingsHelper.readUriDisplayName(context, createdDocUri) ?: fileName
        recordLastBackupMeta(context, actualName, System.currentTimeMillis())
        BackupSaveResult(
            success = true,
            fileName = actualName,
            folderDisplayPath = formatTreeDisplayPath(context, treeUri),
        )
    }.getOrElse { error ->
        BackupSaveResult(
            success = false,
            errorMessage = error.message ?: "تعذر حفظ النسخة الاحتياطية",
        )
    }

    /**
     * Overwrites a single rolling auto-backup JSON file inside the external «عداد الأرقام» folder
     * (either directly if writable, or via the persisted SAF tree URI).
     */
    fun saveRollingAutoBackup(context: Context, jsonContent: String): Boolean {
        if (jsonContent.isBlank()) return false
        val directSaved = runCatching {
            val dir = resolveInternalRootBackupFolder()
            if (!dir.exists() && !dir.mkdirs()) return@runCatching false
            if (!dir.isDirectory || !dir.canWrite()) return@runCatching false
            val target = File(dir, AUTO_BACKUP_FILE_NAME)
            val tmp = File(dir, "$AUTO_BACKUP_FILE_NAME.tmp")
            tmp.writeText(jsonContent, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(jsonContent, Charsets.UTF_8)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
        if (directSaved) return true

        val treeUri = readBackupTreeUri(context) ?: return false
        return runCatching {
            val resolver = context.contentResolver
            val folderDocUri = ensureBackupFolderDocUri(context, treeUri) ?: return@runCatching false
            val folderDocId = DocumentsContract.getDocumentId(folderDocUri)
            val existingFileUri = findChildFileByName(context, treeUri, folderDocId, AUTO_BACKUP_FILE_NAME)
            val targetUri = existingFileUri ?: DocumentsContract.createDocument(
                resolver,
                folderDocUri,
                "application/json",
                AUTO_BACKUP_FILE_NAME,
            ) ?: return@runCatching false
            val mode = if (existingFileUri != null) "wt" else "w"
            resolver.openOutputStream(targetUri, mode)?.use { stream ->
                stream.write(jsonContent.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }

    fun readLatestBackupJsonFromInternalRoot(): String? = runCatching {
        val dir = resolveInternalRootBackupFolder()
        if (!dir.isDirectory || !dir.canRead()) return@runCatching null
        val rolling = File(dir, AUTO_BACKUP_FILE_NAME)
        if (rolling.isFile && rolling.canRead() && rolling.length() > 0L) {
            return@runCatching rolling.readText(Charsets.UTF_8)
        }
        val latest = dir.listFiles()
            ?.filter { it.isFile && it.canRead() && it.name.endsWith(".json", ignoreCase = true) && it.length() > 0L }
            ?.maxByOrNull { it.lastModified() }
            ?: return@runCatching null
        latest.readText(Charsets.UTF_8)
    }.getOrNull()

    fun readLatestBackupJsonFromTree(context: Context, treeUri: Uri): String? = runCatching {
        val folderDocUri = ensureBackupFolderDocUri(context, treeUri) ?: return@runCatching null
        val folderDocId = DocumentsContract.getDocumentId(folderDocUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderDocId)
        var rollingUri: Uri? = null
        var newestUri: Uri? = null
        var newestTime = Long.MIN_VALUE
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (cursor.moveToNext()) {
                val docId = if (idCol >= 0) cursor.getString(idCol) else null
                val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                val lastMod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                if (docId == null || name == null || mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                if (!name.endsWith(".json", ignoreCase = true)) continue
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                if (name == AUTO_BACKUP_FILE_NAME) {
                    rollingUri = docUri
                    break
                }
                if (lastMod >= newestTime) {
                    newestTime = lastMod
                    newestUri = docUri
                }
            }
        }
        val chosenUri = rollingUri ?: newestUri ?: return@runCatching null
        SystemSettingsHelper.readUriUtf8Text(context, chosenUri)
    }.getOrNull()

    internal fun readAllBackupJsonFilesFromDirectory(dir: File): List<Pair<String, String>> =
        runCatching {
            if (!dir.isDirectory || !dir.canRead()) return@runCatching emptyList()
            dir.listFiles()
                ?.filter {
                    it.isFile &&
                        it.canRead() &&
                        it.name.endsWith(".json", ignoreCase = true) &&
                        it.length() > 0L
                }
                ?.sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.name })
                ?.mapNotNull { file ->
                    runCatching { file.readText(Charsets.UTF_8) }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { text -> file.name to text }
                }
                .orEmpty()
        }.getOrDefault(emptyList())

    fun readAllBackupJsonFilesFromInternalRoot(): List<Pair<String, String>> =
        readAllBackupJsonFilesFromDirectory(resolveInternalRootBackupFolder())

    fun readAllBackupJsonFilesFromTree(context: Context, treeUri: Uri): List<Pair<String, String>> =
        runCatching {
            val folderDocUri = findExistingBackupFolderDocUri(context, treeUri)
                ?: return@runCatching emptyList()
            val folderDocId = DocumentsContract.getDocumentId(folderDocUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderDocId)
            val entries = ArrayList<Triple<Uri, String, Long>>()
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) else null
                    val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val lastMod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    if (docId == null || name == null || mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    if (!name.endsWith(".json", ignoreCase = true)) continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    entries += Triple(docUri, name, lastMod)
                }
            }
            entries
                .sortedWith(compareBy<Triple<Uri, String, Long>> { it.third }.thenBy { it.second })
                .mapNotNull { (uri, name, _) ->
                    SystemSettingsHelper.readUriUtf8Text(context, uri)
                        ?.takeIf { it.isNotBlank() }
                        ?.let { text -> name to text }
                }
        }.getOrDefault(emptyList())

    fun loadAllBackupFilesFromFolder(context: Context): List<Pair<String, String>> {
        val directFiles = readAllBackupJsonFilesFromInternalRoot()
        if (directFiles.isNotEmpty()) return directFiles
        val treeUri = readBackupTreeUri(context) ?: return emptyList()
        return readAllBackupJsonFilesFromTree(context, treeUri)
    }

    fun formatTreeDisplayPath(context: Context, treeUri: Uri?): String {
        if (treeUri == null) return BACKUP_FOLDER_DISPLAY_PATH
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        if (docId.startsWith("primary:")) {
            val rel = docId.removePrefix("primary:").trim('/')
            return when {
                rel.isEmpty() -> BACKUP_FOLDER_DISPLAY_PATH
                rel == BACKUP_FOLDER_NAME || rel.endsWith("/$BACKUP_FOLDER_NAME") ->
                    "الذاكرة الداخلية / $rel"
                else -> "الذاكرة الداخلية / $rel / $BACKUP_FOLDER_NAME"
            }
        }
        val rootName = runCatching {
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            queryDisplayName(context, rootDocUri)
        }.getOrNull()
        return if (rootName == BACKUP_FOLDER_NAME) {
            BACKUP_FOLDER_DISPLAY_PATH
        } else {
            BACKUP_FOLDER_DISPLAY_PATH
        }
    }

    private fun findExistingBackupFolderDocUri(context: Context, treeUri: Uri): Uri? {
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return null
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val rootName = queryDisplayName(context, rootDocUri)
        if (rootName == BACKUP_FOLDER_NAME ||
            rootDocId.endsWith(":$BACKUP_FOLDER_NAME") ||
            rootDocId.endsWith("/$BACKUP_FOLDER_NAME")
        ) {
            return rootDocUri
        }
        return findChildDirectory(context, treeUri, rootDocId, BACKUP_FOLDER_NAME)
    }

    private fun ensureBackupFolderDocUri(context: Context, treeUri: Uri): Uri? {
        findExistingBackupFolderDocUri(context, treeUri)?.let { return it }
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return null
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        return runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                rootDocUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                BACKUP_FOLDER_NAME,
            )
        }.getOrNull()
    }

    private fun queryDisplayName(context: Context, docUri: Uri): String? =
        runCatching {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()

    private fun findChildDirectory(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        targetName: String,
    ): Uri? = runCatching {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val docId = if (idCol >= 0) cursor.getString(idCol) else null
                val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                if (docId != null &&
                    name == targetName &&
                    mime == DocumentsContract.Document.MIME_TYPE_DIR
                ) {
                    return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
            null
        }
    }.getOrNull()

    private fun findChildFileByName(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        targetName: String,
    ): Uri? = runCatching {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val docId = if (idCol >= 0) cursor.getString(idCol) else null
                val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                if (docId != null &&
                    name == targetName &&
                    mime != DocumentsContract.Document.MIME_TYPE_DIR
                ) {
                    return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
            null
        }
    }.getOrNull()

    class OpenBackupFolderContract : ActivityResultContracts.OpenDocumentTree() {
        override fun createIntent(context: Context, input: Uri?): Intent {
            return super.createIntent(context, input).apply {
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && input != null) {
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, input)
                }
            }
        }
    }

    class OpenBackupFilesContract(
        private val initialUriProvider: () -> Uri?,
    ) : ActivityResultContracts.OpenMultipleDocuments() {
        override fun createIntent(context: Context, input: Array<String>): Intent {
            return super.createIntent(context, input).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    initialUriProvider()?.let { uri ->
                        putExtra(DocumentsContract.EXTRA_INITIAL_URI, uri)
                    }
                }
            }
        }
    }
}
