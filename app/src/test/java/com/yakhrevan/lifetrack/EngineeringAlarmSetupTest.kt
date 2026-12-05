package com.yakhrevan.lifetrack

import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class EngineeringAlarmSetupTest {
    @Test fun setupEnablesOnlyRequestedPreferences() {
        val old = AppSettings(notificationsEnabled = false, notifyTasks = false, notifyStudy = false,
            notifyWater = false, quietHoursEnabled = true, quietHoursStart = "21:00")
        val updated = EngineeringAlarmSetup.enabledSettings(old, "Alarm")
        assertTrue(updated.notificationsEnabled)
        assertTrue(updated.notifyTasks)
        assertTrue(updated.notifyStudy)
        assertTrue(updated.preciseTaskAlarms)
        assertEquals("Alarm", updated.notificationSound)
        assertFalse(updated.notifyWater)
        assertTrue(updated.quietHoursEnabled)
        assertEquals("21:00", updated.quietHoursStart)
        assertEquals("Chime", EngineeringAlarmSetup.enabledSettings(old, "invalid").notificationSound)
    }

    @Test fun daytimeChannelDoesNotTargetQuietChannel() {
        val settings = AppSettings(notificationSound = "Chime", quietHoursEnabled = true)
        assertEquals("lifetrack_tasks_v2_chime_high", NotificationPolicy.daytimeTaskChannelId(settings))
        assertEquals("lifetrack_tasks_v2_alarm_high", NotificationPolicy.daytimeTaskChannelId(settings.copy(notificationSound = "Alarm")))
        assertEquals("lifetrack_tasks_v2_silent_high", NotificationPolicy.daytimeTaskChannelId(settings.copy(notificationSound = "Silent")))
    }

    @Test fun testAlarmHandlesMidnightAndUsesNormalScheduler() {
        val now = LocalDateTime.of(2026, 12, 7, 23, 59, 45)
        val task = EngineeringAlarmSetup.testTask(now)
        assertEquals("2026-12-08", task.dueDate)
        assertEquals("00:01", task.reminderTime)
        assertTrue(task.reminderEnabled)
        assertEquals(LocalDateTime.of(2026, 12, 8, 0, 1), TaskReminderSchedule.nextOccurrence(task, now))
        assertFalse(TaskReminderSchedule.repeating(task))
    }
}
