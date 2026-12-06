package com.yakhrevan.lifetrack

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class MoneyCategoryInsightsTest {
    private fun entry(type: String, amount: String, category: String = "Shared account", date: String = "2026-12-06") =
        LogEntry(type, category, amount, date, "", moneyCategory = category)

    @Test fun sharedIncomeExpenseCategoryUsesNetNotGrossSum() {
        val rows = listOf(entry("Expense", "75"), entry("Expense", "150"), entry("Expense", "158"), entry("Expense", "105"),
            entry("Income", "310"), entry("Expense", "999", "Unrelated"), entry("Task", "20"))
        val selected = MoneyCategoryInsights.categoryEntries(rows, "Shared account")
        val sum = MoneyCategoryInsights.summary(selected)
        assertEquals(5, selected.size)
        assertEquals(488.0, sum.expense, 0.0)
        assertEquals(310.0, sum.income, 0.0)
        assertEquals(178.0, sum.netExpense, 0.0)
        assertEquals("Net Expense", sum.netLabel)
    }

    @Test fun supportsSurplusBalancedExpenseOnlyIncomeOnlyAndEmpty() {
        fun summary(vararg rows: LogEntry) = MoneyCategoryInsights.summary(rows.toList())
        assertEquals("Net Surplus", summary(entry("Income", "500"), entry("Expense", "200")).netLabel)
        assertEquals(-300.0, summary(entry("Income", "500"), entry("Expense", "200")).netExpense, 0.0)
        assertEquals("Balanced", summary(entry("Income", "500"), entry("Expense", "500")).netLabel)
        assertEquals(500.0, summary(entry("Expense", "500")).netExpense, 0.0)
        assertEquals(-500.0, summary(entry("Income", "500")).netExpense, 0.0)
        assertEquals(0.0, summary().netExpense, 0.0)
    }

    @Test fun periodScopeAndCaseInsensitiveCategoryAgreeWithChart() {
        val today = LocalDate.of(2026, 12, 6)
        val rows = listOf(entry("Expense", "100", "Shared account"), entry("Expense", "20", " shared ACCOUNT "),
            entry("Income", "30"), entry("Income", "1000", date = "2026-11-30"), entry("Expense", "90", date = "2026-10-20"),
            entry("Expense", "5", ""), entry("Task", "50"))
        val current = MoneyCategoryInsights.periodEntries(rows, "2026-12", "This Month", today)
        assertEquals(mapOf("Shared account" to 120.0, "Other" to 5.0), MoneyCategoryInsights.expenseBreakdown(current))
        assertEquals(90.0, MoneyCategoryInsights.summary(MoneyCategoryInsights.categoryEntries(current, "Shared account")).netExpense, 0.0)
        assertEquals(1, MoneyCategoryInsights.periodEntries(rows, "2026-12", "Last Month", today).size)
        // Monday 30 November through Sunday 6 December crosses a month boundary.
        val week = MoneyCategoryInsights.periodEntries(rows, "2026-12", "This Week", today)
        assertEquals(5, week.size)
        assertTrue(week.any { it.date == "2026-11-30" && it.amount == "1000" })
        assertFalse(week.any { it.date == "2026-10-20" })
        assertEquals("2026-11-30 – 2026-12-06", MoneyCategoryInsights.periodLabel("2026-12", "This Week", today))
        assertEquals(6, MoneyCategoryInsights.periodEntries(rows, "2026-12", "Overall", today).size)
        assertEquals("All time", MoneyCategoryInsights.periodLabel("2026-12", "Overall", today))
    }

    @Test fun amountsKeepDecimalsExcludeInvalidAndRecomputeAfterEdits() {
        val rows = listOf(entry("Expense", "0.1"), entry("Expense", "0.2"), entry("Income", "0.3"), entry("Expense", "NaN"))
        val sum = MoneyCategoryInsights.summary(rows)
        assertEquals(0.0, sum.netExpense, 0.0)
        assertEquals(1, sum.invalidCount)
        assertEquals(0.2, MoneyCategoryInsights.summary(listOf(entry("Expense", "0.2"))).netExpense, 0.0)
        assertEquals(-0.1, MoneyCategoryInsights.summary(rows.drop(1)).netExpense, 0.0)
    }

    @Test fun donutIncludesAllCategoriesAndUsesExactSweeps() {
        val categories = (1..9).map { "Category $it" to 10.0 } + ("Tiny" to 0.1)
        val total = categories.sumOf { it.second }
        assertEquals("Category 1", MoneyCategoryInsights.categoryAtAngle(categories, 0.0))
        assertEquals("Category 9", MoneyCategoryInsights.categoryAtAngle(categories, 8.5 * 10 / total * 360))
        assertEquals("Tiny", MoneyCategoryInsights.categoryAtAngle(categories, 359.9))
        assertNull(MoneyCategoryInsights.categoryAtAngle(emptyList(), 90.0))
    }
}
