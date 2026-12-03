package com.example.domain

import com.example.data.local.TransactionEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Active user-defined spending plan persisted in DataStore.
 * Dates are inclusive ISO-8601 strings (`YYYY-MM-DD`).
 */
data class SpendingPlan(
    val amountMinorUnits: Long,
    val startIsoDate: String,
    val endIsoDate: String,
    val autoRenew: Boolean = false,
    val createdAt: Long = 0L
)

enum class SpendingPlanHealthStatus {
    ON_TRACK,
    WATCH,
    OVER,
    NOT_STARTED,
    ENDED
}

data class SpendingPlanStatus(
    val effectivePlan: SpendingPlan,
    val wasRolledOver: Boolean,
    val spentSinceStartMinorUnits: Long,
    val remainingMinorUnits: Long,
    val daysTotal: Int,
    val daysElapsed: Int,
    val daysLeftIncludingToday: Int,
    val spentTodayMinorUnits: Long,
    val spentBeforeTodayMinorUnits: Long,
    val dailyAllowanceTodayMinorUnits: Long,
    val leftForTodayMinorUnits: Long,
    val idealDailyMinorUnits: Long,
    val averageDailySoFarMinorUnits: Long,
    val projectedEndMinorUnits: Long,
    val percentageUsed: Double,
    val status: SpendingPlanHealthStatus
)

data class DailyAllowanceCalcResult(
    val amountMinorUnits: Long,
    val daysLeftIncludingToday: Int,
    val dailyAllowanceMinorUnits: Long,
    val weeklyAllowanceMinorUnits: Long,
    val spentTodayMinorUnits: Long,
    val leftForTodayMinorUnits: Long
)

/**
 * Pure, deterministic calculator for custom-period spending plans and the standalone
 * daily allowance calculator. Uses no Android imports.
 */
object SpendingPlanCalculator {

    fun parseIsoDateOrNull(isoDate: String?): LocalDate? {
        if (isoDate.isNullOrBlank()) return null
        return runCatching {
            LocalDate.parse(MoneyUtils.normalizeDigits(isoDate.trim()))
        }.getOrNull()
    }

    /**
     * Evaluates [plan] against [transactions] in [activeCurrencyCode] as of [today].
     * Returns null if [plan] is null, has non-positive amount, or has invalid/inverted dates.
     */
    fun evaluate(
        plan: SpendingPlan?,
        transactions: List<TransactionEntity>,
        activeCurrencyCode: String,
        today: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): SpendingPlanStatus? {
        if (plan == null || plan.amountMinorUnits <= 0L) return null
        val rawStart = parseIsoDateOrNull(plan.startIsoDate) ?: return null
        val rawEnd = parseIsoDateOrNull(plan.endIsoDate) ?: return null
        if (rawEnd.isBefore(rawStart)) return null

        val spanDays = ChronoUnit.DAYS.between(rawStart, rawEnd) + 1L
        val (effectiveStart, effectiveEnd, wasRolled) = if (plan.autoRenew && today.isAfter(rawEnd)) {
            val daysSinceStart = ChronoUnit.DAYS.between(rawStart, today)
            val cycles = daysSinceStart / spanDays
            val rolledStart = rawStart.plusDays(cycles * spanDays)
            val rolledEnd = rolledStart.plusDays(spanDays - 1L)
            Triple(rolledStart, rolledEnd, true)
        } else {
            Triple(rawStart, rawEnd, false)
        }

        val effectivePlan = if (wasRolled) {
            plan.copy(
                startIsoDate = effectiveStart.toString(),
                endIsoDate = effectiveEnd.toString()
            )
        } else {
            plan
        }

        val daysTotal = spanDays.toInt().coerceAtLeast(1)
        val amount = effectivePlan.amountMinorUnits
        val idealDaily = amount / daysTotal

        val isNotStarted = today.isBefore(effectiveStart)
        val isEnded = today.isAfter(effectiveEnd)

        val currencyTxs = transactions.filter {
            it.currencyCode.equals(activeCurrencyCode, ignoreCase = true)
        }

        if (isNotStarted) {
            return SpendingPlanStatus(
                effectivePlan = effectivePlan,
                wasRolledOver = wasRolled,
                spentSinceStartMinorUnits = 0L,
                remainingMinorUnits = amount,
                daysTotal = daysTotal,
                daysElapsed = 0,
                daysLeftIncludingToday = 0,
                spentTodayMinorUnits = 0L,
                spentBeforeTodayMinorUnits = 0L,
                dailyAllowanceTodayMinorUnits = 0L,
                leftForTodayMinorUnits = 0L,
                idealDailyMinorUnits = idealDaily,
                averageDailySoFarMinorUnits = 0L,
                projectedEndMinorUnits = 0L,
                percentageUsed = 0.0,
                status = SpendingPlanHealthStatus.NOT_STARTED
            )
        }

        val upperBoundDate = if (today.isAfter(effectiveEnd)) effectiveEnd else today

        val txsSinceStart = mutableListOf<TransactionEntity>()
        val txsBeforeToday = mutableListOf<TransactionEntity>()
        val txsToday = mutableListOf<TransactionEntity>()

        for (tx in currencyTxs) {
            val txDate = Instant.ofEpochMilli(tx.transactionDate).atZone(zoneId).toLocalDate()
            if (!txDate.isBefore(effectiveStart) && !txDate.isAfter(upperBoundDate)) {
                txsSinceStart.add(tx)
                if (txDate.isBefore(today)) {
                    txsBeforeToday.add(tx)
                } else if (txDate == today) {
                    txsToday.add(tx)
                }
            }
        }

        val spentSinceStart = FinancialCalculator.calculateTotalExpenses(txsSinceStart)
        val spentBeforeToday = FinancialCalculator.calculateTotalExpenses(txsBeforeToday)
        val spentToday = if (!isEnded) FinancialCalculator.calculateTotalExpenses(txsToday) else 0L
        val remaining = amount - spentSinceStart

        val daysElapsed = if (isEnded) {
            daysTotal
        } else {
            (ChronoUnit.DAYS.between(effectiveStart, today).toInt() + 1).coerceIn(1, daysTotal)
        }

        val daysLeftIncludingToday = if (isEnded) {
            0
        } else {
            (ChronoUnit.DAYS.between(today, effectiveEnd).toInt() + 1).coerceAtLeast(0)
        }

        val dailyAllowanceToday = if (daysLeftIncludingToday > 0) {
            (amount - spentBeforeToday).coerceAtLeast(0L) / daysLeftIncludingToday
        } else {
            0L
        }
        val leftForToday = if (daysLeftIncludingToday > 0) {
            dailyAllowanceToday - spentToday
        } else {
            0L
        }

        val averageDailySoFar = if (daysElapsed > 0) spentSinceStart / daysElapsed else 0L
        val projectedEnd = averageDailySoFar * daysTotal
        val percentageUsed = (spentSinceStart.toDouble() * 100.0) / amount.toDouble()

        val status = when {
            isEnded -> SpendingPlanHealthStatus.ENDED
            remaining < 0L -> SpendingPlanHealthStatus.OVER
            projectedEnd > amount -> SpendingPlanHealthStatus.WATCH
            else -> SpendingPlanHealthStatus.ON_TRACK
        }

        return SpendingPlanStatus(
            effectivePlan = effectivePlan,
            wasRolledOver = wasRolled,
            spentSinceStartMinorUnits = spentSinceStart,
            remainingMinorUnits = remaining,
            daysTotal = daysTotal,
            daysElapsed = daysElapsed,
            daysLeftIncludingToday = daysLeftIncludingToday,
            spentTodayMinorUnits = spentToday,
            spentBeforeTodayMinorUnits = spentBeforeToday,
            dailyAllowanceTodayMinorUnits = dailyAllowanceToday,
            leftForTodayMinorUnits = leftForToday,
            idealDailyMinorUnits = idealDaily,
            averageDailySoFarMinorUnits = averageDailySoFar,
            projectedEndMinorUnits = projectedEnd,
            percentageUsed = percentageUsed,
            status = status
        )
    }

    /**
     * Standalone stateless daily allowance calculator (does not read transactions or persist).
     */
    fun calculateQuickAllowance(
        amountMinorUnits: Long,
        endDate: LocalDate,
        today: LocalDate,
        spentTodayMinorUnits: Long = 0L
    ): DailyAllowanceCalcResult? {
        if (amountMinorUnits <= 0L || endDate.isBefore(today)) return null
        val daysLeft = (ChronoUnit.DAYS.between(today, endDate).toInt() + 1).coerceAtLeast(1)
        val daily = amountMinorUnits / daysLeft
        val weekly = daily * 7L
        val safeSpentToday = spentTodayMinorUnits.coerceAtLeast(0L)
        return DailyAllowanceCalcResult(
            amountMinorUnits = amountMinorUnits,
            daysLeftIncludingToday = daysLeft,
            dailyAllowanceMinorUnits = daily,
            weeklyAllowanceMinorUnits = weekly,
            spentTodayMinorUnits = safeSpentToday,
            leftForTodayMinorUnits = daily - safeSpentToday
        )
    }
}
