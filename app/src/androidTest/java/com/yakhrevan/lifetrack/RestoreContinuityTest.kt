package com.yakhrevan.lifetrack

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RestoreContinuityTest {
    @Test fun legacyEmptyProfileRestoreRetainsExistingProfileAndCompletesSetup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = LifeTrackRepository(context)
        val profile = context.getSharedPreferences("lifetrack_profile", Context.MODE_PRIVATE)
        val original = LifeTrackBackup.decode(LifeTrackBackup.encode(context, repo.loadEntries()))
        try {
            assertTrue(profile.edit().putString("profile_name", "Test profile")
                .putBoolean("setup_complete", true).commit())
            val entry = LogEntry("Expense", "Test entry", "25", "2026-01-01", "", "restore-continuity")
            val backup = LifeTrackBackupData(listOf(entry),
                JSONObject().put("lifetrack_profile", JSONObject()))
            LifeTrackBackup.restoreSafely(context, backup)
            assertEquals(listOf(entry), repo.loadEntries())
            assertEquals("Test profile", profile.getString("profile_name", null))
            assertTrue(profile.getBoolean("setup_complete", false))
            assertFalse(RestoreSafetyJournal.recoverIfNeeded(context))
        } finally {
            repo.replaceEntriesDurably(original.entries)
            LifeTrackBackup.restorePreferences(context, original.preferences)
            ReminderReconciliationScheduler.requestNow(context)
        }
    }

    @Test fun entriesOnlyRestoreCompletesSetupWithoutInventingProfile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = LifeTrackRepository(context)
        val profile = context.getSharedPreferences("lifetrack_profile", Context.MODE_PRIVATE)
        val original = LifeTrackBackup.decode(LifeTrackBackup.encode(context, repo.loadEntries()))
        try {
            assertTrue(profile.edit().remove("setup_complete").remove("profile_saved")
                .remove("profile_name").remove("name").commit())
            val entry = LogEntry("Expense", "Test entry", "25", "2026-01-01", "", "legacy-continuity")
            LifeTrackBackup.restoreSafely(context, LifeTrackBackup.decode(EntryCodec.encode(listOf(entry))))
            assertTrue(profile.getBoolean("setup_complete", false))
            assertNull(profile.getString("profile_name", null))
            assertEquals(listOf(entry), repo.loadEntries())
        } finally {
            repo.replaceEntriesDurably(original.entries)
            LifeTrackBackup.restorePreferences(context, original.preferences)
            ReminderReconciliationScheduler.requestNow(context)
        }
    }
}
