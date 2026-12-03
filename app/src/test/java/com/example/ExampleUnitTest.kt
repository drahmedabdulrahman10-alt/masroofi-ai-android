package com.example

import com.example.data.backup.BackupExportManager
import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryRuleEntity
import com.example.data.local.DefaultCategories
import com.example.data.local.DefaultWallets
import com.example.data.local.RefundAccountingMode
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSource
import com.example.data.local.TransactionType
import com.example.domain.BudgetStatus
import com.example.domain.FinancialCalculator
import com.example.domain.MoneyUtils
import com.example.domain.ai.EgyptianArabicLocalParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive unit test suite covering:
 * A. Financial calculations, refund surplus accounting invariants, and burn-rate forecasting
 * B. Monetary parsing, Arabic thousands vs decimal commas, and multi-currency stripping
 * C. Egyptian Arabic NLP parsing: compound numbers > 99, relative dates, word-boundary disambiguation,
 *    and bank/InstaPay SMS extraction
 * D. Backup & CSV export validation and spreadsheet formula injection defense
 */
class ExampleUnitTest {

    private val defaultCategories = DefaultCategories.all(now = 1700000000000L)

    // --- A. Financial Calculations ---

    @Test
    fun `financial calculations compute accurate income, expense, net cash flow, and current balance`() {
        val txs = listOf(
            TransactionEntity(
                id = "t1",
                description = "مرتب شهر نوفمبر",
                amountMinorUnits = 800_000L, // 8000.00 EGP
                type = TransactionType.INCOME,
                categoryId = DefaultCategories.CAT_SALARY,
                transactionDate = 1730500000000L
            ),
            TransactionEntity(
                id = "t2",
                description = "إيجار الشقة",
                amountMinorUnits = 200_000L, // 2000.00 EGP
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_HOME_GROCERY,
                transactionDate = 1730510000000L
            ),
            TransactionEntity(
                id = "t3",
                description = "طماطم وجبنة",
                amountMinorUnits = 6_500L, // 65.00 EGP
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_FOOD,
                transactionDate = 1730520000000L
            )
        )

        val totalIncome = FinancialCalculator.calculateTotalIncome(txs)
        val totalExpenses = FinancialCalculator.calculateTotalExpenses(txs)
        val netCashFlow = FinancialCalculator.calculateNetCashFlow(txs)
        val currentBalanceWithOpening = FinancialCalculator.calculateCurrentBalance(
            openingBalanceMinorUnits = 150_000L, // 1500.00 EGP
            allSavedTransactions = txs
        )

        assertEquals(800_000L, totalIncome)
        assertEquals(206_500L, totalExpenses)
        assertEquals(593_500L, netCashFlow)
        assertEquals(743_500L, currentBalanceWithOpening) // 1500 + 8000 - 2065 = 7435.00 EGP
    }

    @Test
    fun `refund offset exceeding period expenses preserves exact accounting balance identity`() {
        val txs = listOf(
            TransactionEntity(
                id = "exp1",
                description = "مصروف قهوة",
                amountMinorUnits = 10_000L, // 100 EGP
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_FOOD,
                transactionDate = 1730500000000L
            ),
            TransactionEntity(
                id = "ref1",
                description = "استرداد مشتريات الشهر الماضي",
                amountMinorUnits = 15_000L, // 150 EGP refund offset
                type = TransactionType.INCOME,
                categoryId = DefaultCategories.CAT_FOOD,
                transactionDate = 1730510000000L,
                isRefundOffset = true
            )
        )

        val opening = 50_000L // 500 EGP
        val income = FinancialCalculator.calculateTotalIncome(txs)
        val expenses = FinancialCalculator.calculateTotalExpenses(txs)
        val netFlow = FinancialCalculator.calculateNetCashFlow(txs)
        val currentBalance = FinancialCalculator.calculateCurrentBalance(opening, txs)

        assertEquals(0L, expenses)
        assertEquals(5_000L, income)
        assertEquals(5_000L, netFlow)
        assertEquals(opening + netFlow, currentBalance)
    }

    @Test
    fun `empty dataset and zero-value denominators do not divide by zero`() {
        val catsMap = defaultCategories.associateBy { it.id }
        val breakdown = FinancialCalculator.calculateExpenseCategoryBreakdown(emptyList(), catsMap)
        assertTrue(breakdown.isEmpty())

        val comparison = FinancialCalculator.calculateMonthlyComparison(emptyList(), emptyList())
        assertFalse(comparison.hasComparisonData)
        assertNull(comparison.percentageChange)
        assertEquals(0L, comparison.currentPeriodExpenseMinor)
    }

    @Test
    fun `category breakdown calculates exact percentages and handles uncategorized`() {
        val catsMap = defaultCategories.associateBy { it.id }
        val txs = listOf(
            TransactionEntity(
                id = "1",
                description = "غداء",
                amountMinorUnits = 15_000L, // 150 EGP (75%)
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_FOOD,
                transactionDate = 1730500000000L
            ),
            TransactionEntity(
                id = "2",
                description = "تاكسي",
                amountMinorUnits = 5_000L, // 50 EGP (25%)
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_TRANSPORT,
                transactionDate = 1730500000000L
            )
        )

        val breakdown = FinancialCalculator.calculateExpenseCategoryBreakdown(txs, catsMap)
        assertEquals(2, breakdown.size)
        assertEquals(DefaultCategories.CAT_FOOD, breakdown[0].categoryId)
        assertEquals(75.0, breakdown[0].percentageOfTotal, 0.001)
        assertEquals(DefaultCategories.CAT_TRANSPORT, breakdown[1].categoryId)
        assertEquals(25.0, breakdown[1].percentageOfTotal, 0.001)
    }

    @Test
    fun `budget calculator detects normal, approaching, and exceeded limits`() {
        val budget = BudgetEntity(
            id = "2026-11_OVERALL",
            yearMonth = "2026-11",
            categoryId = null,
            limitMinorUnits = 500_000L // 5000 EGP
        )

        val normal = FinancialCalculator.calculateBudgetSummary(budget, 200_000L)!!
        assertEquals(BudgetStatus.NORMAL, normal.status)
        assertEquals(300_000L, normal.remainingMinorUnits)
        assertEquals(40.0, normal.percentageUsed, 0.01)

        val approaching = FinancialCalculator.calculateBudgetSummary(budget, 420_000L)!!
        assertEquals(BudgetStatus.APPROACHING, approaching.status)
        assertEquals(84.0, approaching.percentageUsed, 0.01)

        val exceeded = FinancialCalculator.calculateBudgetSummary(budget, 550_000L)!!
        assertEquals(BudgetStatus.EXCEEDED, exceeded.status)
        assertEquals(-50_000L, exceeded.remainingMinorUnits)
        assertEquals(110.0, exceeded.percentageUsed, 0.01)
    }

    // --- B. Numeral Normalization, Thousands Commas & Multi-Currency Validation ---

    @Test
    fun `numeral normalizer and amount parser support Arabic digits, thousands commas, and multi-currencies`() {
        assertEquals(4550L, MoneyUtils.parseAmountToMinorUnits("٤٥٫٥٠"))
        assertEquals(4550L, MoneyUtils.parseAmountToMinorUnits("٤٥،٥٠"))
        assertEquals(150_000L, MoneyUtils.parseAmountToMinorUnits("١،٥٠٠"))
        assertEquals(2000L, MoneyUtils.parseAmountToMinorUnits("٢٠ جنيه"))
        assertEquals(10_000L, MoneyUtils.parseAmountToMinorUnits("100 ر.س"))
        assertEquals(2550L, MoneyUtils.parseAmountToMinorUnits("$25.50"))
        assertEquals(30000L, MoneyUtils.parseAmountToMinorUnits("300"))
        assertNull(MoneyUtils.parseAmountToMinorUnits("0"))
        assertNull(MoneyUtils.parseAmountToMinorUnits("-50"))
        assertNull(MoneyUtils.parseAmountToMinorUnits("abc"))
        assertNull(MoneyUtils.parseAmountToMinorUnits(""))
        assertEquals("•••• ج.م", MoneyUtils.formatMinorUnits(125_000L, "ج.م", masked = true))
    }

    @Test
    fun `local parser detects Egyptian wallets automatically including InstaPay, mobile wallets, and cards`() {
        val instapayRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "قبضت 8000 جنيه مرتب انستاباي",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(DefaultWallets.INSTAPAY, instapayRes.proposals[0].walletId)

        val vodafoneCashRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "حولت 250 جنيه فودافون كاش",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(DefaultWallets.MOBILE_WALLET, vodafoneCashRes.proposals[0].walletId)

        val cardRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "تم خصم مبلغ 450.00 EGP من بطاقتك لدى كارفور",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(DefaultWallets.BANK_CARD, cardRes.proposals[0].walletId)
    }

    // --- C. Egyptian Arabic & AI Multi-Transaction Parsing ---

    @Test
    fun `local parser splits multiple Egyptian Arabic transactions in one sentence accurately`() {
        val input = "اشتريت طماطم بعشرين جنيه وعلبة جبنة بخمسة وأربعين جنيه ودفعت تاكسي عشرين جنيه"
        val res = EgyptianArabicLocalParser.parseNaturalText(
            rawText = input,
            todayIsoDate = "2026-11-01",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )

        assertEquals(3, res.proposals.size)
        assertFalse(res.needsClarification)

        val first = res.proposals[0]
        assertTrue(first.description.contains("طماطم"))
        assertEquals(2000L, first.amountMinorUnits)
        assertEquals(DefaultCategories.CAT_FOOD, first.categoryId)

        val second = res.proposals[1]
        assertTrue(second.description.contains("جبنة"))
        assertEquals(4500L, second.amountMinorUnits)
        assertEquals(DefaultCategories.CAT_FOOD, second.categoryId)

        val third = res.proposals[2]
        assertTrue(third.description.contains("تاكسي"))
        assertEquals(2000L, third.amountMinorUnits)
        assertEquals(DefaultCategories.CAT_TRANSPORT, third.categoryId)
    }

    @Test
    fun `local parser accurately parses compound Arabic numbers above 99 without truncating`() {
        val doctorRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "دفعت كشف دكتور بمية وخمسين جنيه",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(1, doctorRes.proposals.size)
        assertEquals(15_000L, doctorRes.proposals[0].amountMinorUnits) // 150.00 EGP
        assertEquals(DefaultCategories.CAT_HEALTH, doctorRes.proposals[0].categoryId)

        val jacketRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "اشتريت جاكيت بألف وخمسمية جنيه",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(1, jacketRes.proposals.size)
        assertEquals(150_000L, jacketRes.proposals[0].amountMinorUnits) // 1500.00 EGP
        assertEquals(DefaultCategories.CAT_CLOTHING, jacketRes.proposals[0].categoryId)

        val halfThousandRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "دفعت فاتورة كهرباء بألف ونص جنيه",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(150_000L, halfThousandRes.proposals[0].amountMinorUnits) // 1500.00 EGP
    }

    @Test
    fun `local parser respects word boundaries and expense verbs without false income or substring matches`() {
        val giftPurchase = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "اشتريت هدية لأمي بـ 300 جنيه",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(TransactionType.EXPENSE, giftPurchase.proposals[0].type)
        assertEquals(30_000L, giftPurchase.proposals[0].amountMinorUnits)

        val cinemaTicket = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "تذكرة دخول السينما 120 جنيه",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(TransactionType.EXPENSE, cinemaTicket.proposals[0].type)
        assertEquals(DefaultCategories.CAT_ENTERTAINMENT, cinemaTicket.proposals[0].categoryId)

        val grillFood = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "طلبنا مشويات غدا بـ 400 جنيه",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(DefaultCategories.CAT_FOOD, grillFood.proposals[0].categoryId)
    }

    @Test
    fun `local parser resolves Egyptian relative dates and bank SMS messages offline`() {
        val relDateRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "اشتريت امبارح قهوة بـ 30 جنيه وأول امبارح تاكسي بـ 50 جنيه",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(2, relDateRes.proposals.size)
        assertEquals("2026-11-17", relDateRes.proposals[0].isoDate)
        assertFalse(relDateRes.proposals[0].description.contains("امبارح"))
        assertEquals("2026-11-16", relDateRes.proposals[1].isoDate)

        val bankSmsRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "تم خصم مبلغ 450.00 EGP من بطاقتك لدى كارفور",
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(1, bankSmsRes.proposals.size)
        assertEquals(TransactionType.EXPENSE, bankSmsRes.proposals[0].type)
        assertEquals(45_000L, bankSmsRes.proposals[0].amountMinorUnits)
        assertEquals(DefaultCategories.CAT_FOOD, bankSmsRes.proposals[0].categoryId)
    }

    @Test
    fun `local parser parses multi-line shorthand input separately`() {
        val input = """
            طماطم 20
            جبنة 45
            تاكسي 20
            قهوة 25
        """.trimIndent()

        val res = EgyptianArabicLocalParser.parseNaturalText(
            rawText = input,
            todayIsoDate = "2026-11-01",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )

        assertEquals(4, res.proposals.size)
        assertEquals(2000L, res.proposals[0].amountMinorUnits)
        assertEquals(4500L, res.proposals[1].amountMinorUnits)
        assertEquals(2000L, res.proposals[2].amountMinorUnits)
        assertEquals(2500L, res.proposals[3].amountMinorUnits)
    }

    @Test
    fun `local parser understands Egyptian Arabic salary income and home expenses`() {
        val salaryRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "قبضت 8000 جنيه مرتب",
            todayIsoDate = "2026-11-01",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(1, salaryRes.proposals.size)
        assertEquals(TransactionType.INCOME, salaryRes.proposals[0].type)
        assertEquals(800_000L, salaryRes.proposals[0].amountMinorUnits)
        assertEquals(DefaultCategories.CAT_SALARY, salaryRes.proposals[0].categoryId)

        val homeRes = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "اشتريت حاجات للبيت بـ300 جنيه",
            todayIsoDate = "2026-11-01",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(1, homeRes.proposals.size)
        assertEquals(TransactionType.EXPENSE, homeRes.proposals[0].type)
        assertEquals(30_000L, homeRes.proposals[0].amountMinorUnits)
        assertEquals(DefaultCategories.CAT_HOME_GROCERY, homeRes.proposals[0].categoryId)
    }

    @Test
    fun `parser flags missing amounts as ambiguous and never invents a monetary value`() {
        val res = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "اشتريت طماطم وعيش من السوبرماركت",
            todayIsoDate = "2026-11-01",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList()
        )
        assertEquals(1, res.proposals.size)
        assertNull(res.proposals[0].amountMinorUnits)
        assertTrue(res.proposals[0].isAmbiguous)
        assertTrue(res.needsClarification)
    }

    @Test
    fun `AI JSON validator rejects malformed JSON and sanitizes unknown or archived category IDs`() {
        val malformed = EgyptianArabicLocalParser.validateAndMapAiJsonResponse(
            rawJsonResponse = "not valid json",
            todayIsoDate = "2026-11-01",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList(),
            providerLabel = "TestProvider"
        )
        assertTrue(malformed.isFailure)

        val categoriesWithArchivedTransport = defaultCategories.map {
            if (it.id == DefaultCategories.CAT_TRANSPORT) it.copy(isArchived = true) else it
        }
        val jsonWithUnknownAndArchivedCat = """
            {
              "transactions": [
                {
                  "description": "مشوار خاص",
                  "amount": "50.00",
                  "type": "EXPENSE",
                  "date": "2026-11-01",
                  "categoryId": "${DefaultCategories.CAT_TRANSPORT}",
                  "notes": "",
                  "confidence": 0.95
                },
                {
                  "description": "عنصر غير معروف",
                  "amount": "35.00",
                  "type": "EXPENSE",
                  "date": "invalid-date",
                  "categoryId": "invented_ai_category_999",
                  "notes": "",
                  "confidence": 0.90
                }
              ],
              "needsClarification": false,
              "clarificationQuestion": null
            }
        """.trimIndent()

        val validated = EgyptianArabicLocalParser.validateAndMapAiJsonResponse(
            rawJsonResponse = jsonWithUnknownAndArchivedCat,
            todayIsoDate = "2026-11-01",
            defaultCurrency = "EGP",
            eligibleCategories = categoriesWithArchivedTransport,
            learnedRules = emptyList(),
            providerLabel = "TestProvider"
        ).getOrThrow()

        assertEquals(2, validated.proposals.size)
        assertNull(validated.proposals[0].categoryId)
        assertTrue(validated.proposals[0].isAmbiguous)
        assertNull(validated.proposals[1].categoryId)
        assertEquals("2026-11-01", validated.proposals[1].isoDate)
    }

    @Test
    fun `learned category rule overrides default matching`() {
        val customRules = listOf(
            CategoryRuleEntity(
                keyword = "اشتراك نادي",
                categoryId = DefaultCategories.CAT_SPORTS,
                transactionType = TransactionType.EXPENSE
            )
        )
        val res = EgyptianArabicLocalParser.parseNaturalText(
            rawText = "دفعت اشتراك نادي 400 جنيه",
            todayIsoDate = "2026-11-01",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = customRules
        )
        assertEquals(1, res.proposals.size)
        assertEquals(DefaultCategories.CAT_SPORTS, res.proposals[0].categoryId)
    }

    // --- D. Backup & CSV Export Validation & Formula Injection Defense ---

    @Test
    fun `backup manager validates JSON backup, escapes CSV, and neutralizes spreadsheet formula injection`() {
        val tx = TransactionEntity(
            id = "tx_100",
            description = "قهوة",
            amountMinorUnits = 2500L,
            currencyCode = "EGP",
            type = TransactionType.EXPENSE,
            categoryId = DefaultCategories.CAT_FOOD,
            transactionDate = 1730500000000L,
            notes = "مع صديق, وسط البلد",
            source = TransactionSource.MANUAL,
            walletId = DefaultWallets.INSTAPAY
        )
        val maliciousTx = TransactionEntity(
            id = "tx_101",
            description = "=HYPERLINK(\"http://evil.example\",\"Click\")",
            amountMinorUnits = 1000L,
            currencyCode = "EGP",
            type = TransactionType.EXPENSE,
            categoryId = DefaultCategories.CAT_FOOD,
            transactionDate = 1730500000000L,
            notes = "+SUM(1,2)",
            source = TransactionSource.AI_BATCH
        )

        val json = BackupExportManager.createBackupJsonString(
            currencyCode = "EGP",
            openingBalanceMinorUnits = 100_000L,
            openingBalanceConfigured = true,
            refundMode = RefundAccountingMode.INCOME_CATEGORY,
            categories = defaultCategories,
            transactions = listOf(tx),
            budgets = emptyList(),
            categoryRules = emptyList()
        )

        assertFalse(json.contains("api_key", ignoreCase = true))
        val preview = BackupExportManager.validateAndPreviewBackupJson(json)
        assertTrue(preview.isValid)
        assertNotNull(preview.payload)
        assertEquals(1, preview.transactionsCount)
        assertEquals(defaultCategories.size, preview.categoriesCount)

        val csv = BackupExportManager.exportTransactionsToCsv(
            transactions = listOf(tx, maliciousTx),
            categoriesMap = defaultCategories.associateBy { it.id }
        )
        assertTrue(csv.contains("Date,Description,Type,Amount,Currency,Wallet,Category,RefundOffset,Notes"))
        assertTrue(csv.contains("انستاباي"))
        assertTrue(csv.contains("\"مع صديق, وسط البلد\""))
        assertTrue(csv.contains("قهوة"))
        // Verify spreadsheet formulas are neutralized with a leading apostrophe inside quotes
        assertTrue(csv.contains("\"'=HYPERLINK"))
        assertTrue(csv.contains("\"'+SUM(1,2)\""))
    }

    @Test
    fun `AI JSON validator extracts explicit walletId and falls back to original user text`() {
        val explicitWalletJson = """
            {
              "transactions": [
                {
                  "description": "مرتب شهر نوفمبر",
                  "amount": "8000",
                  "type": "INCOME",
                  "date": "2026-11-18",
                  "categoryId": "${DefaultCategories.CAT_SALARY}",
                  "walletId": "INSTAPAY",
                  "notes": "",
                  "confidence": 0.98
                }
              ],
              "needsClarification": false,
              "clarificationQuestion": null
            }
        """.trimIndent()

        val explicitRes = EgyptianArabicLocalParser.validateAndMapAiJsonResponse(
            rawJsonResponse = explicitWalletJson,
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList(),
            providerLabel = "Gemini"
        ).getOrThrow()
        assertEquals(DefaultWallets.INSTAPAY, explicitRes.proposals[0].walletId)

        val omittedWalletJson = """
            {
              "transactions": [
                {
                  "description": "فاتورة كهرباء",
                  "amount": "350",
                  "type": "EXPENSE",
                  "date": "2026-11-18",
                  "categoryId": "${DefaultCategories.CAT_BILLS}",
                  "notes": "",
                  "confidence": 0.95
                }
              ],
              "needsClarification": false,
              "clarificationQuestion": null
            }
        """.trimIndent()

        val fallbackRes = EgyptianArabicLocalParser.validateAndMapAiJsonResponse(
            rawJsonResponse = omittedWalletJson,
            todayIsoDate = "2026-11-18",
            defaultCurrency = "EGP",
            eligibleCategories = defaultCategories,
            learnedRules = emptyList(),
            providerLabel = "OpenRouter",
            originalUserText = "دفعت فاتورة كهرباء 350 جنيه فودافون كاش"
        ).getOrThrow()
        assertEquals(DefaultWallets.MOBILE_WALLET, fallbackRes.proposals[0].walletId)
    }
}
