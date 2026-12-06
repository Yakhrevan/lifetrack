package com.yakhrevan.lifetrack

import java.util.Locale

/** A shared category classifies ordinary entries by explicit user preference.
 * Advanced settlement records retain their independent identities and accounting.
 */
internal object SmartCategoryEngine {
    fun key(name: String) = name.trim().lowercase(Locale.ROOT).ifBlank { "other" }
    fun isSharedEntry(row: LogEntry, keys: Set<String>) =
        MoneyLedger.isMoney(row) && row.moneyKind.isBlank() && key(row.moneyCategory) in keys

    data class Balance(val name: String, val paid: Long, val returned: Long, val invalid: Int) {
        val net get() = paid - returned
        val pending get() = net.coerceAtLeast(0L)
        val excess get() = (-net).coerceAtLeast(0L)
    }

    fun balances(logs: List<LogEntry>, keys: Set<String>): List<Balance> =
        logs.distinctBy { it.id }.filter { isSharedEntry(it, keys) }.groupBy { key(it.moneyCategory) }
            .values.map { rows ->
                var paid = 0L
                var returned = 0L
                var invalid = 0
                rows.forEach { row ->
                    val amount = MoneyLedger.cents(row.amount)
                    if (amount == null || amount <= 0) invalid++
                    else if (row.category == "Expense") paid += amount else returned += amount
                }
                Balance(rows.first().moneyCategory.trim(), paid, returned, invalid)
            }.sortedWith(compareByDescending<Balance> { it.pending }.thenBy { key(it.name) })

    /** Positive net spending slices only; excess returns never offset unrelated categories. */
    fun netBreakdown(logs: List<LogEntry>, keys: Set<String>): Map<String, Double> {
        val cash = MoneyLedger.cashEntries(logs)
        val normal = MoneyCategoryInsights.expenseBreakdown(cash.filterNot { isSharedEntry(it, keys) })
        val grouped = linkedMapOf<String, Pair<String, Double>>()
        fun add(name: String, amount: Double) {
            val k = key(name)
            val prior = grouped[k]
            grouped[k] = (prior?.first ?: name) to ((prior?.second ?: 0.0) + amount)
        }
        normal.forEach { (name, amount) -> add(name, amount) }
        balances(cash, keys).forEach { if (it.pending > 0) add(it.name, it.pending / 100.0) }
        return grouped.values.toMap()
    }

    fun label(row: LogEntry, keys: Set<String>) =
        if (isSharedEntry(row, keys)) {
            if (row.category == "Income") "Return received" else "Paid for someone"
        } else MoneyLedger.label(row)
}
