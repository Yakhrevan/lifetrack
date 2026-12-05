package com.yakhrevan.lifetrack

import android.content.Context
import java.time.LocalDateTime

/** User-initiated setup: no silent changes to quiet hours or other module preferences. */
internal object EngineeringAlarmSetup {
    const val TEST_TASK_ID = "engineering-learning-alarm-test-v1"

    fun enabledSettings(current: AppSettings, sound: String): AppSettings = current.copy(
        notificationsEnabled = true,
        notifyTasks = true,
        notifyStudy = true,
        preciseTaskAlarms = true,
        notificationSound = sound.takeIf { it in listOf("Chime", "Alarm", "Voice", "System", "Silent") } ?: "Chime"
    )

    fun testTask(now: LocalDateTime): TaskItem {
        val at = now.plusMinutes(2).withSecond(0).withNano(0)
        return TaskItem(
            id = TEST_TASK_ID,
            title = "LifeTrack alarm test",
            description = "One-time diagnostic. Mark done or delete after testing.",
            dueDate = at.toLocalDate().toString(),
            dueTime = at.toLocalTime().toString(),
            reminderTime = at.toLocalTime().toString(),
            reminderEnabled = true,
            notificationMessage = "LifeTrack scheduled alarm test. Check sound, vibration and pop-up.",
            category = "Engineering Learning",
            snoozeMinutes = 5
        )
    }

    fun apply(context: Context, sound: String) {
        val old = UserProfileRepository.getSettings(context)
        val updated = enabledSettings(old, sound)
        UserProfileRepository.saveSettings(context, updated)
        NotificationPolicy.onSettingsChanged(context, old, updated)
        ReminderReconciliationScheduler.requestNow(context)
    }

    fun scheduleTest(context: Context): TaskItem {
        val task = testTask(LocalDateTime.now())
        TaskRepository.saveTask(context, task)
        return task
    }
}
