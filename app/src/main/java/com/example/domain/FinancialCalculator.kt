package com.example.domain

import com.example.data.local.BudgetEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.DebtEntryEntity
import com.example.data.local.DebtKind
import com.example.data.local.DefaultWallets
import com.example.data.local.PersonEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class BudgetStatus {
    UNSET,
    NORMAL,
    APPROACHING, // >= 80%
    EXCEEDED     // > 100%
}

data class BudgetSummary(
    val budgetId: String?,
    val categoryId: String?,
    val categoryName: String?,
    val limitMinorUnits: Long,
    val spentMinorUnits: Long,
    val remainingMinorUnits: Long,
    val percentageUsed: Double,
    val status: BudgetStatus
)

data class BurnRateForecast(
    val elapsedDays: Int,
    val remainingDays: Int,
    val totalDaysInMonth: Int,
    val dailyAverageMinorUnits: Long,
    val projectedMonthEndMinorUnits: Long,
    val recommendedDailyAllowanceMinorUnits: Long,
    val willExceedBudget: Boolean
)

data class CategoryBreakdownItem(
    val categoryId: String?,
    val categoryName: String,
    val iconName: String,
    val colorHex: Long,
    val totalMinorUnits: Long,
    val percentageOfTotal: Double,
    val transactionCount: Int
)

data class DailySpendingPoint(
    val isoDate: String,
    val dayLabel: String,
    val expenseMinorUnits: Long,
    val incomeMinorUnits: Long
)

data class MonthlyComparisonSummary(
    val currentPeriodExpenseMinor: Long,
    val previousPeriodExpenseMinor: Long,
    val hasComparisonData: Boolean,
    val differenceMinorUnits: Long,
    val percentageChange: Double?
)

data class FinancialSummary(
    val openingBalanceMinorUnits: Long,
    val openingBalanceConfigured: Boolean,
    val totalAllTimeIncomeMinor: Long,
    val totalAllTimeExpenseMinor: Long,
    val currentBalanceMinor: Long,
    val periodIncomeMinor: Long,
    val periodExpenseMinor: Long,
    val periodNetCashFlowMinor: Long,
    val overallBudget: BudgetSummary?,
    val categoryBudgets: List<BudgetSummary>,
    val expenseByCategory: List<CategoryBreakdownItem>,
    val dailyTrends: List<DailySpendingPoint>,
    val monthlyComparison: MonthlyComparisonSummary,
    val burnRateForecast: BurnRateForecast? = null,
    val foreignCurrencyCount: Int = 0
)

data class PersonDebtBalance(
    val person: PersonEntity,
    val currencyCode: String,
    val lentMinorUnits: Long,
    val repaidToMeMinorUnits: Long,
    val borrowedMinorUnits: Long,
    val iRepaidMinorUnits: Long,
    val owedToMeMinorUnits: Long,
    val iOweMinorUnits: Long,
    val netMinorUnits: Long,
    val entryCount: Int,
    val foreignCurrencyEntryCount: Int = 0,
    val nearestDueDateMillis: Long? = null,
    val lastActivityMillis: Long? = null
)

data class DebtSummary(
    val currencyCode: String = "EGP",
    val totalOwedToMeMinorUnits: Long = 0L,
    val totalIOweMinorUnits: Long = 0L,
    val netOverallMinorUnits: Long = 0L,
    val personBalances: List<PersonDebtBalance> = emptyList(),
    val foreignCurrencyEntryCount: Int = 0
)

/**
 * Pure, deterministic financial calculator for Masroofi AI.
 * Never fabricates numbers, protects against division by zero, preserves strict accounting
 * invariants across refund offsets, and computes smart burn-rate forecasts.
 */
object FinancialCalculator {

    fun calculateTotalIncome(transactions: List<TransactionEntity>): Long {
        val standardIncome = transactions
            .asSequence()
            .filter { it.type == TransactionType.INCOME && !it.isRefundOffset }
            .sumOf { it.amountMinorUnits }

        val grossExpenses = transactions
            .asSequence()
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountMinorUnits }

        val refundOffsets = transactions
            .asSequence()
            .filter { it.type == TransactionType.INCOME && it.isRefundOffset }
            .sumOf { it.amountMinorUnits }

        // If refund offsets exceed gross expenses in the period, preserve the net surplus in income
        // so that (TotalIncome - TotalExpenses) ALWAYS equals exact net cash flow!
        val excessRefundSurplus = (refundOffsets - grossExpenses).coerceAtLeast(0L)
        return standardIncome + excessRefundSurplus
    }

    fun calculateTotalExpenses(transactions: List<TransactionEntity>): Long {
        val grossExpenses = transactions
            .asSequence()
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountMinorUnits }

        val refundOffsets = transactions
            .asSequence()
            .filter { it.type == TransactionType.INCOME && it.isRefundOffset }
            .sumOf { it.amountMinorUnits }

        return (grossExpenses - refundOffsets).coerceAtLeast(0L)
    }

    fun calculateNetCashFlow(transactions: List<TransactionEntity>): Long {
        return calculateTotalIncome(transactions) - calculateTotalExpenses(transactions)
    }

    fun debtEntryCashDelta(entry: DebtEntryEntity): Long {
        if (!entry.affectsBalance) return 0L
        return when (entry.kind) {
            DebtKind.LENT -> -entry.amountMinorUnits
            DebtKind.REPAID_TO_ME -> entry.amountMinorUnits
            DebtKind.BORROWED -> entry.amountMinorUnits
            DebtKind.I_REPAID -> -entry.amountMinorUnits
        }
    }

    fun calculateDebtCashEffect(
        debtEntries: List<DebtEntryEntity>,
        activeCurrencyCode: String? = null,
        walletFilter: String = DefaultWallets.ALL
    ): Long {
        val filterByWallet = walletFilter.isNotBlank() &&
            !walletFilter.equals(DefaultWallets.ALL, ignoreCase = true)
        return debtEntries
            .asSequence()
            .filter { it.affectsBalance }
            .filter { entry ->
                activeCurrencyCode == null ||
                    entry.currencyCode.equals(activeCurrencyCode, ignoreCase = true)
            }
            .filter { entry ->
                !filterByWallet || entry.walletId.equals(walletFilter, ignoreCase = true)
            }
            .sumOf { debtEntryCashDelta(it) }
    }

    fun calculatePersonDebtBalance(
        person: PersonEntity,
        entries: List<DebtEntryEntity>,
        activeCurrencyCode: String = "EGP"
    ): PersonDebtBalance {
        val matching = entries.filter {
            it.currencyCode.equals(activeCurrencyCode, ignoreCase = true)
        }
        val foreignCount = entries.size - matching.size

        var lent = 0L
        var repaidToMe = 0L
        var borrowed = 0L
        var iRepaid = 0L
        for (entry in matching) {
            when (entry.kind) {
                DebtKind.LENT -> lent += entry.amountMinorUnits
                DebtKind.REPAID_TO_ME -> repaidToMe += entry.amountMinorUnits
                DebtKind.BORROWED -> borrowed += entry.amountMinorUnits
                DebtKind.I_REPAID -> iRepaid += entry.amountMinorUnits
            }
        }

        val owedToMe = lent - repaidToMe
        val iOwe = borrowed - iRepaid
        val net = owedToMe - iOwe
        val nearestDueDate = if (net != 0L) {
            matching.mapNotNull { it.dueDate }.minOrNull()
        } else {
            null
        }
        val lastActivity = matching.maxOfOrNull { it.entryDate }

        return PersonDebtBalance(
            person = person,
            currencyCode = activeCurrencyCode,
            lentMinorUnits = lent,
            repaidToMeMinorUnits = repaidToMe,
            borrowedMinorUnits = borrowed,
            iRepaidMinorUnits = iRepaid,
            owedToMeMinorUnits = owedToMe,
            iOweMinorUnits = iOwe,
            netMinorUnits = net,
            entryCount = matching.size,
            foreignCurrencyEntryCount = foreignCount,
            nearestDueDateMillis = nearestDueDate,
            lastActivityMillis = lastActivity
        )
    }

    fun buildDebtSummary(
        people: List<PersonEntity>,
        debtEntries: List<DebtEntryEntity>,
        activeCurrencyCode: String = "EGP"
    ): DebtSummary {
        val entriesByPerson = debtEntries.groupBy { it.personId }
        val balances = people.map { person ->
            calculatePersonDebtBalance(
                person = person,
                entries = entriesByPerson[person.id].orEmpty(),
                activeCurrencyCode = activeCurrencyCode
            )
        }
        val totalOwedToMe = balances.sumOf { it.netMinorUnits.coerceAtLeast(0L) }
        val totalIOwe = balances.sumOf { (-it.netMinorUnits).coerceAtLeast(0L) }
        val totalForeign = debtEntries.count {
            !it.currencyCode.equals(activeCurrencyCode, ignoreCase = true)
        }

        return DebtSummary(
            currencyCode = activeCurrencyCode,
            totalOwedToMeMinorUnits = totalOwedToMe,
            totalIOweMinorUnits = totalIOwe,
            netOverallMinorUnits = totalOwedToMe - totalIOwe,
            personBalances = balances,
            foreignCurrencyEntryCount = totalForeign
        )
    }

    fun calculateCurrentBalance(
        openingBalanceMinorUnits: Long,
        allSavedTransactions: List<TransactionEntity>,
        debtEntries: List<DebtEntryEntity> = emptyList()
    ): Long {
        val netFlow = allSavedTransactions.sumOf { tx ->
            when (tx.type) {
                TransactionType.INCOME -> tx.amountMinorUnits
                TransactionType.EXPENSE -> -tx.amountMinorUnits
            }
        }
        val debtFlow = calculateDebtCashEffect(debtEntries)
        return openingBalanceMinorUnits + netFlow + debtFlow
    }

    /**
     * Computes net recorded total per categoryId:
     * - For EXPENSE categories: gross expenses minus any refund offsets linked to that category.
     * - For INCOME categories: sum of non-offset income linked to that category.
     */
    fun calculateNetCategoryTotals(
        allTransactions: List<TransactionEntity>,
        categoriesMap: Map<String, CategoryEntity>
    ): Map<String?, Long> {
        val result = mutableMapOf<String?, Long>()
        val grouped = allTransactions.groupBy { it.categoryId }
        for ((catId, list) in grouped) {
            val cat = catId?.let { categoriesMap[it] }
            val total = if (cat?.type == TransactionType.INCOME) {
                list.filter { it.type == TransactionType.INCOME && !it.isRefundOffset }
                    .sumOf { it.amountMinorUnits }
            } else {
                val expenses = list.filter { it.type == TransactionType.EXPENSE }
                    .sumOf { it.amountMinorUnits }
                val offsets = list.filter { it.type == TransactionType.INCOME && it.isRefundOffset }
                    .sumOf { it.amountMinorUnits }
                (expenses - offsets).coerceAtLeast(0L)
            }
            result[catId] = total
        }
        return result
    }

    fun filterByDateRange(
        transactions: List<TransactionEntity>,
        startMillisInclusive: Long,
        endMillisInclusive: Long
    ): List<TransactionEntity> {
        return transactions.filter { tx ->
            tx.transactionDate in startMillisInclusive..endMillisInclusive
        }
    }

    fun calculateExpenseCategoryBreakdown(
        periodTransactions: List<TransactionEntity>,
        categoriesMap: Map<String, CategoryEntity>
    ): List<CategoryBreakdownItem> {
        val expenseTransactions = periodTransactions.filter { it.type == TransactionType.EXPENSE }
        val refundOffsetsByCategory = periodTransactions
            .filter { it.type == TransactionType.INCOME && it.isRefundOffset }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.amountMinorUnits } }

        if (expenseTransactions.isEmpty()) return emptyList()

        val grouped = expenseTransactions.groupBy { it.categoryId }
        val rawTotals = grouped.map { (catId, txs) ->
            val gross = txs.sumOf { it.amountMinorUnits }
            val offset = refundOffsetsByCategory[catId] ?: 0L
            val net = (gross - offset).coerceAtLeast(0L)
            Triple(catId, net, txs.size)
        }.filter { it.second > 0L }

        val totalExpenses = rawTotals.sumOf { it.second }
        if (totalExpenses <= 0L) return emptyList()

        return rawTotals
            .sortedByDescending { it.second }
            .map { (catId, netTotal, count) ->
                val category = catId?.let { categoriesMap[it] }
                val percentage = (netTotal.toDouble() * 100.0) / totalExpenses.toDouble()
                CategoryBreakdownItem(
                    categoryId = catId,
                    categoryName = category?.name ?: "غير مصنف",
                    iconName = category?.iconName ?: "help_outline",
                    colorHex = category?.colorHex ?: 0xFF64748BL,
                    totalMinorUnits = netTotal,
                    percentageOfTotal = percentage,
                    transactionCount = count
                )
            }
    }

    fun calculateBudgetSummary(
        budget: BudgetEntity?,
        spentMinorUnits: Long,
        categoryName: String? = null
    ): BudgetSummary? {
        if (budget == null || budget.limitMinorUnits <= 0L) return null
        val limit = budget.limitMinorUnits
        val remaining = limit - spentMinorUnits
        val pct = (spentMinorUnits.toDouble() * 100.0) / limit.toDouble()
        val status = when {
            spentMinorUnits > limit -> BudgetStatus.EXCEEDED
            pct >= 80.0 -> BudgetStatus.APPROACHING
            else -> BudgetStatus.NORMAL
        }
        return BudgetSummary(
            budgetId = budget.id,
            categoryId = budget.categoryId,
            categoryName = categoryName,
            limitMinorUnits = limit,
            spentMinorUnits = spentMinorUnits,
            remainingMinorUnits = remaining,
            percentageUsed = pct,
            status = status
        )
    }

    /**
     * Computes proactive burn-rate and daily allowance guidance when viewing the active month.
     */
    fun calculateBurnRateForecast(
        overallBudget: BudgetSummary?,
        targetYearMonth: String?,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): BurnRateForecast? {
        if (overallBudget == null || targetYearMonth.isNullOrBlank()) return null
        val parsedYm = runCatching { YearMonth.parse(targetYearMonth.trim()) }.getOrNull() ?: return null
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val currentYm = YearMonth.from(today)
        if (parsedYm != currentYm) return null

        val totalDays = parsedYm.lengthOfMonth()
        val elapsedDays = today.dayOfMonth.coerceAtLeast(1)
        val remainingDays = (totalDays - today.dayOfMonth).coerceAtLeast(0)

        val dailyAvg = overallBudget.spentMinorUnits / elapsedDays
        val projected = dailyAvg * totalDays
        val recommendedDaily = if (remainingDays > 0 && overallBudget.remainingMinorUnits > 0) {
            overallBudget.remainingMinorUnits / remainingDays
        } else {
            0L
        }
        val willExceed = overallBudget.spentMinorUnits > 0L &&
            overallBudget.remainingMinorUnits > 0L &&
            projected > overallBudget.limitMinorUnits

        return BurnRateForecast(
            elapsedDays = elapsedDays,
            remainingDays = remainingDays,
            totalDaysInMonth = totalDays,
            dailyAverageMinorUnits = dailyAvg,
            projectedMonthEndMinorUnits = projected,
            recommendedDailyAllowanceMinorUnits = recommendedDaily,
            willExceedBudget = willExceed
        )
    }

    fun calculateDailyTrends(
        periodTransactions: List<TransactionEntity>
    ): List<DailySpendingPoint> {
        if (periodTransactions.isEmpty()) return emptyList()
        val byDay = periodTransactions.groupBy { MoneyUtils.epochMillisToIsoDate(it.transactionDate) }
        val sortedDates = byDay.keys.sorted()
        val firstDate = runCatching { LocalDate.parse(sortedDates.first()) }.getOrNull()
        val lastDate = runCatching { LocalDate.parse(sortedDates.last()) }.getOrNull()

        // Fill zero-spend days when span <= 31 days so daily bar spacing reflects real calendar continuity
        if (firstDate != null && lastDate != null) {
            val spanDays = ChronoUnit.DAYS.between(firstDate, lastDate)
            if (spanDays in 1..31) {
                val points = mutableListOf<DailySpendingPoint>()
                for (offset in 0..spanDays) {
                    val day = firstDate.plusDays(offset)
                    val iso = day.toString()
                    val list = byDay[iso].orEmpty()
                    points.add(
                        DailySpendingPoint(
                            isoDate = iso,
                            dayLabel = iso.takeLast(5),
                            expenseMinorUnits = calculateTotalExpenses(list),
                            incomeMinorUnits = calculateTotalIncome(list)
                        )
                    )
                }
                return points
            }
        }

        return sortedDates.map { isoDate ->
            val list = byDay[isoDate].orEmpty()
            DailySpendingPoint(
                isoDate = isoDate,
                dayLabel = isoDate.takeLast(5),
                expenseMinorUnits = calculateTotalExpenses(list),
                incomeMinorUnits = calculateTotalIncome(list)
            )
        }
    }

    fun calculateMonthlyComparison(
        currentPeriodTransactions: List<TransactionEntity>,
        previousPeriodTransactions: List<TransactionEntity>
    ): MonthlyComparisonSummary {
        val currentExpense = calculateTotalExpenses(currentPeriodTransactions)
        val prevExpense = calculateTotalExpenses(previousPeriodTransactions)
        val hasPreviousData = previousPeriodTransactions.any { it.type == TransactionType.EXPENSE } &&
            prevExpense > 0L
        val diff = currentExpense - prevExpense
        val pctChange = if (hasPreviousData) {
            (diff.toDouble() * 100.0) / prevExpense.toDouble()
        } else {
            null
        }
        return MonthlyComparisonSummary(
            currentPeriodExpenseMinor = currentExpense,
            previousPeriodExpenseMinor = prevExpense,
            hasComparisonData = hasPreviousData,
            differenceMinorUnits = diff,
            percentageChange = pctChange
        )
    }

    fun buildSummary(
        openingBalanceMinorUnits: Long,
        openingBalanceConfigured: Boolean,
        allTransactions: List<TransactionEntity>,
        periodTransactions: List<TransactionEntity>,
        previousPeriodTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        monthBudgets: List<BudgetEntity>,
        activeCurrencyCode: String = "EGP",
        budgetTargetYearMonth: String? = null,
        includeBudgets: Boolean = true,
        nowMillis: Long = System.currentTimeMillis(),
        debtEntries: List<DebtEntryEntity> = emptyList()
    ): FinancialSummary {
        val categoriesMap = categories.associateBy { it.id }

        // Separate matching-currency transactions if foreign currency items exist so sums never mix 1 USD == 1 EGP
        val matchingAllTxs = allTransactions.filter {
            it.currencyCode.equals(activeCurrencyCode, ignoreCase = true)
        }
        val foreignCount = allTransactions.size - matchingAllTxs.size
        val effectiveAllTxs = if (matchingAllTxs.isNotEmpty() || allTransactions.isEmpty()) {
            matchingAllTxs
        } else {
            allTransactions
        }
        val effectivePeriodTxs = periodTransactions.filter {
            it.currencyCode.equals(activeCurrencyCode, ignoreCase = true)
        }.ifEmpty {
            if (periodTransactions.all { !it.currencyCode.equals(activeCurrencyCode, ignoreCase = true) } && matchingAllTxs.isEmpty()) {
                periodTransactions
            } else {
                emptyList()
            }
        }
        val effectivePrevPeriodTxs = previousPeriodTransactions.filter {
            it.currencyCode.equals(activeCurrencyCode, ignoreCase = true)
        }

        val matchingDebtEntries = debtEntries.filter {
            it.currencyCode.equals(activeCurrencyCode, ignoreCase = true)
        }

        val allTimeIncome = calculateTotalIncome(effectiveAllTxs)
        val allTimeExpense = calculateTotalExpenses(effectiveAllTxs)
        val currentBalance = calculateCurrentBalance(
            openingBalanceMinorUnits = openingBalanceMinorUnits,
            allSavedTransactions = effectiveAllTxs,
            debtEntries = matchingDebtEntries
        )

        val periodIncome = calculateTotalIncome(effectivePeriodTxs)
        val periodExpense = calculateTotalExpenses(effectivePeriodTxs)
        val periodNet = periodIncome - periodExpense

        val breakdown = calculateExpenseCategoryBreakdown(effectivePeriodTxs, categoriesMap)
        val overallBudgetEntity = if (includeBudgets) monthBudgets.firstOrNull { it.categoryId == null } else null
        val overallBudgetSummary = calculateBudgetSummary(
            budget = overallBudgetEntity,
            spentMinorUnits = periodExpense,
            categoryName = "الميزانية الشهرية العامة"
        )

        val spentByCategoryMap = breakdown.associate { it.categoryId to it.totalMinorUnits }
        val categoryBudgetSummaries = if (includeBudgets) {
            monthBudgets
                .filter { it.categoryId != null && it.limitMinorUnits > 0L }
                .mapNotNull { b ->
                    val cat = categoriesMap[b.categoryId] ?: return@mapNotNull null
                    val spent = spentByCategoryMap[b.categoryId] ?: 0L
                    calculateBudgetSummary(
                        budget = b,
                        spentMinorUnits = spent,
                        categoryName = cat.name
                    )
                }
        } else {
            emptyList()
        }

        val burnForecast = calculateBurnRateForecast(
            overallBudget = overallBudgetSummary,
            targetYearMonth = budgetTargetYearMonth,
            nowMillis = nowMillis
        )

        val dailyTrends = calculateDailyTrends(effectivePeriodTxs)
        val comparison = calculateMonthlyComparison(effectivePeriodTxs, effectivePrevPeriodTxs)

        return FinancialSummary(
            openingBalanceMinorUnits = openingBalanceMinorUnits,
            openingBalanceConfigured = openingBalanceConfigured,
            totalAllTimeIncomeMinor = allTimeIncome,
            totalAllTimeExpenseMinor = allTimeExpense,
            currentBalanceMinor = currentBalance,
            periodIncomeMinor = periodIncome,
            periodExpenseMinor = periodExpense,
            periodNetCashFlowMinor = periodNet,
            overallBudget = overallBudgetSummary,
            categoryBudgets = categoryBudgetSummaries,
            expenseByCategory = breakdown,
            dailyTrends = dailyTrends,
            monthlyComparison = comparison,
            burnRateForecast = burnForecast,
            foreignCurrencyCount = foreignCount
        )
    }
}
