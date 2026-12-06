package com.yakhrevan.lifetrack

/** Screen state projection kept independent of Compose and persistence. */
internal data class MoneyCategoryDetailState(
    val entries: List<LogEntry>,
    val summary: MoneyCategoryInsights.Summary,
    val actualExpense: Double
) {
    fun visible(filter: String): List<LogEntry> =
        if (filter == "All") entries else entries.filter { it.category == filter }
}

internal object MoneyCategoryDetailPresenter {
    fun project(logs: List<LogEntry>, personalLogs: List<LogEntry>, category: String): MoneyCategoryDetailState {
        val entries = MoneyCategoryInsights.categoryEntries(logs, category).sortedByDescending { it.date }
        return MoneyCategoryDetailState(entries, MoneyCategoryInsights.summary(entries),
            MoneyCategoryInsights.summary(MoneyCategoryInsights.categoryEntries(personalLogs, category)).expense)
    }
}
