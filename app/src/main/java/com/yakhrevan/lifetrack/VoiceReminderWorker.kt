package com.yakhrevan.lifetrack

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.work.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/** Opt-in offline announcements, best effort; no microphone, cloud voice, or DND bypass. */
class VoiceReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val module = runCatching { NotificationPolicy.Module.valueOf(inputData.getString("module").orEmpty()) }.getOrNull()
            ?: return Result.success()
        val id = inputData.getInt("id", 0)
        val channelId = inputData.getString("channel") ?: return Result.success()
        val postedAt = inputData.getLong("posted", 0)
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val audio = applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        fun allowed(): Boolean {
            val prefs = UserProfileRepository.getSettings(applicationContext)
            val channel = manager.getNotificationChannel(channelId) ?: return false
            return prefs.notificationSound == "Voice" && !NotificationPolicy.inQuietHours(prefs) &&
                NotificationPolicy.canNotify(applicationContext, module) &&
                manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL &&
                audio.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
                audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) > 0 &&
                channel.importance >= NotificationManager.IMPORTANCE_DEFAULT && channel.sound != null &&
                System.currentTimeMillis() - postedAt in 0L..120_000L &&
                manager.activeNotifications.any { it.id == id && it.notification.channelId == channelId }
        }
        if (!allowed()) return Result.success()
        val text = inputData.getString("speech") ?: return Result.success()
        withContext(Dispatchers.Main) {
            val ready = CompletableDeferred<Int>()
            val tts = TextToSpeech(applicationContext) { ready.complete(it) }
            try {
                if (withTimeoutOrNull(8_000L) { ready.await() } == TextToSpeech.SUCCESS && allowed()) {
                    val voice = tts.voices.orEmpty().filter { !it.isNetworkConnectionRequired &&
                        it.locale.language == "en" && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
                        .sortedByDescending { it.locale.country == "IN" }.firstOrNull()
                    if (voice != null && tts.setVoice(voice) == TextToSpeech.SUCCESS) {
                        tts.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        val done = CompletableDeferred<Unit>()
                        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            override fun onDone(utteranceId: String?) { done.complete(Unit) }
                            @Deprecated("Android legacy callback")
                            override fun onError(utteranceId: String?) { done.complete(Unit) }
                            override fun onError(utteranceId: String?, errorCode: Int) { done.complete(Unit) }
                        })
                        if (allowed() && tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "lifetrack-reminder") == TextToSpeech.SUCCESS)
                            withTimeoutOrNull(15_000L) { done.await() }
                    }
                }
            } finally {
                tts.stop()
                tts.shutdown()
            }
        }
        return Result.success()
    }

    companion object {
        internal fun phrase(module: NotificationPolicy.Module, title: String): String =
            if (module == NotificationPolicy.Module.WATER) "LifeTrack. Time for your hydration break."
            else "LifeTrack. " + title.replace(Regex("[\\r\\n]+"), " ").trim().take(120)

        fun enqueue(context: Context, module: NotificationPolicy.Module, id: Int, notification: Notification) {
            val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            if (title.isBlank()) return
            val data = Data.Builder().putString("module", module.name).putInt("id", id)
                .putString("channel", notification.channelId).putLong("posted", System.currentTimeMillis())
                .putString("speech", phrase(module, title)).build()
            // Avoid speaking multiple overlapping reminders at once; all still have ordinary notifications.
            WorkManager.getInstance(context).enqueueUniqueWork("lifetrack_voice_reminder",
                ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<VoiceReminderWorker>().setInputData(data).build())
        }
    }
}
