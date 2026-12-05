package com.yakhrevan.lifetrack

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class AdaptiveLearningEngineTest {
    @Test fun calculatesWeeklyTotalsAndPrioritizesRevision() {
        val today = LocalDate.of(2026, 12, 7)
        val logs = listOf(LogEntry("Study", "CV", "45", today.toString(), ""),
            LogEntry("Study", "AI", "20", today.minusDays(7).toString(), ""),
            LogEntry("Water", "Water", "500", today.toString(), ""))
        val topic = Topic(subjectId = "cv", title = "Camera calibration", status = TopicStatus.NEEDS_REVISION)
        val result = AdaptiveLearningEngine.analyze(today, logs, emptyList(), listOf(topic))
        assertEquals(45, result.minutes)
        assertEquals(20, result.previousMinutes)
        assertEquals(1, result.activeDays)
        assertEquals(1, result.dueRevisions)
        assertEquals("Camera calibration", result.nextFocus)
    }
    @Test fun missedSessionsReduceWorkloadWithoutChangingTasks() {
        val today = LocalDate.of(2026, 12, 7)
        val task = TaskItem(id = "engineering-learning-v1-research", title = "Research",
            dueDate = today.minusDays(8).toString(), repeatType = "Daily",
            completedDates = setOf(today.minusDays(1).toString()))
        val result = AdaptiveLearningEngine.analyze(today, emptyList(), listOf(task), emptyList())
        assertEquals(6, result.scheduled)
        assertEquals(1, result.completed)
        assertEquals(20, result.suggestedMinutes)
        assertEquals("Research", result.nextFocus)
    }
}
