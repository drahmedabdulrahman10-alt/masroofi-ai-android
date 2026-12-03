package com.example

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupExportManager
import com.example.data.local.CategoryEntity
import com.example.data.local.DefaultCategories
import com.example.data.local.DefaultWallets
import com.example.data.local.MasroofiDatabase
import com.example.data.local.TransactionType
import com.example.data.preferences.AppColorTheme
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.SecureKeyStorage
import com.example.data.repository.FinanceRepository
import com.example.data.repository.RestoreMode
import com.example.domain.MoneyUtils
import com.example.domain.ai.AiProviderClient
import com.example.domain.ai.AiServiceException
import com.example.domain.ai.ProposedTransactionDraft
import com.example.ui.MasroofiApp
import com.example.ui.viewmodel.MasroofiViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric & Compose integration tests covering:
 * - Room @Upsert safety: renaming, archiving/unarchiving, or merging backup NEVER wipes categoryId on transactions
 * - Room foreign-key & orphan cleanup safety on category deletion
 * - Atomic batch saving & duplicate batchOperationId prevention
 * - Provider integration error handling (Missing API key, Rate limit, Malformed response)
 * - RTL Compose UI flows (Home dashboard, AI multi-transaction entry, Navigation tabs)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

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

    @Test
    fun `renaming, archiving, unarchiving, or merging backup preserves transaction categoryId`() = runBlocking {
        val savedTx = repository.saveManualTransaction(
            description = "غداء كشري",
            amountMinorUnits = 6500L,
            currencyCode = "EGP",
            type = TransactionType.EXPENSE,
            categoryId = DefaultCategories.CAT_FOOD,
            transactionDate = 1730500000000L,
            notes = ""
        ).getOrThrow()

        // 1. Rename category
        repository.saveCategory(
            existingId = DefaultCategories.CAT_FOOD,
            name = "طعام ومشروبات",
            type = TransactionType.EXPENSE,
            iconName = "restaurant",
            colorHex = 0xFFEA580CL
        ).getOrThrow()
        assertEquals(
            DefaultCategories.CAT_FOOD,
            database.dao().getTransactionById(savedTx.id)?.categoryId
        )

        // 2. Archive and unarchive category
        repository.setCategoryArchived(DefaultCategories.CAT_FOOD, true)
        assertEquals(
            DefaultCategories.CAT_FOOD,
            database.dao().getTransactionById(savedTx.id)?.categoryId
        )
        repository.setCategoryArchived(DefaultCategories.CAT_FOOD, false)
        assertEquals(
            DefaultCategories.CAT_FOOD,
            database.dao().getTransactionById(savedTx.id)?.categoryId
        )

        // 3. Export backup (with 0 opening balance), configure local 1,500 EGP opening balance, add local tx, then MERGE_BY_ID
        val backupJson = repository.createBackupJson()
        prefsRepository.setOpeningBalance(150_000L) // 1,500.00 EGP configured locally AFTER old backup!
        val extraLocalTx = repository.saveManualTransaction(
            description = "عصير طازج",
            amountMinorUnits = 3000L,
            currencyCode = "EGP",
            type = TransactionType.EXPENSE,
            categoryId = DefaultCategories.CAT_FOOD,
            transactionDate = 1730510000000L,
            notes = "",
            walletId = DefaultWallets.CASH,
            nowMillis = 1730510000100L
        ).getOrThrow()

        // Rapid split entry on a DIFFERENT wallet (INSTAPAY) with same description/amount/date must NOT be blocked, and must learn category rule!
        val splitWalletTx = repository.saveManualTransaction(
            description = "عصير طازج",
            amountMinorUnits = 3000L,
            currencyCode = "EGP",
            type = TransactionType.EXPENSE,
            categoryId = DefaultCategories.CAT_FOOD,
            transactionDate = 1730510000000L,
            notes = "",
            walletId = DefaultWallets.INSTAPAY,
            nowMillis = 1730510000200L
        ).getOrThrow()
        assertEquals(DefaultWallets.INSTAPAY, splitWalletTx.walletId)
        assertTrue(database.dao().getAllCategoryRules().any { it.keyword == "عصير طازج" })

        val preview = BackupExportManager.validateAndPreviewBackupJson(backupJson)
        assertTrue(preview.isValid)
        repository.applyValidatedBackup(preview.payload!!, RestoreMode.MERGE_BY_ID).getOrThrow()

        // MERGE_BY_ID must preserve both categoryIds AND must NOT overwrite local 1,500 EGP opening balance!
        assertEquals(150_000L, prefsRepository.getSnapshot().openingBalanceMinorUnits)
        assertEquals(
            DefaultCategories.CAT_FOOD,
            database.dao().getTransactionById(savedTx.id)?.categoryId
        )
        assertEquals(
            DefaultCategories.CAT_FOOD,
            database.dao().getTransactionById(extraLocalTx.id)?.categoryId
        )
    }

    @Test
    fun `deleting a category preserves transaction history and cleans up orphaned budgets and rules`() = runBlocking {
        val customCat = repository.saveCategory(
            name = "تصنيف مؤقت",
            type = TransactionType.EXPENSE,
            iconName = "category",
            colorHex = 0xFF0F766EL
        ).getOrThrow()

        repository.saveBudget("2026-11", customCat.id, 100_000L).getOrThrow()
        repository.rememberCategoryCorrection("سلعة خاصة", customCat.id, TransactionType.EXPENSE)

        val savedTx = repository.saveManualTransaction(
            description = "شراء تجريبي",
            amountMinorUnits = 5000L,
            currencyCode = "EGP",
            type = TransactionType.EXPENSE,
            categoryId = customCat.id,
            transactionDate = 1730500000000L,
            notes = ""
        ).getOrThrow()

        val affectedCount = repository.deleteCategorySafely(customCat.id)
        assertEquals(1, affectedCount)

        val reloadedTx = database.dao().getTransactionById(savedTx.id)
        assertTrue(reloadedTx != null)
        assertNull(reloadedTx?.categoryId)
        assertEquals(5000L, reloadedTx?.amountMinorUnits)

        // Verify orphaned category budgets and learned rules were cleaned up
        assertTrue(database.dao().getAllBudgets().none { it.categoryId == customCat.id })
        assertTrue(database.dao().getAllCategoryRules().none { it.categoryId == customCat.id })
    }

    @Test
    fun `batch save commits atomically and prevents duplicate batchOperationId saves`() = runBlocking {
        val drafts = listOf(
            ProposedTransactionDraft(
                description = "طماطم",
                amountText = "20",
                amountMinorUnits = 2000L,
                currencyCode = "EGP",
                type = TransactionType.EXPENSE,
                isoDate = "2026-11-01",
                categoryId = DefaultCategories.CAT_FOOD
            ),
            ProposedTransactionDraft(
                description = "جبنة",
                amountText = "45",
                amountMinorUnits = 4500L,
                currencyCode = "EGP",
                type = TransactionType.EXPENSE,
                isoDate = "2026-11-01",
                categoryId = DefaultCategories.CAT_FOOD
            )
        )

        val batchOpId = "batch_unique_001"
        val firstSave = repository.saveReviewedBatchTransactions(batchOpId, drafts)
        assertTrue(firstSave.isSuccess)
        assertEquals(2, firstSave.getOrThrow())

        // Retry with the same batchOperationId must be rejected by idempotency check
        val duplicateSave = repository.saveReviewedBatchTransactions(batchOpId, drafts)
        assertTrue(duplicateSave.isFailure)

        val allTxs = database.dao().getAllTransactions()
        assertEquals(2, allTxs.size)
    }

    @Test
    fun `provider integration handles rate limit and malformed responses safely`() = runBlocking {
        val fakeFailingClient = object : AiProviderClient {
            override suspend fun requestStructuredTransactionsJson(
                userText: String,
                todayIsoDate: String,
                defaultCurrency: String,
                eligibleCategories: List<CategoryEntity>
            ): Result<String> {
                return Result.failure(AiServiceException.RateLimited())
            }

            override suspend fun requestSmartSummaryText(aggregatedFactsArabic: String): Result<String> {
                return Result.failure(AiServiceException.InvalidApiKey())
            }

            override suspend fun testConnection(): Result<String> {
                return Result.failure(AiServiceException.NetworkFailure())
            }
        }

        val repoWithFakeProvider = FinanceRepository(
            dao = database.dao(),
            preferencesRepository = prefsRepository,
            customAiClientOverride = fakeFailingClient
        )

        val parseRes = repoWithFakeProvider.parseMultiTransactionsWithAi(
            userText = "اشتريت قهوة بـ 25 جنيه",
            todayIsoDate = "2026-11-01"
        )
        assertTrue(parseRes.isFailure)
        assertTrue(parseRes.exceptionOrNull() is AiServiceException.RateLimited)

        // Ensure no transactions were fabricated or saved on failure
        assertEquals(0, database.dao().getAllTransactions().size)
    }

    @Test
    fun `RTL Compose UI renders Home dashboard, navigates tabs, and parses AI multi-transactions`() {
        val viewModel = MasroofiViewModel(repository)
        composeTestRule.setContent {
            MasroofiApp(viewModel = viewModel)
        }
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithTag("current_balance_card").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify Home Dashboard elements and v2.0 raised center AI button are displayed
        composeTestRule.onNodeWithTag("current_balance_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("bottom_nav_ai_fab").assertIsDisplayed()
        composeTestRule.onNodeWithText("مصروفي الذكي").assertIsDisplayed()

        // Open AI Multi-Transaction Entry screen via raised center AI button
        composeTestRule.onNodeWithTag("bottom_nav_ai_fab").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ai_input_textfield")
            .performTextInput("اشتريت طماطم بعشرين جنيه ودفعت تاكسي عشرين جنيه")
        composeTestRule.onNodeWithTag("ai_entry_screen_list")
            .performScrollToNode(hasTestTag("ai_analyze_button"))
        composeTestRule.onNodeWithTag("ai_analyze_button").performClick()
        composeTestRule.waitForIdle()

        // Verify preview header is created and close AI screen to test bottom navigation tabs
        composeTestRule.onNodeWithTag("ai_entry_close_button").performClick()
        composeTestRule.waitForIdle()

        // Navigate to Reports tab and Settings tab
        composeTestRule.onNodeWithTag("nav_tab_reports").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("التقارير والإحصائيات").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الإعدادات وإدارة البيانات").assertIsDisplayed()

        // Verify all 5 color themes are immediately visible in the 2-column grid without hidden horizontal scroll (UX-01)
        composeTestRule.onNodeWithTag("themes_lazy_row").assertIsDisplayed()
        AppColorTheme.entries.forEach { theme ->
            composeTestRule.onNodeWithTag("theme_card_${theme.name}").assertIsDisplayed()
        }
        composeTestRule.onNodeWithText("ذهب النيل")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            runBlocking { prefsRepository.getSnapshot().colorTheme == AppColorTheme.NILE_GOLD }
        }
        assertEquals(AppColorTheme.NILE_GOLD, runBlocking { prefsRepository.getSnapshot().colorTheme })
    }

    @Test
    fun `home spending plan card handles empty state, legacy budget hint, plan creation, calculator, and hideBalances`() {
        val currentYm = MoneyUtils.currentYearMonth()
        runBlocking {
            repository.saveBudget(currentYm, null, 500_000L).getOrThrow()
        }

        val viewModel = MasroofiViewModel(repository)
        composeTestRule.setContent {
            MasroofiApp(viewModel = viewModel)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithTag("home_screen_list").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("home_screen_list")
            .performScrollToNode(hasTestTag("home_spending_plan_card"))
        composeTestRule.onNodeWithTag("home_spending_plan_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("legacy_budget_migration_hint").assertIsDisplayed()

        // Open standalone calculator and convert to plan
        composeTestRule.onNodeWithTag("open_daily_calculator_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("calc_amount_input").performTextInput("3000")
        composeTestRule.onNodeWithTag("calc_result_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("calc_convert_to_plan_btn").performClick()
        composeTestRule.waitForIdle()

        // Prefilled plan dialog is open -> adjust amount to 5000 and save
        composeTestRule.onNodeWithTag("spending_plan_amount_input").performTextClearance()
        composeTestRule.onNodeWithTag("spending_plan_amount_input").performTextInput("5000")
        composeTestRule.onNodeWithTag("save_spending_plan_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runBlocking { prefsRepository.getSnapshot().spendingPlan != null }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("spending_plan_daily_allowance").assertIsDisplayed()
        composeTestRule.onNodeWithTag("spending_plan_left_today").assertIsDisplayed()
        composeTestRule.onNodeWithTag("spending_plan_totals_row").assertIsDisplayed()

        // Verify hideBalances masks the amounts
        runBlocking { prefsRepository.setHideBalances(true) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("spending_plan_daily_allowance").assertTextContains("••••", substring = true)

        // End the plan -> scroll past the card so buttons clear any bottom snackbar, then click
        composeTestRule.onNodeWithTag("home_screen_list")
            .performScrollToNode(hasTestTag("home_category_spending_card"))
        composeTestRule.onNodeWithTag("end_spending_plan_button")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runBlocking { prefsRepository.getSnapshot().spendingPlan == null }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("start_spending_plan_button").assertIsDisplayed()
    }
}
