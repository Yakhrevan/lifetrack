package com.yakhrevan.lifetrack

import java.time.LocalDate

/** Explainable, offline recommendations, not a trained AI model. No edits to user schedules. */
internal object AdaptiveLearningEngine {
    data class Snapshot(val minutes: Int, val previousMinutes: Int, val activeDays: Int,
        val scheduled: Int, val completed: Int, val dueRevisions: Int, val nextFocus: String,
        val suggestedMinutes: Int, val explanation: String)

    fun analyze(today: LocalDate, logs: List<LogEntry>, tasks: List<TaskItem>, topics: List<Topic>): Snapshot {
        val days = (0L..6L).map { today.minusDays(it) }
        val previous = (7L..13L).map { today.minusDays(it) }
        fun total(dates: List<LocalDate>): Int {
            val keys = dates.map { it.toString() }.toSet()
            return logs.asSequence().filter { it.category.equals("Study", true) && it.date in keys }
                .sumOf { it.amount.toIntOrNull()?.coerceIn(0, 1440) ?: 0 }
        }
        val learning = tasks.filter { !it.isArchived && it.id.startsWith("engineering-learning-v1-") }
        // Exclude today's not-yet-completed occurrences from historical adherence.
        val occurrences = learning.flatMap { task -> days.drop(1).filter {
            TaskReminderSchedule.isScheduledFor(task, it)
        }.map { task to it } }
        val completed = occurrences.count { (t, d) -> TaskReminderSchedule.completedFor(t, d) }
        val revisions = topics.filter { t -> t.status == TopicStatus.NEEDS_REVISION ||
            (t.revisionScheduledDate.isNotBlank() &&
                runCatching { LocalDate.parse(t.revisionScheduledDate) <= today }.getOrDefault(false)) }
        val missed = occurrences.filterNot { (t,d) -> TaskReminderSchedule.completedFor(t,d) }
            .groupingBy { it.first.title }.eachCount().entries.sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).firstOrNull()?.key
        val current = total(days)
        val active = days.count { total(listOf(it)) > 0 }
        val lowAdherence = occurrences.size >= 3 && completed * 2 < occurrences.size
        val focus = revisions.firstOrNull()?.title ?: missed ?: "Next scheduled engineering topic"
        return Snapshot(current, total(previous), active, occurrences.size, completed, revisions.size,
            focus, if (lowAdherence) 20 else 45,
            when {
                lowAdherence -> "Recent adherence is below 50%. Try a shorter focused session; keep existing alarms."
                revisions.isNotEmpty() -> "Review a due topic before starting new material."
                missed != null -> "Revisit the most frequently missed topic."
                else -> "Follow your next planned topic; collect more learning evidence."
            })
    }
}
