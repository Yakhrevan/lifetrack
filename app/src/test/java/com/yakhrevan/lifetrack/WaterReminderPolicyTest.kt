package com.yakhrevan.lifetrack

import org.junit.Assert.*
import org.junit.Test

class WaterReminderPolicyTest {
    @Test fun handlesOvernightAndEqualHours() {
        assertTrue(WaterReminderPolicy.activeHour(23, 22, 6, true))
        assertTrue(WaterReminderPolicy.activeHour(5, 22, 6, true))
        assertFalse(WaterReminderPolicy.activeHour(6, 22, 6, true))
        assertFalse(WaterReminderPolicy.activeHour(12, 22, 6, true))
        assertTrue(WaterReminderPolicy.activeHour(12, 8, 8, true))
        assertTrue(WaterReminderPolicy.activeHour(2, 8, 22, false))
    }
    @Test fun respectsGoalDisabledSnoozeAndDuplicateWindow() {
        val now = 1_000_000L
        val s = WaterSettings(remindersEnabled = true, dailyGoalMl = 2000)
        assertTrue(WaterReminderPolicy.shouldNotify(s, 12, now, 1000, 0))
        assertFalse(WaterReminderPolicy.shouldNotify(s, 12, now, 2000, 0))
        assertFalse(WaterReminderPolicy.shouldNotify(s.copy(remindersEnabled = false), 12, now, 0, 0))
        assertFalse(WaterReminderPolicy.shouldNotify(s.copy(snoozeUntilMs = now + 1), 12, now, 0, 0))
        assertFalse(WaterReminderPolicy.shouldNotify(s, 12, now, 0, now - 59_000))
        assertTrue(WaterReminderPolicy.shouldNotify(s, 12, now, 0, now - 60_000))
    }
}
