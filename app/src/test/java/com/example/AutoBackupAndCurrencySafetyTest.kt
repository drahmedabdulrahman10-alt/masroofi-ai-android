package com.example

import com.example.data.backup.AutoBackupFileEntry
import com.example.data.backup.AutoBackupManager
import com.example.data.local.DebtEntryEntity
import com.example.data.local.DebtKind
import com.example.data.local.DefaultWallets
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.preferences.AppPreferencesState
import com.example.data.preferences.AutoBackupFrequency
import com.example.domain.CurrencyChangeHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupAndCurrencySafetyTest {

    @Test
    fun `isBackupDue returns false when disabled or folder is missing`() {
        val now = 1_750_000_000_000L
        assertFalse(
            AutoBackupManager.isBackupDue(
                enabled = false,
                treeUri = "content://com.android.externalstorage.documents/tree/primary%3ADocuments",
                lastAutoBackupAt = null,
                frequency = AutoBackupFrequency.DAILY,
                nowMillis = now
            )
        )
        assertFalse(
            AutoBackupManager.isBackupDue(
                enabled = true,
                treeUri = null,
                lastAutoBackupAt = null,
                frequency = AutoBackupFrequency.DAILY,
                nowMillis = now
            )
        )
        assertFalse(
            AutoBackupManager.isBackupDue(
                enabled = true,
                treeUri = "   ",
                lastAutoBackupAt = null,
                frequency = AutoBackupFrequency.DAILY,
                nowMillis = now
            )
        )
    }

    @Test
    fun `isBackupDue respects daily and weekly intervals`() {
        val now = 1_750_000_000_000L
        val uri = "content://tree/backup"

        // Never backed up before -> due immediately
        assertTrue(
            AutoBackupManager.isBackupDue(
                enabled = true,
                treeUri = uri,
                lastAutoBackupAt = null,
                frequency = AutoBackupFrequency.DAILY,
                nowMillis = now
            )
        )

        // Daily: 23h ago -> not due; 24h ago -> due
        val dayMillis = AutoBackupFrequency.DAILY.intervalMillis
        assertFalse(
            AutoBackupManager.isBackupDue(
                enabled = true,
                treeUri = uri,
                lastAutoBackupAt = now - dayMillis + 1_000L,
                frequency = AutoBackupFrequency.DAILY,
                nowMillis = now
            )
        )
        assertTrue(
            AutoBackupManager.isBackupDue(
                enabled = true,
                treeUri = uri,
                lastAutoBackupAt = now - dayMillis,
                frequency = AutoBackupFrequency.DAILY,
                nowMillis = now
            )
        )

        // Weekly: 6 days ago -> not due; 7 days ago -> due
        val weekMillis = AutoBackupFrequency.WEEKLY.intervalMillis
        assertFalse(
            AutoBackupManager.isBackupDue(
                enabled = true,
                treeUri = uri,
                lastAutoBackupAt = now - (6L * dayMillis),
                frequency = AutoBackupFrequency.WEEKLY,
                nowMillis = now
            )
        )
        assertTrue(
            AutoBackupManager.isBackupDue(
                enabled = true,
                treeUri = uri,
                lastAutoBackupAt = now - weekMillis,
                frequency = AutoBackupFrequency.WEEKLY,
                nowMillis = now
            )
        )
    }

    @Test
    fun `selectFilesToPrune keeps newest 10 auto backups and ignores unrelated files`() {
        val autoFiles = (1..12).map { index ->
            AutoBackupFileEntry(
                documentId = "doc_$index",
                displayName = "masroofi_auto_2026-12-${index.toString().padStart(2, '0')}_1000.json",
                lastModifiedMillis = index * 1_000L
            )
        }
        val unrelated = listOf(
            AutoBackupFileEntry(
                documentId = "manual_1",
                displayName = "masroofi_backup_2026-01-01.json",
                lastModifiedMillis = 100L
            ),
            AutoBackupFileEntry(
                documentId = "notes",
                displayName = "readme.txt",
                lastModifiedMillis = 50L
            )
        )

        val toDelete = AutoBackupManager.selectFilesToPrune(autoFiles + unrelated, keepCount = 10)
        assertEquals(2, toDelete.size)
        assertEquals(listOf("doc_2", "doc_1"), toDelete.map { it.documentId })
    }

    @Test
    fun `selectFilesToPrune returns empty when matching files do not exceed keepCount`() {
        val entries = (1..10).map { index ->
            AutoBackupFileEntry(
                documentId = "doc_$index",
                displayName = "masroofi_auto_2026-12-${index.toString().padStart(2, '0')}_1000.json",
                lastModifiedMillis = index * 1_000L
            )
        }
        assertTrue(AutoBackupManager.selectFilesToPrune(entries, keepCount = 10).isEmpty())
    }

    @Test
    fun `countAffectedEntriesForCurrency counts transactions and debts in current currency only`() {
        val txs = listOf(
            TransactionEntity(
                id = "t1",
                description = "غداء",
                amountMinorUnits = 10_000L,
                currencyCode = "EGP",
                type = TransactionType.EXPENSE,
                categoryId = null,
                transactionDate = 1_700_000_000_000L,
                walletId = DefaultWallets.CASH
            ),
            TransactionEntity(
                id = "t2",
                description = "قهوة",
                amountMinorUnits = 5_000L,
                currencyCode = "egp",
                type = TransactionType.EXPENSE,
                categoryId = null,
                transactionDate = 1_700_000_100_000L,
                walletId = DefaultWallets.CASH
            ),
            TransactionEntity(
                id = "t3",
                description = "سفر",
                amountMinorUnits = 20_000L,
                currencyCode = "SAR",
                type = TransactionType.EXPENSE,
                categoryId = null,
                transactionDate = 1_700_000_200_000L,
                walletId = DefaultWallets.CASH
            )
        )
        val debts = listOf(
            DebtEntryEntity(
                id = "d1",
                personId = "p1",
                kind = DebtKind.LENT,
                amountMinorUnits = 50_000L,
                currencyCode = "EGP",
                entryDate = 1_700_000_300_000L
            ),
            DebtEntryEntity(
                id = "d2",
                personId = "p1",
                kind = DebtKind.BORROWED,
                amountMinorUnits = 10_000L,
                currencyCode = "USD",
                entryDate = 1_700_000_400_000L
            )
        )

        assertEquals(
            0,
            CurrencyChangeHelper.countAffectedEntriesForCurrency("EGP", "EGP", txs, debts)
        )
        assertEquals(
            3,
            CurrencyChangeHelper.countAffectedEntriesForCurrency("EGP", "SAR", txs, debts)
        )
        assertEquals(
            1,
            CurrencyChangeHelper.countAffectedEntriesForCurrency("SAR", "EGP", txs, debts)
        )
    }

    @Test
    fun `shouldShowBackupReminderBanner respects transaction count, healthy auto backup, dismissal, and 14d threshold`() {
        val now = 1_750_000_000_000L
        val fifteenDaysAgo = now - (15L * 24L * 60L * 60L * 1000L)
        val fiveDaysAgo = now - (5L * 24L * 60L * 60L * 1000L)

        // No transactions -> hidden
        assertFalse(
            CurrencyChangeHelper.shouldShowBackupReminderBanner(
                transactionCount = 0,
                prefs = AppPreferencesState(lastBackupAt = null),
                nowMillis = now
            )
        )

        // >= 1 tx and no backup -> shown
        assertTrue(
            CurrencyChangeHelper.shouldShowBackupReminderBanner(
                transactionCount = 1,
                prefs = AppPreferencesState(lastBackupAt = null),
                nowMillis = now
            )
        )

        // Recent manual backup (5 days ago) -> hidden
        assertFalse(
            CurrencyChangeHelper.shouldShowBackupReminderBanner(
                transactionCount = 3,
                prefs = AppPreferencesState(lastBackupAt = fiveDaysAgo),
                nowMillis = now
            )
        )

        // Old backup (15 days ago) -> shown
        assertTrue(
            CurrencyChangeHelper.shouldShowBackupReminderBanner(
                transactionCount = 3,
                prefs = AppPreferencesState(lastBackupAt = fifteenDaysAgo),
                nowMillis = now
            )
        )

        // Dismissed for 3 days -> hidden until expiry
        assertFalse(
            CurrencyChangeHelper.shouldShowBackupReminderBanner(
                transactionCount = 3,
                prefs = AppPreferencesState(
                    lastBackupAt = fifteenDaysAgo,
                    backupBannerDismissedUntil = now + 60_000L
                ),
                nowMillis = now
            )
        )

        // Auto backup enabled and healthy -> hidden even if lastBackupAt is old
        assertFalse(
            CurrencyChangeHelper.shouldShowBackupReminderBanner(
                transactionCount = 3,
                prefs = AppPreferencesState(
                    autoBackupEnabled = true,
                    autoBackupTreeUri = "content://tree/backup",
                    lastAutoBackupError = null,
                    lastBackupAt = fifteenDaysAgo
                ),
                nowMillis = now
            )
        )

        // Auto backup enabled but has error -> shown
        assertTrue(
            CurrencyChangeHelper.shouldShowBackupReminderBanner(
                transactionCount = 3,
                prefs = AppPreferencesState(
                    autoBackupEnabled = true,
                    autoBackupTreeUri = "content://tree/backup",
                    lastAutoBackupError = "انتهت صلاحية الوصول",
                    lastBackupAt = fifteenDaysAgo
                ),
                nowMillis = now
            )
        )
    }
}
