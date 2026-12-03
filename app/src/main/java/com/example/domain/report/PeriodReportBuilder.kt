package com.example.domain.report

import com.example.data.local.CategoryEntity
import com.example.data.local.DefaultWallets
import com.example.data.local.RefundAccountingMode
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.CategoryBreakdownItem
import com.example.domain.FinancialCalculator
import com.example.domain.MoneyUtils

data class WalletPeriodSummary(
    val walletId: String,
    val walletName: String,
    val incomeMinorUnits: Long,
    val expenseMinorUnits: Long,
    val netMinorUnits: Long,
    val transactionCount: Int
)

data class PeriodReportRow(
    val transaction: TransactionEntity,
    val categoryName: String,
    val walletName: String,
    val runningBalanceAfterMinorUnits: Long
)

data class PeriodReport(
    val periodStartMillis: Long,
    val periodEndMillis: Long,
    val periodStartIso: String,
    val periodEndIso: String,
    val periodLabel: String,
    val generatedAtMillis: Long,
    val currencyCode: String,
    val currencySymbol: String,
    val startingBalanceMinorUnits: Long,
    val totalIncomeMinorUnits: Long,
    val totalExpenseMinorUnits: Long,
    val netCashFlowMinorUnits: Long,
    val closingBalanceMinorUnits: Long,
    val expenseByCategory: List<CategoryBreakdownItem>,
    val incomeByCategory: List<CategoryBreakdownItem>,
    val walletTotals: List<WalletPeriodSummary>,
    val rows: List<PeriodReportRow>,
    val periodTransactions: List<TransactionEntity>
)

/**
 * Pure-Kotlin builder for a full financial statement over a chosen date range.
 * Reuses [FinancialCalculator] for all balance, income/expense, refund-offset, and category rules.
 */
object PeriodReportBuilder {

    fun build(
        periodStartMillis: Long,
        periodEndMillis: Long,
        periodLabel: String,
        allTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        openingBalanceMinorUnits: Long,
        currencyCode: String,
        currencySymbol: String,
        @Suppress("UNUSED_PARAMETER")
        refundAccountingMode: RefundAccountingMode = RefundAccountingMode.INCOME_CATEGORY,
        generatedAtMillis: Long = System.currentTimeMillis()
    ): PeriodReport {
        val categoriesMap = categories.associateBy { it.id }

        val currencyTxs = allTransactions.filter {
            it.currencyCode.equals(currencyCode, ignoreCase = true)
        }

        val priorTxs = currencyTxs.filter { it.transactionDate < periodStartMillis }
        val startingBalance = FinancialCalculator.calculateCurrentBalance(
            openingBalanceMinorUnits = openingBalanceMinorUnits,
            allSavedTransactions = priorTxs
        )

        val periodTxs = FinancialCalculator.filterByDateRange(
            transactions = currencyTxs,
            startMillisInclusive = periodStartMillis,
            endMillisInclusive = periodEndMillis
        ).sortedWith(
            compareBy<TransactionEntity> { it.transactionDate }
                .thenBy { it.createdAt }
                .thenBy { it.id }
        )

        val totalIncome = FinancialCalculator.calculateTotalIncome(periodTxs)
        val totalExpense = FinancialCalculator.calculateTotalExpenses(periodTxs)
        val netCashFlow = FinancialCalculator.calculateNetCashFlow(periodTxs)
        val closingBalance = FinancialCalculator.calculateCurrentBalance(
            openingBalanceMinorUnits = startingBalance,
            allSavedTransactions = periodTxs
        )

        val expenseByCategory = FinancialCalculator.calculateExpenseCategoryBreakdown(
            periodTransactions = periodTxs,
            categoriesMap = categoriesMap
        )
        val incomeByCategory = calculateIncomeCategoryBreakdown(
            periodTransactions = periodTxs,
            categoriesMap = categoriesMap
        )

        val walletTotals = periodTxs
            .groupBy { DefaultWallets.fromId(it.walletId).id }
            .map { (walletId, txs) ->
                WalletPeriodSummary(
                    walletId = walletId,
                    walletName = DefaultWallets.fromId(walletId).arabicName,
                    incomeMinorUnits = FinancialCalculator.calculateTotalIncome(txs),
                    expenseMinorUnits = FinancialCalculator.calculateTotalExpenses(txs),
                    netMinorUnits = FinancialCalculator.calculateNetCashFlow(txs),
                    transactionCount = txs.size
                )
            }
            .sortedByDescending { it.incomeMinorUnits + it.expenseMinorUnits }

        var runningBalance = startingBalance
        val rows = periodTxs.map { tx ->
            runningBalance = FinancialCalculator.calculateCurrentBalance(
                openingBalanceMinorUnits = runningBalance,
                allSavedTransactions = listOf(tx)
            )
            PeriodReportRow(
                transaction = tx,
                categoryName = tx.categoryId?.let { categoriesMap[it]?.name } ?: "غير مصنف",
                walletName = DefaultWallets.fromId(tx.walletId).arabicName,
                runningBalanceAfterMinorUnits = runningBalance
            )
        }

        return PeriodReport(
            periodStartMillis = periodStartMillis,
            periodEndMillis = periodEndMillis,
            periodStartIso = MoneyUtils.epochMillisToIsoDate(periodStartMillis),
            periodEndIso = MoneyUtils.epochMillisToIsoDate(periodEndMillis),
            periodLabel = periodLabel,
            generatedAtMillis = generatedAtMillis,
            currencyCode = currencyCode,
            currencySymbol = currencySymbol,
            startingBalanceMinorUnits = startingBalance,
            totalIncomeMinorUnits = totalIncome,
            totalExpenseMinorUnits = totalExpense,
            netCashFlowMinorUnits = netCashFlow,
            closingBalanceMinorUnits = closingBalance,
            expenseByCategory = expenseByCategory,
            incomeByCategory = incomeByCategory,
            walletTotals = walletTotals,
            rows = rows,
            periodTransactions = periodTxs
        )
    }

    private fun calculateIncomeCategoryBreakdown(
        periodTransactions: List<TransactionEntity>,
        categoriesMap: Map<String, CategoryEntity>
    ): List<CategoryBreakdownItem> {
        val incomeTxs = periodTransactions.filter {
            it.type == TransactionType.INCOME && !it.isRefundOffset
        }
        if (incomeTxs.isEmpty()) return emptyList()

        val rawTotals = incomeTxs
            .groupBy { it.categoryId }
            .map { (catId, txs) ->
                Triple(catId, txs.sumOf { it.amountMinorUnits }, txs.size)
            }
            .filter { it.second > 0L }

        val totalIncome = rawTotals.sumOf { it.second }
        if (totalIncome <= 0L) return emptyList()

        return rawTotals
            .sortedByDescending { it.second }
            .map { (catId, amount, count) ->
                val category = catId?.let { categoriesMap[it] }
                val percentage = (amount.toDouble() * 100.0) / totalIncome.toDouble()
                CategoryBreakdownItem(
                    categoryId = catId,
                    categoryName = category?.name ?: "غير مصنف",
                    iconName = category?.iconName ?: "help_outline",
                    colorHex = category?.colorHex ?: 0xFF64748BL,
                    totalMinorUnits = amount,
                    percentageOfTotal = percentage,
                    transactionCount = count
                )
            }
    }
}
