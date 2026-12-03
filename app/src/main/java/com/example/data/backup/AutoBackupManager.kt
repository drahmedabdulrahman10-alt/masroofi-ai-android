package com.example.data.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.AutoBackupFrequency
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class AutoBackupFileEntry(
    val documentId: String,
    val displayName: String,
    val lastModifiedMillis: Long
)

sealed class AutoBackupResult {
    data class Success(val fileName: String, val timestampMillis: Long) : AutoBackupResult()
    data object Skipped : AutoBackupResult()
    data class Error(val arabicMessage: String) : AutoBackupResult()
}

class AutoBackupManager(
    private val context: Context,
    private val repository: FinanceRepository,
    private val preferencesRepository: AppPreferencesRepository = repository.preferencesRepository
) {
    private val mutex = Mutex()

    suspend fun runIfDue(force: Boolean = false): AutoBackupResult = mutex.withLock {
        val prefs = preferencesRepository.getSnapshot()
        val treeUriString = prefs.autoBackupTreeUri
        if (treeUriString.isNullOrBlank()) {
            return if (force) {
                AutoBackupResult.Error("يرجى اختيار مجلد الحفظ أولاً لتشغيل النسخ الاحتياطي.")
            } else {
                AutoBackupResult.Skipped
            }
        }

        val nowMillis = System.currentTimeMillis()
        if (!force && !isBackupDue(
                enabled = prefs.autoBackupEnabled,
                treeUri = treeUriString,
                lastAutoBackupAt = prefs.lastAutoBackupAt,
                frequency = prefs.autoBackupFrequency,
                nowMillis = nowMillis
            )
        ) {
            return AutoBackupResult.Skipped
        }

        return withContext(Dispatchers.IO) {
            try {
                val treeUri = Uri.parse(treeUriString)
                val contentResolver = context.contentResolver

                val hasPersistedPermission = contentResolver.persistedUriPermissions.any { perm ->
                    perm.uri == treeUri && perm.isReadPermission && perm.isWritePermission
                }
                if (!hasPersistedPermission) {
                    val msg = "انتهت صلاحية الوصول لمجلد النسخ الاحتياطي. يرجى اختيار المجلد مرة أخرى."
                    preferencesRepository.recordAutoBackupFailure(msg)
                    return@withContext AutoBackupResult.Error(msg)
                }

                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val folderDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)

                val fileName = buildAutoBackupFileName(nowMillis)
                val createdUri = DocumentsContract.createDocument(
                    contentResolver,
                    folderDocUri,
                    "application/json",
                    fileName
                )
                if (createdUri == null) {
                    val msg = "تعذر إنشاء ملف النسخة الاحتياطية في المجلد المحدد. تأكد من وجود المجلد."
                    preferencesRepository.recordAutoBackupFailure(msg)
                    return@withContext AutoBackupResult.Error(msg)
                }

                val backupJson = repository.createBackupJson()
                val outputStream = contentResolver.openOutputStream(createdUri)
                if (outputStream == null) {
                    val msg = "تعذر فتح ملف النسخة الاحتياطية للكتابة."
                    preferencesRepository.recordAutoBackupFailure(msg)
                    return@withContext AutoBackupResult.Error(msg)
                }
                outputStream.use { out ->
                    out.write(backupJson.toByteArray(StandardCharsets.UTF_8))
                }

                pruneOldAutoBackups(contentResolver, treeUri, treeDocId)
                preferencesRepository.recordAutoBackupSuccess(nowMillis)
                AutoBackupResult.Success(fileName = fileName, timestampMillis = nowMillis)
            } catch (_: SecurityException) {
                val msg = "تم إلغاء صلاحية الوصول لمجلد النسخ الاحتياطي. يرجى اختيار المجلد مجدداً."
                preferencesRepository.recordAutoBackupFailure(msg)
                AutoBackupResult.Error(msg)
            } catch (e: Exception) {
                val msg = "فشل النسخ الاحتياطي التلقائي: ${e.message ?: "خطأ غير متوقع"}"
                preferencesRepository.recordAutoBackupFailure(msg)
                AutoBackupResult.Error(msg)
            }
        }
    }

    private fun pruneOldAutoBackups(
        contentResolver: ContentResolver,
        treeUri: Uri,
        treeDocId: String
    ) {
        runCatching {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            val entries = mutableListOf<AutoBackupFileEntry>()
            contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    val lastMod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    if (!docId.isNullOrBlank() && !displayName.isNullOrBlank()) {
                        entries.add(
                            AutoBackupFileEntry(
                                documentId = docId,
                                displayName = displayName,
                                lastModifiedMillis = lastMod
                            )
                        )
                    }
                }
            }
            val toDelete = selectFilesToPrune(entries, MAX_RETAINED_BACKUPS)
            toDelete.forEach { entry ->
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, entry.documentId)
                runCatching {
                    DocumentsContract.deleteDocument(contentResolver, docUri)
                }
            }
        }
    }

    companion object {
        const val AUTO_BACKUP_PREFIX = "masroofi_auto_"
        const val MAX_RETAINED_BACKUPS = 10

        private val fileTimestampFormatter: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm", Locale.US)

        fun buildAutoBackupFileName(
            nowMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): String {
            val formatted = Instant.ofEpochMilli(nowMillis).atZone(zoneId).format(fileTimestampFormatter)
            return "${AUTO_BACKUP_PREFIX}$formatted.json"
        }

        fun isBackupDue(
            enabled: Boolean,
            treeUri: String?,
            lastAutoBackupAt: Long?,
            frequency: AutoBackupFrequency,
            nowMillis: Long = System.currentTimeMillis()
        ): Boolean {
            if (!enabled || treeUri.isNullOrBlank()) return false
            if (lastAutoBackupAt == null || lastAutoBackupAt <= 0L) return true
            return (nowMillis - lastAutoBackupAt) >= frequency.intervalMillis
        }

        fun selectFilesToPrune(
            entries: List<AutoBackupFileEntry>,
            keepCount: Int = MAX_RETAINED_BACKUPS
        ): List<AutoBackupFileEntry> {
            if (keepCount < 0) return emptyList()
            val matching = entries
                .filter { it.displayName.startsWith(AUTO_BACKUP_PREFIX) }
                .sortedWith(
                    compareByDescending<AutoBackupFileEntry> { it.lastModifiedMillis }
                        .thenByDescending { it.displayName }
                )
            return if (matching.size <= keepCount) emptyList() else matching.drop(keepCount)
        }

        fun resolveFolderDisplayName(context: Context, treeUri: Uri): String {
            val queriedName = runCatching {
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val folderDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
                context.contentResolver.query(
                    folderDocUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
            }.getOrNull()

            if (!queriedName.isNullOrBlank()) return queriedName

            return runCatching {
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                docId.substringAfter(':', docId).substringAfterLast('/').ifBlank { docId }
            }.getOrDefault("مجلد النسخ الاحتياطي")
        }
    }
}
