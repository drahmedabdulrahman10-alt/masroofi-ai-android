package com.example

import com.example.data.local.DebtEntryEntity
import com.example.data.local.DebtKind
import com.example.data.local.DefaultCategories
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.domain.FinancialCalculator
import com.example.domain.SpendingPlan
import com.example.domain.SpendingPlanCalculator
import com.example.domain.SpendingPlanHealthStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SpendingPlanCalculatorTest {

    private val zone: ZoneId = ZoneId.of("Africa/Cairo")

    private fun tx(
        id: String,
        isoDate: String,
        amountMinor: Long,
        type: TransactionType = TransactionType.EXPENSE,
        currency: String = "EGP",
        isRefundOffset: Boolean = false
    ): TransactionEntity {
        val epoch = LocalDate.parse(isoDate).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        return TransactionEntity(
            id = id,
            description = "tx_$id",
            amountMinorUnits = amountMinor,
            currencyCode = currency,
            type = type,
            categoryId = DefaultCategories.CAT_FOOD,
            transactionDate = epoch,
            isRefundOffset = isRefundOffset
        )
    }

    @Test
    fun `excludes expenses before start and includes start and end days`() {
        val plan = SpendingPlan(
            amountMinorUnits = 500_000L, // 5,000 EGP
            startIsoDate = "2026-11-15",
            endIsoDate = "2026-11-24" // 10 days inclusive
        )
        val txs = listOf(
            tx("before1", "2026-11-01", 100_000L), // Must be ignored
            tx("before2", "2026-11-14", 50_000L),  // Day before start: ignored
            tx("onStart", "2026-11-15", 20_000L),  // Start day: included
            tx("middle", "2026-11-20", 30_000L),   // Middle: included
            tx("onEnd", "2026-11-24", 40_000L),    // End day: included
            tx("afterEnd", "2026-11-25", 90_000L)  // After end: ignored
        )

        val statusOnEnd = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = txs,
            activeCurrencyCode = "EGP",
            today = LocalDate.of(2026, 11, 24),
            zoneId = zone
        )!!

        assertEquals(90_000L, statusOnEnd.spentSinceStartMinorUnits)
        assertEquals(410_000L, statusOnEnd.remainingMinorUnits)
        assertEquals(10, statusOnEnd.daysTotal)
        assertEquals(10, statusOnEnd.daysElapsed)
        assertEquals(1, statusOnEnd.daysLeftIncludingToday)
        assertEquals(40_000L, statusOnEnd.spentTodayMinorUnits)
        assertEquals(50_000L, statusOnEnd.spentBeforeTodayMinorUnits)
    }

    @Test
    fun `dailyAllowanceToday stays stable as user spends within the same day`() {
        val plan = SpendingPlan(
            amountMinorUnits = 300_000L, // 3,000 EGP
            startIsoDate = "2026-11-15",
            endIsoDate = "2026-11-24" // 10 days
        )
        val today = LocalDate.of(2026, 11, 17) // day 3, 8 days left incl. today (17..24)

        val yesterdayTx = tx("y1", "2026-11-16", 60_000L) // spentBeforeToday = 600 EGP
        // Available at start of today = 3,000 - 600 = 2,400 EGP across 8 days = 300 EGP/day

        val morningStatus = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = listOf(yesterdayTx),
            activeCurrencyCode = "EGP",
            today = today,
            zoneId = zone
        )!!
        assertEquals(30_000L, morningStatus.dailyAllowanceTodayMinorUnits)
        assertEquals(30_000L, morningStatus.leftForTodayMinorUnits)

        // Spend 120 EGP today -> dailyAllowanceToday MUST stay 300 EGP, leftForToday becomes 180 EGP
        val afternoonStatus = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = listOf(yesterdayTx, tx("t1", "2026-11-17", 12_000L)),
            activeCurrencyCode = "EGP",
            today = today,
            zoneId = zone
        )!!
        assertEquals(30_000L, afternoonStatus.dailyAllowanceTodayMinorUnits)
        assertEquals(18_000L, afternoonStatus.leftForTodayMinorUnits)

        // Spend another 250 EGP today (total today 370 EGP > 300 EGP) -> leftForToday is -70 EGP
        val eveningStatus = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = listOf(
                yesterdayTx,
                tx("t1", "2026-11-17", 12_000L),
                tx("t2", "2026-11-17", 25_000L)
            ),
            activeCurrencyCode = "EGP",
            today = today,
            zoneId = zone
        )!!
        assertEquals(30_000L, eveningStatus.dailyAllowanceTodayMinorUnits)
        assertEquals(-7_000L, eveningStatus.leftForTodayMinorUnits)
    }

    @Test
    fun `last day of plan gives allowance equal to remaining rather than zero`() {
        val plan = SpendingPlan(
            amountMinorUnits = 100_000L, // 1,000 EGP
            startIsoDate = "2026-11-01",
            endIsoDate = "2026-11-10"
        )
        val txs = listOf(
            tx("1", "2026-11-05", 75_000L) // 750 EGP spent before today -> 250 EGP remaining
        )

        val lastDayStatus = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = txs,
            activeCurrencyCode = "EGP",
            today = LocalDate.of(2026, 11, 10),
            zoneId = zone
        )!!

        assertEquals(1, lastDayStatus.daysLeftIncludingToday)
        assertEquals(25_000L, lastDayStatus.remainingMinorUnits)
        assertEquals(25_000L, lastDayStatus.dailyAllowanceTodayMinorUnits)
        assertEquals(25_000L, lastDayStatus.leftForTodayMinorUnits)
    }

    @Test
    fun `handles NOT_STARTED and ENDED statuses accurately`() {
        val plan = SpendingPlan(
            amountMinorUnits = 200_000L,
            startIsoDate = "2026-11-15",
            endIsoDate = "2026-11-20",
            autoRenew = false
        )
        val txs = listOf(tx("1", "2026-11-16", 50_000L))

        val notStarted = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = txs,
            activeCurrencyCode = "EGP",
            today = LocalDate.of(2026, 11, 14),
            zoneId = zone
        )!!
        assertEquals(SpendingPlanHealthStatus.NOT_STARTED, notStarted.status)
        assertEquals(0L, notStarted.spentSinceStartMinorUnits)
        assertEquals(200_000L, notStarted.remainingMinorUnits)
        assertEquals(0, notStarted.daysElapsed)
        assertFalse(notStarted.wasRolledOver)

        val ended = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = txs,
            activeCurrencyCode = "EGP",
            today = LocalDate.of(2026, 11, 22),
            zoneId = zone
        )!!
        assertEquals(SpendingPlanHealthStatus.ENDED, ended.status)
        assertEquals(50_000L, ended.spentSinceStartMinorUnits)
        assertEquals(150_000L, ended.remainingMinorUnits)
        assertEquals(0, ended.daysLeftIncludingToday)
        assertFalse(ended.wasRolledOver)
    }

    @Test
    fun `autoRenew rolls forward by whole cycles until today is inside and ignores old cycle expenses`() {
        val plan = SpendingPlan(
            amountMinorUnits = 300_000L,
            startIsoDate = "2026-10-15",
            endIsoDate = "2026-11-13", // 30 days
            autoRenew = true,
            createdAt = 1700000000000L
        )
        val txs = listOf(
            tx("cycle1", "2026-10-20", 250_000L), // cycle 1: Oct 15..Nov 13
            tx("cycle2", "2026-11-20", 80_000L),  // cycle 2: Nov 14..Dec 13
            tx("cycle3", "2026-12-15", 15_000L)   // cycle 3: Dec 14..Jan 12
        )

        // Two cycles past initial end: today = 2026-12-16 -> effective = 2026-12-14..2027-01-12
        val status = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = txs,
            activeCurrencyCode = "EGP",
            today = LocalDate.of(2026, 12, 16),
            zoneId = zone
        )!!

        assertTrue(status.wasRolledOver)
        assertEquals("2026-12-14", status.effectivePlan.startIsoDate)
        assertEquals("2027-01-12", status.effectivePlan.endIsoDate)
        assertEquals(30, status.daysTotal)
        assertEquals(15_000L, status.spentSinceStartMinorUnits)
        assertEquals(285_000L, status.remainingMinorUnits)
        assertEquals(SpendingPlanHealthStatus.ON_TRACK, status.status)
    }

    @Test
    fun `filters by active currency and handles refund offsets without counting income or debts`() {
        val plan = SpendingPlan(
            amountMinorUnits = 100_000L,
            startIsoDate = "2026-11-01",
            endIsoDate = "2026-11-10"
        )
        val txs = listOf(
            tx("egpExp", "2026-11-02", 40_000L, TransactionType.EXPENSE, "EGP"),
            tx("usdExp", "2026-11-02", 99_000L, TransactionType.EXPENSE, "USD"),
            tx("income", "2026-11-03", 500_000L, TransactionType.INCOME, "EGP"),
            tx("refund", "2026-11-03", 10_000L, TransactionType.INCOME, "EGP", isRefundOffset = true)
        )
        // Debt entries are separate entities and never passed to SpendingPlanCalculator,
        // and even in FinancialCalculator they do not affect spending totals.
        val debtEntry = DebtEntryEntity(
            id = "d1",
            personId = "p1",
            kind = DebtKind.LENT,
            amountMinorUnits = 200_000L,
            currencyCode = "EGP",
            entryDate = LocalDate.of(2026, 11, 2).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        )
        assertEquals(-200_000L, FinancialCalculator.debtEntryCashDelta(debtEntry))

        val status = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = txs,
            activeCurrencyCode = "EGP",
            today = LocalDate.of(2026, 11, 5),
            zoneId = zone
        )!!

        // 400 EGP expense - 100 EGP refund offset = 300 EGP; USD expense & regular income ignored
        assertEquals(30_000L, status.spentSinceStartMinorUnits)
        assertEquals(70_000L, status.remainingMinorUnits)
    }

    @Test
    fun `detects WATCH and OVER with negative remaining`() {
        val plan = SpendingPlan(
            amountMinorUnits = 100_000L, // 1,000 EGP over 10 days -> ideal 100/day
            startIsoDate = "2026-11-01",
            endIsoDate = "2026-11-10"
        )

        // Day 2: spent 400 EGP -> avg 200/day -> projected 2,000 > 1,000 -> WATCH
        val watchStatus = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = listOf(tx("1", "2026-11-01", 40_000L)),
            activeCurrencyCode = "EGP",
            today = LocalDate.of(2026, 11, 2),
            zoneId = zone
        )!!
        assertEquals(SpendingPlanHealthStatus.WATCH, watchStatus.status)
        assertEquals(20_000L, watchStatus.averageDailySoFarMinorUnits)
        assertEquals(200_000L, watchStatus.projectedEndMinorUnits)
        assertEquals(60_000L, watchStatus.remainingMinorUnits)

        // Spent 1,250 EGP -> remaining = -250 EGP -> OVER, dailyAllowanceToday = 0
        val overStatus = SpendingPlanCalculator.evaluate(
            plan = plan,
            transactions = listOf(tx("1", "2026-11-01", 125_000L)),
            activeCurrencyCode = "EGP",
            today = LocalDate.of(2026, 11, 2),
            zoneId = zone
        )!!
        assertEquals(SpendingPlanHealthStatus.OVER, overStatus.status)
        assertEquals(-25_000L, overStatus.remainingMinorUnits)
        assertEquals(0L, overStatus.dailyAllowanceTodayMinorUnits)
    }

    @Test
    fun `standalone calculator computes days left, daily, weekly, and left for today`() {
        val today = LocalDate.of(2026, 11, 15)
        val end = LocalDate.of(2026, 11, 24) // 10 days incl. today

        val res = SpendingPlanCalculator.calculateQuickAllowance(
            amountMinorUnits = 300_000L,
            endDate = end,
            today = today,
            spentTodayMinorUnits = 12_000L
        )
        assertNotNull(res)
        assertEquals(10, res!!.daysLeftIncludingToday)
        assertEquals(30_000L, res.dailyAllowanceMinorUnits)
        assertEquals(210_000L, res.weeklyAllowanceMinorUnits)
        assertEquals(18_000L, res.leftForTodayMinorUnits)

        assertNull(
            SpendingPlanCalculator.calculateQuickAllowance(
                amountMinorUnits = 300_000L,
                endDate = LocalDate.of(2026, 11, 14),
                today = today
            )
        )
    }

    @Test
    fun `returns null for invalid or inverted plan`() {
        assertNull(
            SpendingPlanCalculator.evaluate(
                plan = SpendingPlan(100_000L, "2026-11-20", "2026-11-10"),
                transactions = emptyList(),
                activeCurrencyCode = "EGP",
                today = LocalDate.of(2026, 11, 15),
                zoneId = zone
            )
        )
        assertNull(
            SpendingPlanCalculator.evaluate(
                plan = SpendingPlan(0L, "2026-11-10", "2026-11-20"),
                transactions = emptyList(),
                activeCurrencyCode = "EGP",
                today = LocalDate.of(2026, 11, 15),
                zoneId = zone
            )
        )
    }
}
