package com.example.domain.report

import com.example.data.local.CategoryEntity
import com.example.data.local.DebtEntryEntity
import com.example.data.local.DefaultWallets
import com.example.data.local.PersonEntity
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

data class PeriodDebtReportRow(
    val entry: DebtEntryEntity,
    val personName: String,
    val walletName: String,
    val cashDeltaMinorUnits: Long,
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
    val periodTransactions: List<TransactionEntity>,
    val debtRows: List<PeriodDebtReportRow> = emptyList(),
    val periodEndDebtOwedToMeMinorUnits: Long = 0L,
    val periodEndDebtIOweMinorUnits: Long = 0L,
    val periodEndDebtNetMinorUnits: Long = 0L
)

private sealed interface ChronologicalLedgerEvent {
    val eventDate: Long
    val createdAt: Long
    val sortTieOrder: Int
    val id: String

    data class TxEvent(val tx: TransactionEntity) : ChronologicalLedgerEvent {
        override val eventDate: Long get() = tx.transactionDate
        override val createdAt: Long get() = tx.createdAt
        override val sortTieOrder: Int get() = 0
        override val id: String get() = tx.id
    }

    data class DebtEvent(val entry: DebtEntryEntity) : ChronologicalLedgerEvent {
        override val eventDate: Long get() = entry.entryDate
        override val createdAt: Long get() = entry.createdAt
        override val sortTieOrder: Int get() = 1
        override val id: String get() = entry.id
    }
}

/**
 * Pure-Kotlin builder for a full financial statement over a chosen date range.
 * Reuses [FinancialCalculator] for all balance, income/expense, refund-offset, debt cash-effect,
 * and category rules.
 *
 * Debt movements are presented in a dedicated [debtRows] table (never counted as income/expense),
 * while chronological running balances across both [rows] and [debtRows] interleave all cash
 * movements so every row's running balance and the closing balance stay exact.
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
        generatedAtMillis: Long = System.currentTimeMillis(),
        debtEntries: List<DebtEntryEntity> = emptyList(),
        people: List<PersonEntity> = emptyList()
    ): PeriodReport {
        val categoriesMap = categories.associateBy { it.id }
        val peopleMap = people.associateBy { it.id }

        val currencyTxs = allTransactions.filter {
            it.currencyCode.equals(currencyCode, ignoreCase = true)
        }
        val currencyDebts = debtEntries.filter {
            it.currencyCode.equals(currencyCode, ignoreCase = true)
        }

        val priorTxs = currencyTxs.filter { it.transactionDate < periodStartMillis }
        val priorDebts = currencyDebts.filter { it.entryDate < periodStartMillis }
        val startingBalance = FinancialCalculator.calculateCurrentBalance(
            openingBalanceMinorUnits = openingBalanceMinorUnits,
            allSavedTransactions = priorTxs,
            debtEntries = priorDebts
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

        val periodDebts = currencyDebts
            .filter { it.entryDate in periodStartMillis..periodEndMillis }
            .sortedWith(
                compareBy<DebtEntryEntity> { it.entryDate }
                    .thenBy { it.createdAt }
                    .thenBy { it.id }
            )

        val totalIncome = FinancialCalculator.calculateTotalIncome(periodTxs)
        val totalExpense = FinancialCalculator.calculateTotalExpenses(periodTxs)
        val netCashFlow = FinancialCalculator.calculateNetCashFlow(periodTxs)
        val closingBalance = FinancialCalculator.calculateCurrentBalance(
            openingBalanceMinorUnits = startingBalance,
            allSavedTransactions = periodTxs,
            debtEntries = periodDebts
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

        // Walk transactions and debt movements together chronologically so runningBalanceAfterMinorUnits
        // is accurate at every row in both the transactions table and the debts table.
        val timeline = (periodTxs.map { ChronologicalLedgerEvent.TxEvent(it) } +
            periodDebts.map { ChronologicalLedgerEvent.DebtEvent(it) })
            .sortedWith(
                compareBy<ChronologicalLedgerEvent> { it.eventDate }
                    .thenBy { it.createdAt }
                    .thenBy { it.sortTieOrder }
                    .thenBy { it.id }
            )

        var runningBalance = startingBalance
        val rows = ArrayList<PeriodReportRow>(periodTxs.size)
        val debtRows = ArrayList<PeriodDebtReportRow>(periodDebts.size)

        for (event in timeline) {
            when (event) {
                is ChronologicalLedgerEvent.TxEvent -> {
                    val tx = event.tx
                    runningBalance = FinancialCalculator.calculateCurrentBalance(
                        openingBalanceMinorUnits = runningBalance,
                        allSavedTransactions = listOf(tx)
                    )
                    rows.add(
                        PeriodReportRow(
                            transaction = tx,
                            categoryName = tx.categoryId?.let { categoriesMap[it]?.name } ?: "غير مصنف",
                            walletName = DefaultWallets.fromId(tx.walletId).arabicName,
                            runningBalanceAfterMinorUnits = runningBalance
                        )
                    )
                }

                is ChronologicalLedgerEvent.DebtEvent -> {
                    val entry = event.entry
                    val cashDelta = FinancialCalculator.debtEntryCashDelta(entry)
                    runningBalance += cashDelta
                    debtRows.add(
                        PeriodDebtReportRow(
                            entry = entry,
                            personName = peopleMap[entry.personId]?.name ?: "شخص غير محدد",
                            walletName = DefaultWallets.fromId(entry.walletId).arabicName,
                            cashDeltaMinorUnits = cashDelta,
                            runningBalanceAfterMinorUnits = runningBalance
                        )
                    )
                }
            }
        }

        val debtsUpToPeriodEnd = currencyDebts.filter { it.entryDate <= periodEndMillis }
        val knownPersonIds = peopleMap.keys
        val extraPeople = debtsUpToPeriodEnd
            .asSequence()
            .map { it.personId }
            .distinct()
            .filter { it !in knownPersonIds }
            .map { pid -> PersonEntity(id = pid, name = "شخص غير محدد") }
            .toList()
        val debtSummaryAsOfEnd = FinancialCalculator.buildDebtSummary(
            people = people + extraPeople,
            debtEntries = debtsUpToPeriodEnd,
            activeCurrencyCode = currencyCode
        )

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
            periodTransactions = periodTxs,
            debtRows = debtRows,
            periodEndDebtOwedToMeMinorUnits = debtSummaryAsOfEnd.totalOwedToMeMinorUnits,
            periodEndDebtIOweMinorUnits = debtSummaryAsOfEnd.totalIOweMinorUnits,
            periodEndDebtNetMinorUnits = debtSummaryAsOfEnd.netOverallMinorUnits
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
