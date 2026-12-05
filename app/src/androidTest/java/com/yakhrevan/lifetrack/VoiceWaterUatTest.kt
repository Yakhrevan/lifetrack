package com.yakhrevan.lifetrack

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class VoiceWaterUatTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun waterPreferencesAndSnoozeRoundTrip() {
        val old = WaterRepository.loadSettings(context)
        try {
            WaterRepository.saveSettings(context, old.copy(remindersEnabled = true,
                reminderIntervalMinutes = 60, snoozeMinutes = 15, snoozeUntilMs = 0))
            val legacy = context.getSharedPreferences("lifetrack_profile", Context.MODE_PRIVATE)
            assertTrue(legacy.getBoolean("water_reminders_enabled", false))
            assertEquals(60, legacy.getInt("reminder_interval", 0))
            snoozeWaterReminder(context, 15)
            assertTrue(WaterRepository.loadSettings(context).snoozeUntilMs > System.currentTimeMillis())
            WaterRepository.saveSettings(context, WaterRepository.loadSettings(context).copy(remindersEnabled = false))
            val wm = WorkManager.getInstance(context)
            val deadline = android.os.SystemClock.elapsedRealtime() + 10_000L
            var cancelled = false
            while (android.os.SystemClock.elapsedRealtime() < deadline) {
                cancelled = listOf("lifetrack-water-reminders", "lifetrack-water-snooze").all { name ->
                    wm.getWorkInfosForUniqueWork(name).get(5, TimeUnit.SECONDS).none { !it.state.isFinished }
                }
                if (cancelled) break
                Thread.sleep(100)
            }
            assertTrue("Disabled hydration cancels periodic and snooze work", cancelled)
        } finally { WaterRepository.saveSettings(context, old) }
    }

    @Test fun waterQuickActionRejectsInvalidInputAndLogsValidAmountOnce() {
        val before = WaterRepository.loadEntries(context)
        val settings = WaterRepository.loadSettings(context)
        val previous = UserProfileRepository.getSettings(context)
        try {
            UserProfileRepository.saveSettings(context, previous.copy(notificationsEnabled = false))
            val receiver = LifeTrackNotificationReceiver()
            fun action(amount: Int) = Intent(LifeTrackNotificationReceiver.ACTION_LOG_WATER)
                .putExtra(LifeTrackNotificationReceiver.EXTRA_AMOUNT_ML, amount)
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                receiver.onReceive(context, action(-1))
            }
            assertEquals(before.map { it.id }.toSet(), WaterRepository.loadEntries(context).map { it.id }.toSet())
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                receiver.onReceive(context, action(250))
            }
            val added = WaterRepository.loadEntries(context).filterNot { entry -> before.any { it.id == entry.id } }
            assertEquals(1, added.size)
            assertEquals(250, added.single().amountMl)
            assertEquals(1, LifeTrackRepository(context).loadEntries().count { it.id == added.single().id })
        } finally {
            WaterRepository.loadEntries(context).filterNot { entry -> before.any { it.id == entry.id } }
                .forEach { WaterRepository.deleteEntry(context, it.id) }
            WaterRepository.saveSettings(context, settings)
            UserProfileRepository.saveSettings(context, previous)
        }
    }

    @Test fun voiceChannelIsRegisteredWithoutPlayingSound() {
        val previous = UserProfileRepository.getSettings(context)
        try {
            UserProfileRepository.saveSettings(context, previous.copy(notificationSound = "Voice"))
            val id = NotificationPolicy.prepareDaytimeTaskChannel(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            assertEquals("lifetrack_tasks_v2_voice_high", id)
            assertNotNull(manager.getNotificationChannel(id))
            assertNotNull(manager.getNotificationChannel(id).sound)
        } finally { UserProfileRepository.saveSettings(context, previous) }
    }
}
