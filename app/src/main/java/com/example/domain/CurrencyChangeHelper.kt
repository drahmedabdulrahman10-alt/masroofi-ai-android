package com.example.domain

import com.example.data.local.DebtEntryEntity
import com.example.data.local.TransactionEntity
import com.example.data.preferences.AppPreferencesState

object CurrencyChangeHelper {
    const val BACKUP_REMINDER_THRESHOLD_DAYS = 14L
    const val BACKUP_REMINDER_THRESHOLD_MILLIS = BACKUP_REMINDER_THRESHOLD_DAYS * 24L * 60L * 60L * 1000L
    const val BACKUP_BANNER_DISMISS_MILLIS = 3L * 24L * 60L * 60L * 1000L

    fun countAffectedEntriesForCurrency(
        currentCurrencyCode: String,
        targetCurrencyCode: String,
        transactions: List<TransactionEntity>,
        debtEntries: List<DebtEntryEntity>
    ): Int {
        if (currentCurrencyCode.equals(targetCurrencyCode, ignoreCase = true)) return 0
        val txCount = transactions.count { it.currencyCode.equals(currentCurrencyCode, ignoreCase = true) }
        val debtCount = debtEntries.count { it.currencyCode.equals(currentCurrencyCode, ignoreCase = true) }
        return txCount + debtCount
    }

    fun shouldShowBackupReminderBanner(
        transactionCount: Int,
        prefs: AppPreferencesState,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (transactionCount < 1) return false
        val autoBackupHealthy = prefs.autoBackupEnabled &&
            !prefs.autoBackupTreeUri.isNullOrBlank() &&
            prefs.lastAutoBackupError.isNullOrBlank()
        if (autoBackupHealthy) return false
        if (nowMillis < prefs.backupBannerDismissedUntil) return false

        val lastBackupAt = prefs.lastBackupAt ?: return true
        return (nowMillis - lastBackupAt) >= BACKUP_REMINDER_THRESHOLD_MILLIS
    }

    fun daysSinceLastBackup(lastBackupAt: Long?, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (lastBackupAt == null || lastBackupAt <= 0L) return null
        val diff = (nowMillis - lastBackupAt).coerceAtLeast(0L)
        return diff / (24L * 60L * 60L * 1000L)
    }
}
