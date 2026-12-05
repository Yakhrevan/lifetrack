package com.yakhrevan.lifetrack

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate

/**
 * Handles interactive notification actions (Water logging, Habit check-off, Task completion)
 * without needing the user to launch the full application.
 */
class LifeTrackNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return

        when (intent.action) {
            ACTION_LOG_WATER -> handleLogWater(context, intent)
            ACTION_SNOOZE_WATER -> handleSnoozeWater(context, intent)
            ACTION_COMPLETE_HABIT -> handleCompleteHabit(context, intent)
            ACTION_COMPLETE_ROUTINE -> handleCompleteRoutine(context, intent)
            ACTION_COMPLETE_TASK -> handleCompleteTask(context, intent)
            ACTION_SNOOZE_REMINDER -> handleSnoozeReminder(context, intent)
            ACTION_SNOOZE_TASK -> handleSnoozeTask(context, intent)
            ACTION_SNOOZE_CALENDAR_EVENT -> handleSnoozeCalendarEvent(context, intent)
        }
    }

    private fun handleLogWater(context: Context, intent: Intent) {
        val amountMl = intent.getIntExtra(EXTRA_AMOUNT_ML, 0)
        if (amountMl !in listOf(250, 500)) return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 4102)

        // 1. Log water intake in repository
        WaterRepository.addEntry(
            context = context,
            amountMl = amountMl,
            drinkType = DrinkType.WATER,
            note = "Logged from notification"
        )
        NotificationHistoryRepository.record(context, "Water", "daily_water", "Hydration reminder", "DONE")

        // 2. Fetch updated total and goal
        val todayStr = LocalDate.now().toString()
        val entries = WaterRepository.loadEntries(context)
        val todayTotal = entries.filter { it.date == todayStr }.sumOf { it.amountMl }
        val settings = WaterRepository.loadSettings(context)
        val goalMl = settings.dailyGoalMl
        val remainingMl = (goalMl - todayTotal).coerceAtLeast(0)

        // 3. Inform user with quick feedback toast
        val toastMsg = "💧 +${amountMl}ml logged! Today: ${todayTotal}ml / ${goalMl}ml"
        Toast.makeText(context.applicationContext, toastMsg, Toast.LENGTH_SHORT).show()

        // 4. Update or dismiss notification
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "lifetrack_water"

        if (!NotificationPolicy.canNotify(context, NotificationPolicy.Module.WATER)) {
            manager.cancel(notifId)
            return
        }
        if (todayTotal >= goalMl) {
            // Daily goal reached! Celebrate and dismiss or show completion badge
            val goalReachedNotif = NotificationPolicy.builder(context, NotificationPolicy.Module.WATER, "Hydration reminders")
                .setContentTitle("🎉 Daily Hydration Goal Reached!")
                .setContentText("You reached ${todayTotal}ml today. Fantastic job staying hydrated!")
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true)
                .build()
            manager.notify(notifId, goalReachedNotif)
        } else {
            // Update remaining hydration with action buttons retained
            val openIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_page", "Water")
            }
            val contentPendingIntent = if (openIntent != null) {
                PendingIntent.getActivity(
                    context,
                    notifId,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else null

            val log250Pending = createWaterActionPendingIntent(context, 250, notifId, 5001)
            val log500Pending = createWaterActionPendingIntent(context, 500, notifId, 5002)

            val updatedNotification = NotificationPolicy.builder(context, NotificationPolicy.Module.WATER, "Hydration reminders")
                .setContentTitle("💧 Hydration Updated (+${amountMl}ml)")
                .setContentText("Current: ${todayTotal}ml • ${remainingMl}ml remaining to goal")
                .setStyle(NotificationCompat.BigTextStyle().bigText("Keep it up! Total logged today: ${todayTotal}ml. Remaining: ${remainingMl}ml."))
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .apply {
                    if (contentPendingIntent != null) setContentIntent(contentPendingIntent)
                }
                .addAction(android.R.drawable.ic_input_add, "+250 ml", log250Pending)
                .addAction(android.R.drawable.ic_input_add, "+500 ml", log500Pending)
                .addAction(android.R.drawable.ic_lock_idle_alarm, "Snooze ${settings.snoozeMinutes}m", createWaterSnoozePendingIntent(context))
                .build()

            manager.notify(notifId, updatedNotification)
        }
    }

    private fun handleSnoozeWater(context: Context, intent: Intent) {
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 4102)
        val minutes = WaterRepository.loadSettings(context).snoozeMinutes
        snoozeWaterReminder(context, minutes)

        NotificationManagerCompat.from(context).cancel(notifId)
        Toast.makeText(context.applicationContext, "Hydration reminder snoozed for ${minutes}m", Toast.LENGTH_SHORT).show()
    }

    private fun handleCompleteHabit(context: Context, intent: Intent) {
        val habitId = intent.getStringExtra(EXTRA_HABIT_ID) ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 4201)

        val today = LocalDate.now().toString()
        val habit = HabitRoutineRepository.getHabitById(context, habitId)
        if (habit != null && !habit.isPaused && !habit.isArchived &&
            HabitRoutineRepository.isHabitScheduled(habit, LocalDate.parse(today)) &&
            HabitRoutineRepository.getCompletion(context, habitId, today)?.status != "completed"
        ) HabitRoutineRepository.markHabitComplete(context, habitId, today)
        NotificationHistoryRepository.record(context, "Habits", habitId, habit?.name ?: "Habit", "DONE")
        NotificationManagerCompat.from(context).cancel(notifId)

        val name = habit?.name ?: "Habit"
        Toast.makeText(context.applicationContext, "✓ '$name' marked as completed!", Toast.LENGTH_SHORT).show()
    }

    private fun handleCompleteRoutine(context: Context, intent: Intent) {
        val routineId = intent.getStringExtra(EXTRA_REMINDER_ITEM_ID) ?: return
        val notificationId = intent.getIntExtra(EXTRA_NOTIF_ID, routineId.hashCode())
        val routine = HabitRoutineRepository.getRoutineById(context, routineId)
        val today = LocalDate.now().toString()
        if (routine != null && !routine.isPaused && !routine.isArchived && routine.reminderEnabled &&
            HabitRoutineRepository.isRoutineScheduled(routine, LocalDate.parse(today)) &&
            HabitRoutineRepository.getSessionsForDate(context, today)
                .none { it.routineId == routineId && it.isCompleted }
        ) HabitRoutineRepository.setRoutineCompletion(context, routineId, today, true)
        NotificationHistoryRepository.record(context, "Routines", routineId, routine?.name ?: "Routine", "DONE")
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    private fun handleSnoozeReminder(context: Context, intent: Intent) {
        val itemId = intent.getStringExtra(EXTRA_REMINDER_ITEM_ID) ?: return
        val type = intent.getStringExtra(EXTRA_REMINDER_TYPE) ?: "habit"
        val title = intent.getStringExtra(EXTRA_REMINDER_TITLE) ?: "LifeTrack Reminder"
        val message = intent.getStringExtra(EXTRA_REMINDER_MESSAGE) ?: "Snoozed reminder"
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, itemId.hashCode())
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID).orEmpty()
        val minutes = NotificationPolicy.snoozeMinutes(context)
        HabitRoutineNotificationScheduler.snoozeReminder(context, itemId, title, message, minutes, type, notifId, reminderId)
        NotificationHistoryRepository.record(context, if (type == "habit") "Habits" else "Routines", itemId, title,
            "SNOOZED", System.currentTimeMillis() + minutes * 60_000L)
        NotificationManagerCompat.from(context).cancel(notifId)
        Toast.makeText(context.applicationContext, "Reminder snoozed for $minutes minutes", Toast.LENGTH_SHORT).show()
    }

    private fun handleSnoozeTask(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val title = intent.getStringExtra(EXTRA_REMINDER_TITLE) ?: "Task Reminder"
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, taskId.hashCode())
        val minutes = NotificationPolicy.snoozeMinutes(context, TaskRepository.getTaskById(context, taskId))
        TaskNotificationScheduler.snoozeTask(context, taskId, title, minutes)
        NotificationManagerCompat.from(context).cancel(notifId)
        Toast.makeText(context.applicationContext, "Task reminder snoozed for $minutes minutes", Toast.LENGTH_SHORT).show()
    }

    private fun handleSnoozeCalendarEvent(context: Context, intent: Intent) {
        val eventId = intent.getStringExtra(EXTRA_CALENDAR_EVENT_ID) ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, ("calendar_event_" + eventId).hashCode())
        val minutes = NotificationPolicy.snoozeMinutes(context)
        CalendarEventNotificationScheduler.snooze(context, eventId, minutes)
        NotificationHistoryRepository.record(context, "Calendar", eventId,
            CalendarStorage.load(context).firstOrNull { it.id == eventId }?.title ?: "Event", "SNOOZED",
            System.currentTimeMillis() + minutes * 60_000L)
        NotificationManagerCompat.from(context).cancel(notifId)
        Toast.makeText(context.applicationContext, "Event reminder snoozed for $minutes minutes", Toast.LENGTH_SHORT).show()
    }

    private fun handleCompleteTask(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, taskId.hashCode())

        val task = TaskRepository.getTaskById(context, taskId)
        if (task != null && !TaskReminderSchedule.completedFor(task, LocalDate.now()) && !task.isArchived) {
            TaskRepository.toggleTaskCompletion(context, taskId)
        }
        NotificationHistoryRepository.record(context, "Tasks", taskId, task?.title ?: "Task", "DONE")
        LifeTrackWidgetUpdater.updateAll(context)
        NotificationManagerCompat.from(context).cancel(notifId)

        val title = task?.title ?: "Task"
        Toast.makeText(context.applicationContext, "✓ '$title' completed!", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_LOG_WATER = "com.yakhrevan.lifetrack.ACTION_LOG_WATER"
        const val ACTION_SNOOZE_WATER = "com.yakhrevan.lifetrack.ACTION_SNOOZE_WATER"
        const val ACTION_COMPLETE_HABIT = "com.yakhrevan.lifetrack.ACTION_COMPLETE_HABIT"
        const val ACTION_COMPLETE_ROUTINE = "com.yakhrevan.lifetrack.ACTION_COMPLETE_ROUTINE"
        const val ACTION_COMPLETE_TASK = "com.yakhrevan.lifetrack.ACTION_COMPLETE_TASK"
        const val ACTION_SNOOZE_REMINDER = "com.yakhrevan.lifetrack.ACTION_SNOOZE_REMINDER"
        const val ACTION_SNOOZE_TASK = "com.yakhrevan.lifetrack.ACTION_SNOOZE_TASK"
        const val ACTION_SNOOZE_CALENDAR_EVENT = "com.yakhrevan.lifetrack.ACTION_SNOOZE_CALENDAR_EVENT"

        const val EXTRA_AMOUNT_ML = "extra_amount_ml"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_HABIT_ID = "extra_habit_id"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_REMINDER_ITEM_ID = "extra_reminder_item_id"
        const val EXTRA_REMINDER_TYPE = "extra_reminder_type"
        const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
        const val EXTRA_REMINDER_MESSAGE = "extra_reminder_message"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_CALENDAR_EVENT_ID = "extra_calendar_event_id"

        fun createWaterSnoozePendingIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(context, 5103,
                Intent(context, LifeTrackNotificationReceiver::class.java).apply {
                    action = ACTION_SNOOZE_WATER
                    putExtra(EXTRA_NOTIF_ID, 4102)
                }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        fun createWaterActionPendingIntent(
            context: Context,
            amountMl: Int,
            notifId: Int,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, LifeTrackNotificationReceiver::class.java).apply {
                action = ACTION_LOG_WATER
                putExtra(EXTRA_AMOUNT_ML, amountMl)
                putExtra(EXTRA_NOTIF_ID, notifId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun createHabitDonePendingIntent(
            context: Context,
            habitId: String,
            notifId: Int,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, LifeTrackNotificationReceiver::class.java).apply {
                action = ACTION_COMPLETE_HABIT
                putExtra(EXTRA_HABIT_ID, habitId)
                putExtra(EXTRA_NOTIF_ID, notifId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun createRoutineDonePendingIntent(
            context: Context,
            routineId: String,
            notifId: Int,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, LifeTrackNotificationReceiver::class.java).apply {
                action = ACTION_COMPLETE_ROUTINE
                putExtra(EXTRA_REMINDER_ITEM_ID, routineId)
                putExtra(EXTRA_NOTIF_ID, notifId)
            }
            return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun createReminderSnoozePendingIntent(
            context: Context,
            itemId: String,
            type: String,
            title: String,
            message: String,
            notifId: Int,
            requestCode: Int,
            reminderId: String = ""
        ): PendingIntent {
            val intent = Intent(context, LifeTrackNotificationReceiver::class.java).apply {
                action = ACTION_SNOOZE_REMINDER
                putExtra(EXTRA_REMINDER_ITEM_ID, itemId)
                putExtra(EXTRA_REMINDER_TYPE, type)
                putExtra(EXTRA_REMINDER_TITLE, title)
                putExtra(EXTRA_REMINDER_MESSAGE, message)
                putExtra(EXTRA_REMINDER_ID, reminderId)
                putExtra(EXTRA_NOTIF_ID, notifId)
            }
            return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun createTaskSnoozePendingIntent(
            context: Context,
            taskId: String,
            title: String,
            notifId: Int,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, LifeTrackNotificationReceiver::class.java).apply {
                action = ACTION_SNOOZE_TASK
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_REMINDER_TITLE, title)
                putExtra(EXTRA_NOTIF_ID, notifId)
            }
            return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun createCalendarEventSnoozePendingIntent(
            context: Context,
            eventId: String,
            notifId: Int,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, LifeTrackNotificationReceiver::class.java).apply {
                action = ACTION_SNOOZE_CALENDAR_EVENT
                putExtra(EXTRA_CALENDAR_EVENT_ID, eventId)
                putExtra(EXTRA_NOTIF_ID, notifId)
            }
            return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun createTaskDonePendingIntent(
            context: Context,
            taskId: String,
            notifId: Int,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, LifeTrackNotificationReceiver::class.java).apply {
                action = ACTION_COMPLETE_TASK
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_NOTIF_ID, notifId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
