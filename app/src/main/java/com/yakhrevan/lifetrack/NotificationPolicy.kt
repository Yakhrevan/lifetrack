package com.yakhrevan.lifetrack

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.LocalTime

/** One source of truth for LifeTrack notification permission, preferences, quiet hours and branding. */
object NotificationPolicy {
    enum class Module { TASKS, HABITS, ROUTINES, CALENDAR, WATER, STUDY, WELLBEING, NOTES, SYSTEM }

    fun enabled(settings: AppSettings, module: Module): Boolean = settings.notificationsEnabled && when (module) {
        Module.TASKS -> settings.notifyTasks
        Module.CALENDAR -> settings.notifyCalendar
        Module.HABITS -> settings.notifyHabits
        Module.ROUTINES -> settings.notifyRoutines
        Module.WATER -> settings.notifyWater
        Module.STUDY -> settings.notifyStudy
        Module.WELLBEING -> settings.notifyDigitalWellbeing
        Module.NOTES -> settings.notifyNotes
        Module.SYSTEM -> true
    }

    fun canNotify(context: Context, module: Module): Boolean {
        if (!enabled(UserProfileRepository.getSettings(context), module)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Switching a category off also dismisses notifications already visible for it. */
    fun onSettingsChanged(context: Context, old: AppSettings, updated: AppSettings) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!updated.notificationsEnabled) {
            manager.cancelAll()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val disabled = Module.entries.filter { enabled(old, it) && !enabled(updated, it) }
            .map { "lifetrack_${it.name.lowercase()}_v2_" }
        if (disabled.isEmpty()) return
        manager.activeNotifications.forEach { entry ->
            if (disabled.any { entry.notification.channelId?.startsWith(it) == true }) {
                manager.cancel(entry.tag, entry.id)
            }
        }
    }

    /** A quiet-hours notification remains visible, but its own channel has neither sound nor vibration. */
    fun inQuietHours(settings: AppSettings, current: LocalTime = LocalTime.now()): Boolean {
        if (!settings.quietHoursEnabled) return false
        val start = runCatching { LocalTime.parse(settings.quietHoursStart) }.getOrNull() ?: return false
        val end = runCatching { LocalTime.parse(settings.quietHoursEnd) }.getOrNull() ?: return false
        if (start == end) return false
        return if (start < end) !current.isBefore(start) && current.isBefore(end)
        else !current.isBefore(start) || current.isBefore(end)
    }

    fun snoozeMinutes(context: Context, task: TaskItem? = null): Int =
        (task?.snoozeMinutes ?: UserProfileRepository.getSettings(context).snoozeDurationMinutes).coerceIn(5, 120)

    private fun soundKey(settings: AppSettings, quiet: Boolean): String =
        if (quiet) "quiet" else settings.notificationSound.lowercase().let {
            if (it in setOf("system", "silent", "alarm", "voice")) it else "chime"
        }

    internal fun channelIdFor(module: Module, sound: String, importance: Int): String {
        val tier = if (importance >= NotificationManager.IMPORTANCE_HIGH) "high" else "normal"
        return "lifetrack_${module.name.lowercase()}_v2_${sound}_$tier"
    }

    /** Prepare the ordinary daytime channel for Android settings without sending any alert. */
    internal fun prepareDaytimeTaskChannel(context: Context): String {
        val settings = UserProfileRepository.getSettings(context)
        return ensureChannel(context, Module.TASKS, "Task reminders",
            NotificationManager.IMPORTANCE_HIGH, soundKey(settings, false))
    }

    internal fun daytimeTaskChannelId(settings: AppSettings): String =
        channelIdFor(Module.TASKS, soundKey(settings, false), NotificationManager.IMPORTANCE_HIGH)

    private fun ensureChannel(context: Context, module: Module, label: String, importance: Int, sound: String): String {
        val channelId = channelIdFor(module, sound, importance)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val attributes = AudioAttributes.Builder()
            .setUsage(if (sound == "alarm") AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val soundUri: Uri? = when (sound) {
            "quiet", "silent" -> null
            "system" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            "alarm" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            else -> Uri.parse("android.resource://${context.packageName}/raw/lifetrack_chime")
        }
        manager.createNotificationChannel(
            NotificationChannel(channelId, "$label · ${sound.replaceFirstChar { it.uppercase() }}", importance).apply {
                description = "LifeTrack $label notifications"
                setSound(soundUri, attributes)
                enableVibration(sound != "quiet" && sound != "silent")
            }
        )
        return channelId
    }

    /** Post a normal notification first; optional speech never replaces its visible/chime fallback. */
    fun post(context: Context, module: Module, id: Int, notification: android.app.Notification) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(id, notification)
        if (UserProfileRepository.getSettings(context).notificationSound == "Voice") {
            VoiceReminderWorker.enqueue(context, module, id, notification)
        }
    }

    fun builder(
        context: Context,
        module: Module,
        channelLabel: String,
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT
    ): NotificationCompat.Builder {
        val settings = UserProfileRepository.getSettings(context)
        val quiet = inQuietHours(settings)
        val sound = soundKey(settings, quiet)
        val channelId = ensureChannel(context, module, channelLabel, importance, sound)
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_lifetrack_notification)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.drawable.ic_lifetrack_logo,
                BitmapFactory.Options().apply { inSampleSize = 4 }))
            .setColor(android.graphics.Color.rgb(139, 92, 246))
            .setPriority(if (importance >= NotificationManager.IMPORTANCE_HIGH) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .also { builder ->
                if (quiet || sound == "silent") builder.setSilent(true)
            }
    }
}
