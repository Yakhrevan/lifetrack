package com.yakhrevan.lifetrack

import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class EngineeringLearningPlanTest {
    @Test fun planHasEightDistinctFutureRecurringTasks() {
        val now = LocalDateTime.of(2026, 12, 7, 8, 0)
        val tasks = EngineeringLearningPlan.tasks(now)
        assertEquals(8, tasks.size)
        assertEquals(8, tasks.map { it.id }.distinct().size)
        assertEquals(7, tasks.count { it.repeatType == "Weekly" })
        assertEquals(1, tasks.count { it.repeatType == "Daily" })
        tasks.forEach {
            assertTrue(it.reminderEnabled)
            assertNotNull(TaskReminderSchedule.nextOccurrence(it, now))
            assertTrue(LocalDateTime.parse(it.dueDate + "T" + it.reminderTime).isAfter(now))
        }
        assertEquals("2026-12-14", tasks.first().dueDate)
        assertEquals("2026-12-07", tasks.last().dueDate)
    }

    @Test fun importPreservesExistingAndArchivedTasks() {
        val now = LocalDateTime.of(2026, 12, 7, 8, 0)
        val tasks = EngineeringLearningPlan.tasks(now)
        val existing = listOf(tasks.first().copy(title = "Edited"), tasks.last().copy(isArchived = true))
        val missing = EngineeringLearningPlan.missingTasks(existing, now)
        assertEquals(6, missing.size)
        assertFalse(missing.any { it.id in existing.map { item -> item.id } })
        assertTrue(EngineeringLearningPlan.missingTasks(tasks, now).isEmpty())
    }
}
