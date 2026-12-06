package com.yakhrevan.lifetrack

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import java.math.BigDecimal

/** Pure financial projections; saved records and category preferences are never mutated. */
internal object MoneyCategoryInsights {
    data class Summary(val expense: Double, val income: Double, val netExpense: Double, val invalidCount: Int) {
        val netLabel: String get() = when {
            netExpense > 0.0 -> "Net Expense"
            netExpense < 0.0 -> "Net Surplus"
            else -> "Balanced"
        }
    }

    private fun isMoney(entry: LogEntry) = entry.category == "Expense" || entry.category == "Income"
    private fun name(entry: LogEntry) = entry.moneyCategory.trim().ifBlank { "Other" }
    private fun key(name: String) = name.trim().ifBlank { "Other" }.lowercase(Locale.ROOT)
    private fun month(selected: String, today: LocalDate) =
        runCatching { YearMonth.parse(selected) }.getOrElse { YearMonth.from(today) }

    private fun range(selected: String, period: String, today: LocalDate): Pair<LocalDate, LocalDate>? =
        when (period) {
            "This Week" -> today.minusDays((today.dayOfWeek.value - 1).toLong()) to today
            "This Month" -> month(selected, today).let { it.atDay(1) to it.atEndOfMonth() }
            "Last Month" -> month(selected, today).minusMonths(1).let { it.atDay(1) to it.atEndOfMonth() }
            else -> null
        }

    fun periodEntries(logs: List<LogEntry>, selected: String, period: String, today: LocalDate = LocalDate.now()): List<LogEntry> {
        val dates = range(selected, period, today)
        return logs.filter { entry ->
            isMoney(entry) && (dates == null || runCatching {
                val date = LocalDate.parse(entry.date)
                !date.isBefore(dates.first) && !date.isAfter(dates.second)
            }.getOrDefault(false))
        }
    }

    fun periodLabel(selected: String, period: String, today: LocalDate = LocalDate.now()): String =
        range(selected, period, today)?.let { (start, end) -> "$start – $end" } ?: "All time"

    fun categoryEntries(logs: List<LogEntry>, category: String): List<LogEntry> =
        logs.filter { isMoney(it) && key(name(it)) == key(category) }

    fun summary(logs: List<LogEntry>): Summary {
        var expense = BigDecimal.ZERO
        var income = BigDecimal.ZERO
        var invalid = 0
        logs.filter(::isMoney).forEach { entry ->
            val parsed = MoneyAmounts.parse(entry.amount)
            if (parsed == null) invalid++
            else {
                val value = BigDecimal.valueOf(parsed)
                if (entry.category == "Expense") expense = expense.add(value) else income = income.add(value)
            }
        }
        return Summary(expense.toDouble(), income.toDouble(), expense.subtract(income).toDouble(), invalid)
    }

    fun expenseBreakdown(logs: List<LogEntry>): Map<String, Double> =
        logs.filter { it.category == "Expense" }.groupBy { key(name(it)) }.values
            .associate { entries -> name(entries.first()) to summary(entries).expense }
            .filterValues { it > 0.0 }

    /** Angle clockwise from twelve o'clock, using the same order and denominator as the donut. */
    fun categoryAtAngle(categories: List<Pair<String, Double>>, angle: Double): String? {
        val positive = categories.filter { it.second.isFinite() && it.second > 0.0 }
        val total = positive.sumOf { it.second }
        if (!angle.isFinite() || total <= 0.0 || !total.isFinite()) return null
        val normalized = ((angle % 360.0) + 360.0) % 360.0
        var cumulative = 0.0
        for ((name, value) in positive) {
            cumulative += value / total * 360.0
            if (normalized < cumulative) return name
        }
        return positive.lastOrNull()?.first
    }
}
