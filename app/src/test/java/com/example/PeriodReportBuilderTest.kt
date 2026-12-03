package com.example

import com.example.data.local.DefaultCategories
import com.example.data.local.DefaultWallets
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.report.PeriodReportBuilder
import com.example.domain.report.PeriodReportHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodReportBuilderTest {

    private val categories = DefaultCategories.all(now = 1700000000000L)

    @Test
    fun `opening and closing balances respect period boundaries and running balance order`() {
        val periodStart = 1_730_419_200_000L // 2024-11-01 00:00:00 UTC
        val periodEnd = 1_733_011_199_000L   // 2024-11-30 23:59:59 UTC

        val txs = listOf(
            // Before period: +500 EGP -> opening 1000 + 500 = 1500 EGP (150_000)
            TransactionEntity(
                id = "before_1",
                description = "دخل سابق",
                amountMinorUnits = 50_000L,
                type = TransactionType.INCOME,
                categoryId = DefaultCategories.CAT_SALARY,
                transactionDate = periodStart - 10_000L,
                walletId = DefaultWallets.BANK_CARD
            ),
            // Inside period (inserted out of chronological order): -200 EGP on Nov 10
            TransactionEntity(
                id = "in_2",
                description = "مشتريات",
                amountMinorUnits = 20_000L,
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_HOME_GROCERY,
                transactionDate = periodStart + 864_000_000L,
                walletId = DefaultWallets.CASH
            ),
            // Inside period: +300 EGP on Nov 2
            TransactionEntity(
                id = "in_1",
                description = "عمل حر",
                amountMinorUnits = 30_000L,
                type = TransactionType.INCOME,
                categoryId = DefaultCategories.CAT_FREELANCE,
                transactionDate = periodStart + 86_400_000L,
                walletId = DefaultWallets.INSTAPAY
            ),
            // After period: should be ignored
            TransactionEntity(
                id = "after_1",
                description = "مصروف لاحق",
                amountMinorUnits = 99_900L,
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_FOOD,
                transactionDate = periodEnd + 10_000L
            )
        )

        val report = PeriodReportBuilder.build(
            periodStartMillis = periodStart,
            periodEndMillis = periodEnd,
            periodLabel = "نوفمبر 2024",
            allTransactions = txs,
            categories = categories,
            openingBalanceMinorUnits = 100_000L, // 1000 EGP
            currencyCode = "EGP",
            currencySymbol = "ج.م"
        )

        assertEquals(150_000L, report.startingBalanceMinorUnits)
        assertEquals(30_000L, report.totalIncomeMinorUnits)
        assertEquals(20_000L, report.totalExpenseMinorUnits)
        assertEquals(10_000L, report.netCashFlowMinorUnits)
        assertEquals(160_000L, report.closingBalanceMinorUnits)

        assertEquals(2, report.rows.size)
        // Sorted ascending by date: in_1 (+300 -> 1800 EGP), then in_2 (-200 -> 1600 EGP)
        assertEquals("in_1", report.rows[0].transaction.id)
        assertEquals(180_000L, report.rows[0].runningBalanceAfterMinorUnits)
        assertEquals("in_2", report.rows[1].transaction.id)
        assertEquals(160_000L, report.rows[1].runningBalanceAfterMinorUnits)
    }

    @Test
    fun `category totals separate expense and income and label uncategorized`() {
        val start = 1_730_419_200_000L
        val end = 1_733_011_199_000L

        val txs = listOf(
            TransactionEntity(
                id = "e1",
                description = "غداء",
                amountMinorUnits = 30_000L,
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_FOOD,
                transactionDate = start + 1_000L
            ),
            TransactionEntity(
                id = "e2",
                description = "مصروف بدون تصنيف",
                amountMinorUnits = 10_000L,
                type = TransactionType.EXPENSE,
                categoryId = null,
                transactionDate = start + 2_000L
            ),
            TransactionEntity(
                id = "i1",
                description = "مرتب",
                amountMinorUnits = 80_000L,
                type = TransactionType.INCOME,
                categoryId = DefaultCategories.CAT_SALARY,
                transactionDate = start + 3_000L
            ),
            TransactionEntity(
                id = "i2",
                description = "دخل غير مصنف",
                amountMinorUnits = 20_000L,
                type = TransactionType.INCOME,
                categoryId = null,
                transactionDate = start + 4_000L
            )
        )

        val report = PeriodReportBuilder.build(
            periodStartMillis = start,
            periodEndMillis = end,
            periodLabel = "هذا الشهر",
            allTransactions = txs,
            categories = categories,
            openingBalanceMinorUnits = 0L,
            currencyCode = "EGP",
            currencySymbol = "ج.م"
        )

        assertEquals(2, report.expenseByCategory.size)
        assertEquals(DefaultCategories.CAT_FOOD, report.expenseByCategory[0].categoryId)
        assertEquals(30_000L, report.expenseByCategory[0].totalMinorUnits)
        assertEquals(75.0, report.expenseByCategory[0].percentageOfTotal, 0.01)
        assertEquals("غير مصنف", report.expenseByCategory[1].categoryName)
        assertEquals(10_000L, report.expenseByCategory[1].totalMinorUnits)
        assertEquals(25.0, report.expenseByCategory[1].percentageOfTotal, 0.01)

        assertEquals(2, report.incomeByCategory.size)
        assertEquals(DefaultCategories.CAT_SALARY, report.incomeByCategory[0].categoryId)
        assertEquals(80.0, report.incomeByCategory[0].percentageOfTotal, 0.01)
        assertEquals("غير مصنف", report.incomeByCategory[1].categoryName)
        assertEquals(20.0, report.incomeByCategory[1].percentageOfTotal, 0.01)
    }

    @Test
    fun `currency filtering excludes non-matching currency transactions`() {
        val start = 1_730_419_200_000L
        val end = 1_733_011_199_000L

        val txs = listOf(
            TransactionEntity(
                id = "egp_prior",
                description = "رصيد مصري سابق",
                amountMinorUnits = 10_000L,
                currencyCode = "EGP",
                type = TransactionType.INCOME,
                categoryId = DefaultCategories.CAT_SALARY,
                transactionDate = start - 5_000L
            ),
            TransactionEntity(
                id = "usd_prior",
                description = "رصيد دولار سابق",
                amountMinorUnits = 50_000L,
                currencyCode = "USD",
                type = TransactionType.INCOME,
                categoryId = DefaultCategories.CAT_SALARY,
                transactionDate = start - 4_000L
            ),
            TransactionEntity(
                id = "egp_in",
                description = "قهوة",
                amountMinorUnits = 5_000L,
                currencyCode = "egp",
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_FOOD,
                transactionDate = start + 1_000L
            ),
            TransactionEntity(
                id = "usd_in",
                description = "اشتراك دولاري",
                amountMinorUnits = 2_000L,
                currencyCode = "USD",
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_BILLS,
                transactionDate = start + 2_000L
            )
        )

        val report = PeriodReportBuilder.build(
            periodStartMillis = start,
            periodEndMillis = end,
            periodLabel = "هذا الشهر",
            allTransactions = txs,
            categories = categories,
            openingBalanceMinorUnits = 0L,
            currencyCode = "EGP",
            currencySymbol = "ج.م"
        )

        assertEquals(10_000L, report.startingBalanceMinorUnits)
        assertEquals(5_000L, report.totalExpenseMinorUnits)
        assertEquals(5_000L, report.closingBalanceMinorUnits)
        assertEquals(1, report.rows.size)
        assertEquals("egp_in", report.rows.first().transaction.id)
    }

    @Test
    fun `html render escapes dangerous characters and preserves RTL print structure`() {
        val start = 1_730_419_200_000L
        val end = 1_733_011_199_000L
        val xssPayload = "<script>alert(\"xss\")</script> & 'quote'"

        val txs = listOf(
            TransactionEntity(
                id = "xss_tx",
                description = xssPayload,
                notes = "<b>note</b> & \"test\"",
                amountMinorUnits = 12_500L,
                type = TransactionType.EXPENSE,
                categoryId = DefaultCategories.CAT_FOOD,
                transactionDate = start + 1_000L
            )
        )

        val report = PeriodReportBuilder.build(
            periodStartMillis = start,
            periodEndMillis = end,
            periodLabel = "فترة مخصصة",
            allTransactions = txs,
            categories = categories,
            openingBalanceMinorUnits = 50_000L,
            currencyCode = "EGP",
            currencySymbol = "ج.م"
        )

        val html = PeriodReportHtml.render(report)

        assertTrue(html.contains("<html dir=\"rtl\" lang=\"ar\">"))
        assertTrue(html.contains("display: table-header-group"))
        assertTrue(html.contains("&lt;script&gt;alert(&quot;xss&quot;)&lt;/script&gt; &amp; &#39;quote&#39;"))
        assertTrue(html.contains("&lt;b&gt;note&lt;/b&gt; &amp; &quot;test&quot;"))
        assertFalse(html.contains("<script>alert"))
        assertFalse(html.contains("<b>note</b>"))
    }
}
