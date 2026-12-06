package com.yakhrevan.lifetrack

import java.time.LocalDate
import java.time.YearMonth

/** Date scope captured when a chart category is selected, not when its detail recomposes. */
internal data class MoneyDateScope(val ranges: List<Pair<LocalDate, LocalDate>>, val label: String) {
    fun entries(logs: List<LogEntry>): List<LogEntry> = logs.filter { row ->
        MoneyLedger.isMoney(row) && (ranges.isEmpty() || runCatching {
            val date = LocalDate.parse(row.date)
            ranges.any { (start, end) -> !date.isBefore(start) && !date.isAfter(end) }
        }.getOrDefault(false))
    }
    companion object {
        private fun month(selected: String, today: LocalDate) =
            runCatching { YearMonth.parse(selected) }.getOrElse { YearMonth.from(today) }
        private fun scope(vararg ranges: Pair<LocalDate, LocalDate>) =
            MoneyDateScope(ranges.toList(), ranges.joinToString(" / ") { (start, end) -> "$start – $end" })
        fun overview(selected: String, period: String, today: LocalDate = LocalDate.now()): MoneyDateScope =
            when (period) {
                "This Week" -> scope(today.minusDays((today.dayOfWeek.value - 1).toLong()) to today)
                "This Month" -> month(selected, today).let { scope(it.atDay(1) to it.atEndOfMonth()) }
                "Last Month" -> month(selected, today).minusMonths(1).let { scope(it.atDay(1) to it.atEndOfMonth()) }
                else -> MoneyDateScope(emptyList(), "All time")
            }
        fun fullMonth(selected: String, today: LocalDate = LocalDate.now()): MoneyDateScope =
            month(selected, today).let { scope(it.atDay(1) to it.atEndOfMonth()) }
        fun monthComparison(selected: String, today: LocalDate = LocalDate.now()): MoneyDateScope {
            val m = month(selected, today)
            val prev = m.minusMonths(1)
            return scope(m.atDay(1) to m.atEndOfMonth(), prev.atDay(1) to prev.atEndOfMonth())
        }
        fun comparison(selected: String, tab: String, today: LocalDate = LocalDate.now()): MoneyDateScope {
            val m = month(selected, today)
            val monthEnd = m.atEndOfMonth()
            val currentEnd = if (m == YearMonth.from(today)) today else monthEnd
            val anchor = if (m == YearMonth.from(today)) today else if (monthEnd.isAfter(today)) m.atDay(1) else monthEnd
            return when (tab) {
                "Month" -> {
                    val start = m.atDay(1)
                    val prev = m.minusMonths(1)
                    scope(start to currentEnd, prev.atDay(1) to prev.atDay(currentEnd.dayOfMonth.coerceAtMost(prev.lengthOfMonth())))
                }
                "Year" -> {
                    val start = m.atDay(1).withDayOfYear(1)
                    scope(start to currentEnd, start.minusYears(1) to currentEnd.minusYears(1))
                }
                "Custom" -> {
                    val start = anchor.minusDays(29)
                    scope(start to anchor, start.minusDays(30) to start.minusDays(1))
                }
                else -> {
                    val start = anchor.minusDays(6)
                    scope(start to anchor, start.minusDays(7) to start.minusDays(1))
                }
            }
        }
    }
}
