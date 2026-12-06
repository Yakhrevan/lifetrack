package com.yakhrevan.lifetrack

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SmartCategoryEngineTest {
    private val keys = setOf("shared account")
    private fun row(type: String, amount: String, category: String = "Shared account", date: String = "2026-12-06", kind: String = "") =
        LogEntry(type, "Test", amount, date, "", moneyCategory = category, moneyKind = kind)

    @Test fun partialAndFullReturnsPreserveRawRecordsAndPersonalTotals() {
        val rows = listOf("75", "150", "158", "105").map { row("Expense", it) } +
            listOf(row("Income", "310"), row("Expense", "800", "Food"), row("Income", "25000", "Salary"))
        val summary = SmartCategoryEngine.balances(rows, keys).single()
        assertEquals(48800L, summary.paid)
        assertEquals(31000L, summary.returned)
        assertEquals(17800L, summary.pending)
        assertEquals(mapOf("Food" to 800.0, "Shared account" to 178.0), SmartCategoryEngine.netBreakdown(rows, keys))
        val personal = MoneyLedger.personalEntries(rows, keys)
        assertEquals(800.0, MoneyCategoryInsights.summary(personal).expense, 0.0)
        assertEquals(25000.0, MoneyCategoryInsights.summary(personal).income, 0.0)
        assertEquals(25310.0, MoneyCategoryInsights.summary(MoneyLedger.cashEntries(rows)).income, 0.0)
        val settled = rows + row("Income", "178")
        assertEquals(0L, SmartCategoryEngine.balances(settled, keys).single().pending)
        assertEquals(mapOf("Food" to 800.0), SmartCategoryEngine.netBreakdown(settled, keys))
        assertEquals(rows, EntryCodec.decode(EntryCodec.encode(rows)).entries)
    }

    @Test fun crossMonthExcessAndIndependentCategories() {
        val rows = listOf(row("Expense", "500", date = "2026-11-30"), row("Income", "600"),
            row("Expense", "200", "Second person"), row("Expense", "100", "Food"))
        val both = keys + "second person"
        val summaries = SmartCategoryEngine.balances(rows, both)
        assertEquals(20000L, summaries.sumOf { it.pending })
        assertEquals(10000L, summaries.single { it.name == "Shared account" }.excess)
        val current = MoneyCategoryInsights.periodEntries(rows, "2026-12", "This Month", LocalDate.of(2026, 12, 6))
        assertEquals(mapOf("Food" to 100.0, "Second person" to 200.0), SmartCategoryEngine.netBreakdown(current, both))
    }

    @Test fun normalCategoriesUnchangedAndAdvancedSettlementsNotCountedTwice() {
        val ordinary = row("Expense", "50", " shared ACCOUNT ")
        val advanced = row("Expense", "100", kind = MoneyLedger.PAID).copy(moneyPerson = "Example")
        val income = row("Income", "20")
        val rows = listOf(ordinary, advanced, income)
        assertEquals(3000L, SmartCategoryEngine.balances(rows, keys).single().pending)
        assertEquals(10000L, MoneyLedger.snapshot(rows).receivable)
        assertTrue(MoneyLedger.personalEntries(rows, keys).isEmpty())
        assertEquals(2, MoneyLedger.personalEntries(rows).size)
        assertTrue(SmartCategoryEngine.balances(rows, emptySet()).isEmpty())
        assertEquals(150.0, SmartCategoryEngine.netBreakdown(rows, emptySet()).values.sum(), 0.0)
    }

    @Test fun editsDeletesInvalidAmountsAndDuplicateIdsRecompute() {
        val expense = row("Expense", "100")
        val income = row("Income", "40")
        assertEquals(6000L, SmartCategoryEngine.balances(listOf(expense, income, income), keys).single().pending)
        assertEquals(2000L, SmartCategoryEngine.balances(listOf(expense.copy(amount = "60"), income), keys).single().pending)
        assertEquals(10000L, SmartCategoryEngine.balances(listOf(expense), keys).single().pending)
        val invalid = SmartCategoryEngine.balances(listOf(expense, row("Income", "NaN")), keys).single()
        assertEquals(1, invalid.invalid)
        assertEquals(10000L, invalid.pending)
    }
}
