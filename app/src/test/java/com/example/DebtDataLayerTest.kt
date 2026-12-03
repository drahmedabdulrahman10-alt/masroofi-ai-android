package com.example

import android.content.Context
import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupExportManager
import com.example.data.local.BudgetEntity
import com.example.data.local.DebtEntryEntity
import com.example.data.local.DebtKind
import com.example.data.local.DefaultCategories
import com.example.data.local.DefaultWallets
import com.example.data.local.MasroofiDatabase
import com.example.data.local.PersonEntity
import com.example.data.local.RefundAccountingMode
import com.example.data.local.RoomConverters
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.SecureKeyStorage
import com.example.data.repository.FinanceRepository
import com.example.data.repository.RestoreMode
import com.example.domain.FinancialCalculator
import com.example.ui.viewmodel.MasroofiUiState
import com.example.ui.viewmodel.MasroofiViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DebtDataLayerTest {

    private lateinit var context: Context
    private lateinit var database: MasroofiDatabase
    private lateinit var prefsRepository: AppPreferencesRepository
    private lateinit var repository: FinanceRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MasroofiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val testDataStore = object : DataStore<Preferences> {
            private val mutex = Mutex()
            private val state = MutableStateFlow(emptyPreferences())
            override val data: Flow<Preferences> = state
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                mutex.withLock {
                    val updated = transform(state.value)
                    state.value = updated
                    updated
                }
        }
        prefsRepository = AppPreferencesRepository(context, SecureKeyStorage(context), testDataStore)
        repository = FinanceRepository(database.dao(), prefsRepository)
        runBlocking {
            repository.ensureDefaultCategoriesSeeded()
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun awaitUiState(
        viewModel: MasroofiViewModel,
        timeoutMs: Long = 5_000L,
        predicate: (MasroofiUiState) -> Boolean
    ): MasroofiUiState {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            val current = viewModel.uiState.value
            if (predicate(current)) {
                return current
            }
            Thread.sleep(15)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val last = viewModel.uiState.value
        assertTrue("Timed out waiting for expected MasroofiUiState. Last state: $last", predicate(last))
        return last
    }

    @Test
    fun `debt cash effect and per-person net math handle all 4 kinds and affectsBalance`() {
        val ahmed = PersonEntity(id = "p_ahmed", name = "أحمد", createdAt = 1000L, updatedAt = 1000L)
        val sara = PersonEntity(id = "p_sara", name = "سارة", createdAt = 2000L, updatedAt = 2000L)

        val entries = listOf(
            // Ahmed: lent 500 EGP (cash -500), repaid 200 EGP (cash +200), plus historical lent 100 EGP (affectsBalance = false)
            DebtEntryEntity(
                id = "d1",
                personId = ahmed.id,
                kind = DebtKind.LENT,
                amountMinorUnits = 50_000L,
                entryDate = 10_000L,
                affectsBalance = true
            ),
            DebtEntryEntity(
                id = "d2",
                personId = ahmed.id,
                kind = DebtKind.REPAID_TO_ME,
                amountMinorUnits = 20_000L,
                entryDate = 11_000L,
                affectsBalance = true
            ),
            DebtEntryEntity(
                id = "d3",
                personId = ahmed.id,
                kind = DebtKind.LENT,
                amountMinorUnits = 10_000L,
                entryDate = 12_000L,
                affectsBalance = false
            ),
            // Sara: borrowed 400 EGP (cash +400), I repaid 150 EGP (cash -150)
            DebtEntryEntity(
                id = "d4",
                personId = sara.id,
                kind = DebtKind.BORROWED,
                amountMinorUnits = 40_000L,
                entryDate = 13_000L,
                affectsBalance = true
            ),
            DebtEntryEntity(
                id = "d5",
                personId = sara.id,
                kind = DebtKind.I_REPAID,
                amountMinorUnits = 15_000L,
                entryDate = 14_000L,
                affectsBalance = true
            )
        )

        // Cash effect: -500 + 200 + 0 (affectsBalance=false) + 400 - 150 = -50.00 EGP (-5,000 minor)
        val cashEffect = FinancialCalculator.calculateDebtCashEffect(entries, activeCurrencyCode = "EGP")
        assertEquals(-5_000L, cashEffect)

        val currentBalance = FinancialCalculator.calculateCurrentBalance(
            openingBalanceMinorUnits = 100_000L, // 1,000 EGP
            allSavedTransactions = emptyList(),
            debtEntries = entries
        )
        assertEquals(95_000L, currentBalance)

        // Per-person & global summary:
        // Ahmed: owedToMe = (500 + 100) - 200 = 400 EGP (+40,000), iOwe = 0, net = +40,000 (ليا)
        // Sara: owedToMe = 0, iOwe = 400 - 150 = 250 EGP (25,000), net = -25,000 (عليا)
        val debtSummary = FinancialCalculator.buildDebtSummary(
            people = listOf(ahmed, sara),
            debtEntries = entries,
            activeCurrencyCode = "EGP"
        )
        val ahmedBal = debtSummary.personBalances.first { it.person.id == ahmed.id }
        val saraBal = debtSummary.personBalances.first { it.person.id == sara.id }

        assertEquals(40_000L, ahmedBal.owedToMeMinorUnits)
        assertEquals(0L, ahmedBal.iOweMinorUnits)
        assertEquals(40_000L, ahmedBal.netMinorUnits)

        assertEquals(0L, saraBal.owedToMeMinorUnits)
        assertEquals(25_000L, saraBal.iOweMinorUnits)
        assertEquals(-25_000L, saraBal.netMinorUnits)

        assertEquals(40_000L, debtSummary.totalOwedToMeMinorUnits)
        assertEquals(25_000L, debtSummary.totalIOweMinorUnits)
        assertEquals(15_000L, debtSummary.netOverallMinorUnits)
    }

    @Test
    fun `currency filtering isolates debts by currency and summaries never count debts as income or expense`() {
        val person = PersonEntity(id = "p1", name = "كريم", createdAt = 1000L, updatedAt = 1000L)
        val categories = DefaultCategories.all(now = 1700000000000L)
        val tx = TransactionEntity(
            id = "tx1",
            description = "مشتريات سوبرماركت",
            amountMinorUnits = 30_000L, // 300 EGP expense
            currencyCode = "EGP",
            type = TransactionType.EXPENSE,
            categoryId = DefaultCategories.CAT_FOOD,
            transactionDate = 1730500000000L
        )
        val budget = BudgetEntity(
            id = "2026-11_OVERALL",
            yearMonth = "2026-11",
            categoryId = null,
            limitMinorUnits = 200_000L // 2,000 EGP
        )
        val debts = listOf(
            DebtEntryEntity(
                id = "de_egp_lent",
                personId = person.id,
                kind = DebtKind.LENT,
                amountMinorUnits = 20_000L, // 200 EGP
                currencyCode = "EGP",
                entryDate = 1730500000000L
            ),
            DebtEntryEntity(
                id = "de_egp_borrowed",
                personId = person.id,
                kind = DebtKind.BORROWED,
                amountMinorUnits = 50_000L, // 500 EGP
                currencyCode = "EGP",
                entryDate = 1730510000000L
            ),
            DebtEntryEntity(
                id = "de_usd_lent",
                personId = person.id,
                kind = DebtKind.LENT,
                amountMinorUnits = 10_000L, // $100 USD - must NOT mix into EGP!
                currencyCode = "USD",
                entryDate = 1730520000000L
            )
        )

        val summaryEgp = FinancialCalculator.buildSummary(
            openingBalanceMinorUnits = 100_000L, // 1,000 EGP
            openingBalanceConfigured = true,
            allTransactions = listOf(tx),
            periodTransactions = listOf(tx),
            previousPeriodTransactions = emptyList(),
            categories = categories,
            monthBudgets = listOf(budget),
            activeCurrencyCode = "EGP",
            debtEntries = debts
        )

        // Balance = 1,000 (opening) - 300 (tx) - 200 (EGP lent) + 500 (EGP borrowed) = 1,000 EGP (100,000 minor)
        // USD 100 lent is ignored in EGP mode!
        assertEquals(100_000L, summaryEgp.currentBalanceMinor)

        // Income, expense, net cash flow, budgets, category breakdown, daily trends MUST NOT include debts!
        assertEquals(0L, summaryEgp.totalAllTimeIncomeMinor)
        assertEquals(30_000L, summaryEgp.totalAllTimeExpenseMinor)
        assertEquals(0L, summaryEgp.periodIncomeMinor)
        assertEquals(30_000L, summaryEgp.periodExpenseMinor)
        assertEquals(-30_000L, summaryEgp.periodNetCashFlowMinor)
        assertEquals(30_000L, summaryEgp.overallBudget?.spentMinorUnits)
        assertEquals(1, summaryEgp.expenseByCategory.size)
        assertEquals(30_000L, summaryEgp.expenseByCategory[0].totalMinorUnits)
        assertEquals(1, summaryEgp.dailyTrends.size)
        assertEquals(30_000L, summaryEgp.dailyTrends[0].expenseMinorUnits)
        assertEquals(0L, summaryEgp.dailyTrends[0].incomeMinorUnits)

        // DebtSummary in EGP vs USD
        val egpDebtSummary = FinancialCalculator.buildDebtSummary(listOf(person), debts, "EGP")
        assertEquals(0L, egpDebtSummary.totalOwedToMeMinorUnits)
        assertEquals(30_000L, egpDebtSummary.totalIOweMinorUnits) // borrowed 500 - lent 200 = 300 عليا
        assertEquals(1, egpDebtSummary.foreignCurrencyEntryCount)

        val usdDebtSummary = FinancialCalculator.buildDebtSummary(listOf(person), debts, "USD")
        assertEquals(10_000L, usdDebtSummary.totalOwedToMeMinorUnits) // $100 ليا
        assertEquals(0L, usdDebtSummary.totalIOweMinorUnits)
        assertEquals(2, usdDebtSummary.foreignCurrencyEntryCount)
    }

    @Test
    fun `repository and ViewModel handle wallet filter, validation, upsert safety, cascade delete, and settlePerson`() {
        runBlocking {
            prefsRepository.setOpeningBalance(200_000L) // 2,000 EGP
        }
        val viewModel = MasroofiViewModel(repository)
        val subscriberJob: Job = CoroutineScope(Dispatchers.Unconfined).launch {
            viewModel.uiState.collect {}
        }

        try {
            val person = runBlocking {
                repository.savePerson(name = "محمود", phone = "01112223333").getOrThrow()
            }

            // Validation: non-positive amount and non-existent person must fail
            runBlocking {
                assertTrue(
                    repository.addDebtEntry(
                        personId = person.id,
                        kind = DebtKind.LENT,
                        amountMinorUnits = 0L
                    ).isFailure
                )
                assertTrue(
                    repository.addDebtEntry(
                        personId = "missing_person_id",
                        kind = DebtKind.LENT,
                        amountMinorUnits = 5_000L
                    ).isFailure
                )
            }

            // Lent 300 EGP via CASH, Borrowed 500 EGP via INSTAPAY (via ViewModel action too)
            val cashLent = runBlocking {
                repository.addDebtEntry(
                    personId = person.id,
                    kind = DebtKind.LENT,
                    amountMinorUnits = 30_000L,
                    walletId = DefaultWallets.CASH,
                    entryDate = 1730500000000L
                ).getOrThrow()
            }
            viewModel.addDebtEntry(
                personId = person.id,
                kind = DebtKind.BORROWED,
                amountText = "500",
                isoDate = "2026-11-02",
                walletId = DefaultWallets.INSTAPAY,
                note = "تحويل انستاباي"
            )

            // Wait for ViewModel ALL-wallets state:
            // Opening 2,000 - 300 (CASH lent) + 500 (INSTAPAY borrowed) = 2,200 EGP (220,000)
            // Net for Mahmoud = 300 - 500 = -200 EGP (-20,000 -> عليا 200)
            val allWalletState = awaitUiState(viewModel) {
                it.isLoaded &&
                    it.people.size == 1 &&
                    it.debtEntries.size == 2 &&
                    it.homeSummary.currentBalanceMinor == 220_000L
            }
            assertEquals(0L, allWalletState.debtSummary.totalOwedToMeMinorUnits)
            assertEquals(20_000L, allWalletState.debtSummary.totalIOweMinorUnits)
            assertNotNull(allWalletState.snackbarMessage)

            // Renaming and archiving person via @Upsert MUST NOT cascade-delete debt_entries!
            viewModel.savePerson(existingId = person.id, name = "محمود علي", phone = "01112223333")
            awaitUiState(viewModel) { it.people.singleOrNull()?.name == "محمود علي" }
            viewModel.archivePerson(person.id, archived = true)
            awaitUiState(viewModel) { it.people.singleOrNull()?.isArchived == true }
            viewModel.archivePerson(person.id, archived = false)
            awaitUiState(viewModel) { it.people.singleOrNull()?.isArchived == false }
            assertEquals(2, runBlocking { database.dao().getDebtEntriesForPerson(person.id).size })

            // Filter Home by CASH wallet: opening excluded (0) + CASH debt (-300 EGP) = -30,000
            viewModel.setHomeWalletFilter(DefaultWallets.CASH)
            val cashState = awaitUiState(viewModel) {
                it.selectedHomeWalletFilter == DefaultWallets.CASH &&
                    it.homeSummary.currentBalanceMinor == -30_000L
            }
            assertEquals(-30_000L, cashState.homeSummary.currentBalanceMinor)

            // Filter Home by INSTAPAY wallet: +50,000
            viewModel.setHomeWalletFilter(DefaultWallets.INSTAPAY)
            val instaState = awaitUiState(viewModel) {
                it.selectedHomeWalletFilter == DefaultWallets.INSTAPAY &&
                    it.homeSummary.currentBalanceMinor == 50_000L
            }
            assertEquals(50_000L, instaState.homeSummary.currentBalanceMinor)
            viewModel.setHomeWalletFilter(DefaultWallets.ALL)

            // Settle Mahmoud (currently net = -20,000 -> should insert I_REPAID of 20,000 with note "تسوية")
            val settlementNeg = runBlocking {
                repository.settlePerson(person.id, walletId = DefaultWallets.INSTAPAY).getOrThrow()
            }
            assertEquals(DebtKind.I_REPAID, settlementNeg.kind)
            assertEquals(20_000L, settlementNeg.amountMinorUnits)
            assertEquals("تسوية", settlementNeg.note)

            // Settling again when net == 0 must fail safely
            assertTrue(runBlocking { repository.settlePerson(person.id).isFailure })

            // Update cashLent from 300 to 600 EGP -> now net becomes +300 EGP -> settlePerson via ViewModel inserts REPAID_TO_ME of 300 EGP
            viewModel.updateDebtEntry(
                entryId = cashLent.id,
                kind = DebtKind.LENT,
                amountMinorUnits = 60_000L,
                entryDate = cashLent.entryDate,
                walletId = DefaultWallets.CASH,
                note = "تعديل السلفة"
            )
            awaitUiState(viewModel) { it.debtSummary.totalOwedToMeMinorUnits == 30_000L }

            viewModel.settlePerson(person.id, walletId = DefaultWallets.CASH)
            val settledState = awaitUiState(viewModel) {
                it.debtEntries.size == 4 &&
                    it.debtSummary.totalOwedToMeMinorUnits == 0L &&
                    it.debtSummary.totalIOweMinorUnits == 0L
            }
            val latestRepaid = settledState.debtEntries.first { it.kind == DebtKind.REPAID_TO_ME }
            assertEquals(30_000L, latestRepaid.amountMinorUnits)
            assertEquals("تسوية", latestRepaid.note)
            assertEquals(0L, settledState.debtSummary.personBalances.single().netMinorUnits)

            // Deleting person cascades to all debt entries
            viewModel.deletePerson(person.id)
            awaitUiState(viewModel) { it.people.isEmpty() && it.debtEntries.isEmpty() }
            assertTrue(runBlocking { database.dao().getAllDebtEntries().isEmpty() })
        } finally {
            subscriberJob.cancel()
        }
    }

    @Test
    fun `backup v3 round-trips people and debts in REPLACE and MERGE modes and restores legacy v2 JSON`() = runBlocking {
        val p1 = repository.savePerson(name = "طارق", phone = "01099998888", notes = "زميل عمل").getOrThrow()
        val d1 = repository.addDebtEntry(
            personId = p1.id,
            kind = DebtKind.LENT,
            amountMinorUnits = 75_000L,
            walletId = DefaultWallets.INSTAPAY,
            note = "إيجار مشترك",
            affectsBalance = true,
            dueDate = 1735689600000L,
            entryDate = 1730500000000L
        ).getOrThrow()

        val v3Json = repository.createBackupJson()
        assertTrue(v3Json.contains("\"schemaVersion\": 3"))
        assertTrue(v3Json.contains("\"people\""))
        assertTrue(v3Json.contains("\"debtEntries\""))

        val v3Preview = BackupExportManager.validateAndPreviewBackupJson(v3Json)
        assertTrue(v3Preview.isValid)
        assertEquals(3, v3Preview.payload?.schemaVersion)
        assertEquals(1, v3Preview.peopleCount)
        assertEquals(1, v3Preview.debtEntriesCount)

        // Add another local person + debt, then test MERGE_BY_ID preserves both!
        val p2 = repository.savePerson(name = "ندى").getOrThrow()
        repository.addDebtEntry(
            personId = p2.id,
            kind = DebtKind.BORROWED,
            amountMinorUnits = 15_000L,
            entryDate = 1730600000000L
        ).getOrThrow()

        repository.applyValidatedBackup(v3Preview.payload!!, RestoreMode.MERGE_BY_ID).getOrThrow()
        assertEquals(2, database.dao().getAllPeople().size)
        assertEquals(2, database.dao().getAllDebtEntries().size)

        // REPLACE_ALL wipes p2 and restores only p1 + d1
        repository.applyValidatedBackup(v3Preview.payload!!, RestoreMode.REPLACE_ALL).getOrThrow()
        assertEquals(1, database.dao().getAllPeople().size)
        val restoredDebt = database.dao().getAllDebtEntries().single()
        assertEquals(d1.id, restoredDebt.id)
        assertEquals(DebtKind.LENT, restoredDebt.kind)
        assertEquals(75_000L, restoredDebt.amountMinorUnits)
        assertEquals(1735689600000L, restoredDebt.dueDate)
        assertEquals(DefaultWallets.INSTAPAY, restoredDebt.walletId)

        // Restore legacy v2 backup JSON (no people or debtEntries fields)
        val legacyV2Json = """
            {
              "format": "masroofi_backup_v1",
              "schemaVersion": 2,
              "exportedAtMillis": 1730500000000,
              "settings": {
                "currencyCode": "EGP",
                "openingBalanceMinorUnits": 50000,
                "openingBalanceConfigured": true,
                "refundAccountingMode": "${RefundAccountingMode.INCOME_CATEGORY.name}"
              },
              "categories": [
                {
                  "id": "cat_food_drink",
                  "name": "أكل وشرب",
                  "type": "EXPENSE",
                  "iconName": "restaurant",
                  "colorHex": 15357964,
                  "isArchived": false,
                  "isDefault": true,
                  "createdAt": 1700000000000
                }
              ],
              "transactions": [
                {
                  "id": "legacy_tx_1",
                  "description": "كشري",
                  "amountMinorUnits": 4000,
                  "currencyCode": "EGP",
                  "type": "EXPENSE",
                  "categoryId": "cat_food_drink",
                  "transactionDate": 1730500000000,
                  "createdAt": 1730500000000,
                  "updatedAt": 1730500000000,
                  "notes": "",
                  "source": "MANUAL",
                  "batchOperationId": null,
                  "isRefundOffset": false,
                  "walletId": "CASH"
                }
              ],
              "budgets": [],
              "categoryRules": []
            }
        """.trimIndent()

        val v2Preview = BackupExportManager.validateAndPreviewBackupJson(legacyV2Json)
        assertTrue(v2Preview.isValid)
        assertEquals(2, v2Preview.payload?.schemaVersion)
        assertEquals(0, v2Preview.peopleCount)
        assertEquals(0, v2Preview.debtEntriesCount)
        assertEquals(1, v2Preview.transactionsCount)

        // MERGE_BY_ID of v2 backup keeps existing v3 debts untouched while importing legacy_tx_1
        repository.applyValidatedBackup(v2Preview.payload!!, RestoreMode.MERGE_BY_ID).getOrThrow()
        assertEquals(1, database.dao().getAllPeople().size)
        assertEquals(1, database.dao().getAllDebtEntries().size)
        assertNotNull(database.dao().getTransactionById("legacy_tx_1"))

        // REPLACE_ALL of v2 backup wipes debts cleanly
        repository.applyValidatedBackup(v2Preview.payload!!, RestoreMode.REPLACE_ALL).getOrThrow()
        assertEquals(0, database.dao().getAllPeople().size)
        assertEquals(0, database.dao().getAllDebtEntries().size)
        assertEquals(1, database.dao().getAllTransactions().size)
    }

    @Test
    fun `RoomConverters and BackupExportManager fail closed on unknown DebtKind or orphan personId`() {
        val converters = RoomConverters()
        for (kind in DebtKind.entries) {
            assertEquals(kind, converters.toDebtKind(converters.fromDebtKind(kind)))
        }
        val badConverterResult = runCatching { converters.toDebtKind("UNKNOWN_FUTURE_KIND") }
        assertTrue(badConverterResult.isFailure)

        val badKindJson = """
            {
              "format": "masroofi_backup_v1",
              "schemaVersion": 3,
              "exportedAtMillis": 1730500000000,
              "categories": [],
              "transactions": [],
              "budgets": [],
              "categoryRules": [],
              "people": [
                { "id": "p1", "name": "أحمد", "phone": "", "notes": "", "isArchived": false, "createdAt": 1000, "updatedAt": 1000 }
              ],
              "debtEntries": [
                { "id": "d1", "personId": "p1", "kind": "FORGIVEN_MAGIC", "amountMinorUnits": 5000, "currencyCode": "EGP", "entryDate": 1000, "walletId": "CASH", "note": "", "affectsBalance": true, "dueDate": null, "createdAt": 1000, "updatedAt": 1000 }
              ]
            }
        """.trimIndent()
        assertFalse(BackupExportManager.validateAndPreviewBackupJson(badKindJson).isValid)

        val orphanPersonJson = """
            {
              "format": "masroofi_backup_v1",
              "schemaVersion": 3,
              "exportedAtMillis": 1730500000000,
              "categories": [],
              "transactions": [],
              "budgets": [],
              "categoryRules": [],
              "people": [],
              "debtEntries": [
                { "id": "d1", "personId": "missing_person", "kind": "LENT", "amountMinorUnits": 5000, "currencyCode": "EGP", "entryDate": 1000, "walletId": "CASH", "note": "", "affectsBalance": true, "dueDate": null, "createdAt": 1000, "updatedAt": 1000 }
              ]
            }
        """.trimIndent()
        assertFalse(BackupExportManager.validateAndPreviewBackupJson(orphanPersonJson).isValid)
    }
}
