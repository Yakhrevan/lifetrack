package com.yakhrevan.lifetrack

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class WaterReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!NotificationPolicy.canNotify(applicationContext, NotificationPolicy.Module.WATER)) return Result.success()
        val settings = WaterRepository.loadSettings(applicationContext)
        val todayStr = java.time.LocalDate.now().toString()
        val todayTotal = WaterRepository.loadEntries(applicationContext).filter { it.date == todayStr }.sumOf { it.amountMl }
        val now = System.currentTimeMillis()
        val deliveryPrefs = applicationContext.getSharedPreferences("lifetrack_water_delivery", Context.MODE_PRIVATE)
        if (!WaterReminderPolicy.shouldNotify(settings, LocalTime.now().hour, now, todayTotal,
                deliveryPrefs.getLong("last_alert", 0L))) return Result.success()

        // 4. Android 13+ Notification Permission check
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val remainingMl = (settings.dailyGoalMl - todayTotal).coerceAtLeast(0)
        val remainingFormatted = settings.unit.format(remainingMl)

        val intent = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?.apply {
            flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_page", "Water")
        }
        val pendingIntent = if (intent != null) {
            android.app.PendingIntent.getActivity(
                applicationContext,
                4102,
                intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val log250Pending = LifeTrackNotificationReceiver.createWaterActionPendingIntent(
            applicationContext,
            250,
            4102,
            5101
        )
        val log500Pending = LifeTrackNotificationReceiver.createWaterActionPendingIntent(
            applicationContext,
            500,
            4102,
            5102
        )

        val notificationBuilder = NotificationPolicy.builder(applicationContext, NotificationPolicy.Module.WATER, "Hydration reminders", NotificationManager.IMPORTANCE_HIGH)
            .setContentTitle("LifeTrack · Hydration Moment")
            .setContentText("Time for a refreshing drink. $remainingFormatted to reach your daily goal.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Take a mindful sip of water or herbal tea. Keeping hydrated throughout the day supports focus, energy, and overall wellbeing!"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_input_add, "+250 ml", log250Pending)
            .addAction(android.R.drawable.ic_input_add, "+500 ml", log500Pending)
            .addAction(android.R.drawable.ic_lock_idle_alarm, "Snooze ${settings.snoozeMinutes}m",
                LifeTrackNotificationReceiver.createWaterSnoozePendingIntent(applicationContext))

        if (pendingIntent != null) {
            notificationBuilder.setContentIntent(pendingIntent)
        }

        val notification = notificationBuilder.build()

        return try {
            NotificationPolicy.post(applicationContext, NotificationPolicy.Module.WATER, 4102, notification)
            deliveryPrefs.edit().putLong("last_alert", now).apply()
            NotificationHistoryRepository.record(applicationContext, "Water", "daily_water", "Hydration reminder", "DELIVERED")
            Result.success()
        } catch (_: SecurityException) {
            Result.success()
        }
    }
}

fun scheduleWaterReminders(context: Context, intervalMinutes: Int, enabled: Boolean, replace: Boolean = true) {
    if (!enabled) {
        WorkManager.getInstance(context).cancelUniqueWork("lifetrack-water-reminders")
        WorkManager.getInstance(context).cancelUniqueWork("lifetrack-water-snooze")
        NotificationManagerCompat.from(context).cancel(4102)
        return
    }
    val safeInterval = intervalMinutes.coerceIn(15, 360)
    val request = PeriodicWorkRequestBuilder<WaterReminderWorker>(safeInterval.toLong(), TimeUnit.MINUTES)
        .setInitialDelay(safeInterval.toLong(), TimeUnit.MINUTES).build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        "lifetrack-water-reminders",
        if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
        request
    )
}

fun snoozeWaterReminder(context: Context, snoozeMinutes: Int = 30) {
    val settings = WaterRepository.loadSettings(context)
    if (!settings.remindersEnabled) return
    val minutes = snoozeMinutes.coerceIn(5, 120)
    val snoozeUntil = System.currentTimeMillis() + (minutes * 60_000L)
    WaterRepository.saveSettings(context, settings.copy(snoozeUntilMs = snoozeUntil))

    // Schedule a one-time reminder when snooze expires
    val snoozeRequest = OneTimeWorkRequestBuilder<WaterReminderWorker>()
        .setInitialDelay(minutes.toLong(), TimeUnit.MINUTES)
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(
        "lifetrack-water-snooze",
        ExistingWorkPolicy.REPLACE,
        snoozeRequest
    )
}
