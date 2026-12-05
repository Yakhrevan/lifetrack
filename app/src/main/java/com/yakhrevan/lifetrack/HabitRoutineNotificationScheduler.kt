package com.yakhrevan.lifetrack

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.concurrent.TimeUnit

// ==========================================
// 1. WORKER FOR HABIT & ROUTINE REMINDERS
// ==========================================

class HabitRoutineReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        var title = inputData.getString(KEY_TITLE) ?: "LifeTrack Reminder"
        var message = inputData.getString(KEY_MESSAGE) ?: "Time for your scheduled habit or routine."
        val itemId = inputData.getString(KEY_ITEM_ID) ?: return Result.failure()
        val type = inputData.getString(KEY_TYPE) ?: "habit" // "habit" or "routine"
        val reminderId = inputData.getString(KEY_REMINDER_ID).orEmpty()
        val expectedTime = inputData.getString(KEY_EXPECTED_TIME)
        val notificationId = inputData.getInt(KEY_NOTIFICATION_ID, "${type}_${itemId}_${reminderId}".hashCode())
        val today = LocalDate.now()
        // Re-check the live schedule at delivery time; stale work must never notify on an off-day.
        if (type == "habit") {
            val habit = HabitRoutineRepository.getHabitById(applicationContext, itemId)
                ?: return Result.success()
            val currentReminder = habit.reminders.firstOrNull { it.id == reminderId && it.enabled }
                ?: return Result.success()
            if (habit.isPaused || habit.isArchived ||
                (expectedTime != null && currentReminder.time != expectedTime) ||
                !HabitRoutineRepository.isHabitScheduled(habit, today) ||
                (currentReminder.weekdays.isNotEmpty() && today.dayOfWeek.value !in currentReminder.weekdays) ||
                HabitRoutineRepository.getCompletion(applicationContext, itemId, today.toString())?.status == "completed"
            ) return Result.success()
            title = "Habit: ${habit.name}"
            message = currentReminder.notificationMessage.ifBlank { "Time to complete: ${habit.name}" }
        } else if (type == "routine") {
            val routine = HabitRoutineRepository.getRoutineById(applicationContext, itemId)
                ?: return Result.success()
            if (routine.isPaused || routine.isArchived || !routine.reminderEnabled ||
                (expectedTime != null && routine.reminderTime != expectedTime) ||
                !HabitRoutineRepository.isRoutineScheduled(routine, today) ||
                HabitRoutineRepository.getSessionsForDate(applicationContext, today.toString())
                    .any { it.routineId == routine.id && it.isCompleted }
            ) return Result.success()
            title = "Routine: ${routine.name}"
            message = "Ready to start your ${routine.name}?"
        }

        val module = if (type == "routine") NotificationPolicy.Module.ROUTINES else NotificationPolicy.Module.HABITS
        if (!NotificationPolicy.canNotify(applicationContext, module)) return Result.success()
        // Check notification permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Tap opens MainActivity
        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("navigate_to", if (type == "routine") "Routines" else "Habits")
            putExtra("item_id", itemId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val donePendingIntent = if (type == "routine") {
            LifeTrackNotificationReceiver.createRoutineDonePendingIntent(
                applicationContext, itemId, notificationId, notificationId + 1
            )
        } else {
            LifeTrackNotificationReceiver.createHabitDonePendingIntent(
                applicationContext, itemId, notificationId, notificationId + 1
            )
        }
        val snoozePendingIntent = LifeTrackNotificationReceiver.createReminderSnoozePendingIntent(
            applicationContext, itemId, type, title, message, notificationId, notificationId + 2, reminderId
        )

        val snoozeMinutes = NotificationPolicy.snoozeMinutes(applicationContext)
        val notification = NotificationPolicy.builder(applicationContext, module, if (type == "routine") "Routine reminders" else "Habit reminders", NotificationManager.IMPORTANCE_HIGH)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.checkbox_on_background, "Mark Done", donePendingIntent)
            .addAction(android.R.drawable.ic_lock_idle_alarm, "Snooze ${snoozeMinutes}m", snoozePendingIntent)
            .build()

        NotificationPolicy.post(applicationContext, module, notificationId, notification)
        NotificationHistoryRepository.record(applicationContext,
            if (type == "habit") "Habits" else "Routines", itemId, title, "DELIVERED")

        return Result.success()
    }

    companion object {
        const val KEY_ITEM_ID = "item_id"
        const val KEY_TITLE = "title"
        const val KEY_MESSAGE = "message"
        const val KEY_TYPE = "type"
        const val KEY_REMINDER_WEEKDAYS = "reminder_weekdays"
        const val KEY_REMINDER_ID = "reminder_id"
        const val KEY_EXPECTED_TIME = "expected_time"
        const val KEY_NOTIFICATION_ID = "notification_id"
    }
}

// ==========================================
// 2. SCHEDULER ENGINE
// ==========================================

object HabitRoutineNotificationScheduler {

    fun reconcileHabitReminders(context: Context, habit: Habit) {
        cancelHabitReminders(context, habit, cancelSnoozes = habit.isPaused || habit.isArchived)

        if (habit.isPaused || habit.isArchived) return

        val enabledReminders = habit.reminders.filter { it.enabled }
        enabledReminders.forEach { reminder -> scheduleHabitReminder(context, habit, reminder) }
        context.getSharedPreferences("lifetrack_reminder_schedule_ids", Context.MODE_PRIVATE)
            .edit().putStringSet("habit_${habit.id}", enabledReminders.map { it.id }.toSet()).apply()
    }

    private fun scheduleHabitReminder(
        context: Context,
        habit: Habit,
        reminder: HabitReminder
    ) {
        val parsedTime = runCatching { LocalTime.parse(reminder.time) }.getOrNull() ?: return
        val now = LocalDateTime.now()
        val nextDate = (0L..366L).asSequence()
            .map { now.toLocalDate().plusDays(it) }
            .firstOrNull { date ->
                HabitRoutineRepository.isHabitScheduled(habit, date) &&
                    (reminder.weekdays.isEmpty() || date.dayOfWeek.value in reminder.weekdays) &&
                    (date != now.toLocalDate() || parsedTime.isAfter(now.toLocalTime()))
            } ?: return
        val nextTime = nextDate.atTime(parsedTime)
        val delayMillis = ChronoUnit.MILLIS.between(now, nextTime).coerceAtLeast(1000L)
        val workTag = "habit_reminder_${habit.id}_${reminder.id}"
        val data = Data.Builder()
            .putString(HabitRoutineReminderWorker.KEY_ITEM_ID, habit.id)
            .putString(HabitRoutineReminderWorker.KEY_TITLE, "Habit: ${habit.name}")
            .putString(
                HabitRoutineReminderWorker.KEY_MESSAGE,
                if (reminder.notificationMessage.isNotBlank()) reminder.notificationMessage else "Time to complete: ${habit.name}"
            )
            .putString(HabitRoutineReminderWorker.KEY_TYPE, "habit")
            .putString(HabitRoutineReminderWorker.KEY_REMINDER_WEEKDAYS, reminder.weekdays.sorted().joinToString(","))
            .putString(HabitRoutineReminderWorker.KEY_REMINDER_ID, reminder.id)
            .putString(HabitRoutineReminderWorker.KEY_EXPECTED_TIME, reminder.time)
            .build()
        val request = PeriodicWorkRequestBuilder<HabitRoutineReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            workTag,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelHabitReminders(context: Context, habit: Habit, cancelSnoozes: Boolean = true) {
        val workManager = WorkManager.getInstance(context)
        val prefs = context.getSharedPreferences("lifetrack_reminder_schedule_ids", Context.MODE_PRIVATE)
        val scheduledIds = prefs.getStringSet("habit_${habit.id}", emptySet()).orEmpty().toSet()
        scheduledIds.forEach {
            workManager.cancelUniqueWork("habit_reminder_${habit.id}_$it")
            if (cancelSnoozes) workManager.cancelUniqueWork("snooze_habit_${habit.id}_$it")
        }
        prefs.edit().remove("habit_${habit.id}").apply()
        // Cancel names used by older releases during the migration to stable reminder IDs.
        for (i in 0..10) workManager.cancelUniqueWork("habit_reminder_${habit.id}_$i")
    }

    fun reconcileRoutineReminders(context: Context, routine: Routine) {
        cancelRoutineReminders(context, routine, cancelSnoozes = routine.isPaused || routine.isArchived || !routine.reminderEnabled)
        if (routine.isPaused || routine.isArchived || !routine.reminderEnabled) return
        val parsedTime = runCatching { LocalTime.parse(routine.reminderTime) }.getOrNull() ?: return
        val now = LocalDateTime.now()
        val nextDate = (0L..366L).asSequence()
            .map { now.toLocalDate().plusDays(it) }
            .firstOrNull { date ->
                HabitRoutineRepository.isRoutineScheduled(routine, date) &&
                    (date != now.toLocalDate() || parsedTime.isAfter(now.toLocalTime()))
            } ?: return
        val nextTime = nextDate.atTime(parsedTime)
        val delayMillis = ChronoUnit.MILLIS.between(now, nextTime).coerceAtLeast(1000L)
        val workTag = "routine_reminder_${routine.id}"
        val data = Data.Builder()
            .putString(HabitRoutineReminderWorker.KEY_ITEM_ID, routine.id)
            .putString(HabitRoutineReminderWorker.KEY_TITLE, "Routine: ${routine.name}")
            .putString(HabitRoutineReminderWorker.KEY_MESSAGE, "Ready to start your ${routine.name}?")
            .putString(HabitRoutineReminderWorker.KEY_TYPE, "routine")
            .putString(HabitRoutineReminderWorker.KEY_EXPECTED_TIME, routine.reminderTime)
            .build()
        val request = PeriodicWorkRequestBuilder<HabitRoutineReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            workTag,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelRoutineReminders(context: Context, routine: Routine, cancelSnoozes: Boolean = true) {
        WorkManager.getInstance(context).cancelUniqueWork("routine_reminder_${routine.id}")
        if (cancelSnoozes) WorkManager.getInstance(context).cancelUniqueWork("snooze_routine_${routine.id}_")
    }

    fun snoozeReminder(context: Context, itemId: String, title: String, message: String, minutes: Int = 10, type: String = "habit", notificationId: Int = "${type}_${itemId}_".hashCode(), reminderId: String = "") {
        val expectedTime = if (type == "habit")
            HabitRoutineRepository.getHabitById(context, itemId)?.reminders?.firstOrNull { it.id == reminderId && it.enabled }?.time
        else HabitRoutineRepository.getRoutineById(context, itemId)?.reminderTime
        if (expectedTime == null) return
        val data = Data.Builder()
            .putString(HabitRoutineReminderWorker.KEY_ITEM_ID, itemId)
            .putString(HabitRoutineReminderWorker.KEY_TITLE, title)
            .putString(HabitRoutineReminderWorker.KEY_MESSAGE, message)
            .putString(HabitRoutineReminderWorker.KEY_TYPE, type)
            .putString(HabitRoutineReminderWorker.KEY_REMINDER_ID, reminderId)
            .putString(HabitRoutineReminderWorker.KEY_EXPECTED_TIME, expectedTime)
            .putInt(HabitRoutineReminderWorker.KEY_NOTIFICATION_ID, notificationId)
            .build()

        val request = OneTimeWorkRequestBuilder<HabitRoutineReminderWorker>()
            .setInitialDelay(minutes.toLong(), TimeUnit.MINUTES)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "snooze_${type}_${itemId}_${reminderId}",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
