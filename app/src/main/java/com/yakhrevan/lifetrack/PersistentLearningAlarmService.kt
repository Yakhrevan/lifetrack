package com.yakhrevan.lifetrack

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate

/** Explicitly enabled exact-task alarms only. Bounded looping, always stoppable. */
class PersistentLearningAlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var taskId: String? = null
    private var started = 0L
    private var date: LocalDate? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_RING) {
            stopSelf()
            return START_NOT_STICKY
        }
        val id = intent.getStringExtra("task") ?: run { stopSelf(); return START_NOT_STICKY }
        val occurrence = runCatching { LocalDate.parse(intent.getStringExtra("date")) }.getOrNull()
            ?: run { stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Active ringing alarm",
            NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) })
        val stop = PendingIntent.getService(this, 1, Intent(this, PersistentLearningAlarmService::class.java)
            .setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_lifetrack_notification)
            .setContentTitle("LifeTrack alarm ringing")
            .setContentText("Stop sound here, or mark the original task done / snooze.")
            .setOngoing(true).setSilent(true).addAction(android.R.drawable.ic_media_pause, "Stop sound", stop).build()
        startForeground(NOTIFICATION_ID, note)
        handler.removeCallbacksAndMessages(null)
        releasePlayer()
        taskId = id
        date = occurrence
        started = SystemClock.elapsedRealtime()
        if (!mayRing()) { stopSelf(); return START_NOT_STICKY }
        try {
            player = MediaPlayer().also { mp ->
                mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                resources.openRawResourceFd(R.raw.lifetrack_chime).use { fd ->
                    mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                }
                mp.isLooping = true
                mp.prepare()
                mp.start()
            }
        } catch (_: Exception) { releasePlayer(); stopSelf(); return START_NOT_STICKY }
        handler.postDelayed(check, 1_000L)
        return START_NOT_STICKY
    }

    private fun mayRing(): Boolean {
        val id = taskId ?: return false
        val occurrence = date ?: return false
        val task = TaskRepository.getTaskById(this, id) ?: return false
        val settings = UserProfileRepository.getSettings(this)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val channel = manager.getNotificationChannel(NotificationPolicy.daytimeTaskChannelId(settings)) ?: return false
        return enabled(this) && settings.notificationSound != "Silent" &&
            !NotificationPolicy.inQuietHours(settings) && NotificationPolicy.canNotify(this, NotificationPolicy.Module.TASKS) &&
            manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL &&
            audio.ringerMode == AudioManager.RINGER_MODE_NORMAL && audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) > 0 &&
            channel.importance >= NotificationManager.IMPORTANCE_HIGH && channel.sound != null &&
            !task.isArchived && task.reminderEnabled && !TaskReminderSchedule.completedFor(task, occurrence) &&
            manager.activeNotifications.any { it.id == id.hashCode() && it.notification.channelId == channel.id } &&
            SystemClock.elapsedRealtime() - started < MAX_RING_MS
    }
    private val check = object : Runnable {
        override fun run() { if (mayRing()) handler.postDelayed(this, 1_000L) else stopSelf() }
    }
    private fun releasePlayer() { player?.let { runCatching { it.release() } }; player = null }
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        releasePlayer()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    companion object {
        const val MAX_RING_MS = 120_000L
        private const val CHANNEL = "lifetrack_active_alarm"
        private const val NOTIFICATION_ID = 980031
        private const val ACTION_RING = "lifetrack.RING"
        private const val ACTION_STOP = "lifetrack.STOP_RING"
        fun enabled(context: Context): Boolean = context.getSharedPreferences("lifetrack_alarm_mode", Context.MODE_PRIVATE)
            .getBoolean("persistent_learning_alarm", false)
        fun setEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences("lifetrack_alarm_mode", Context.MODE_PRIVATE).edit()
                .putBoolean("persistent_learning_alarm", enabled).apply()
            if (!enabled) context.stopService(Intent(context, PersistentLearningAlarmService::class.java))
        }
        fun startForExactTask(context: Context, id: String, date: LocalDate) {
            if (!enabled(context)) return
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, PersistentLearningAlarmService::class.java)
                    .setAction(ACTION_RING).putExtra("task", id).putExtra("date", date.toString()))
            }
        }
    }
}
