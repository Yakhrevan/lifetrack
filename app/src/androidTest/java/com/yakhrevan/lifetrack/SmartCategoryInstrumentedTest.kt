package com.yakhrevan.lifetrack

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SmartCategoryInstrumentedTest {
    @Test fun optInExistingCategoryAndBackupRoundTrip() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = LifeTrackRepository(context)
        val original = LifeTrackBackup.decode(LifeTrackBackup.encode(context, repo.loadEntries()))
        val name = "Test " + UUID.randomUUID().toString().take(8)
        try {
            MoneyCategory.load(context)
            assertNull(MoneyCategory.addCustom(context, "Expense", name))
            assertFalse(MoneyCategory.isShared(name))
            assertNull(MoneyCategory.saveCategorySettings(context, name, "Expense", name, "person", 0xFF6366F1L, null, true))
            MoneyCategory.load(context)
            assertTrue(MoneyCategory.isShared(name))
            assertTrue(MoneyCategory.optionsFor("Expense").contains(name))
            assertTrue(MoneyCategory.optionsFor("Income").contains(name))
            val saved = LifeTrackBackup.decode(LifeTrackBackup.encode(context, repo.loadEntries()))
            assertNull(MoneyCategory.saveCategorySettings(context, name, "Expense", name, "person", 0xFF6366F1L, null, false))
            assertFalse(MoneyCategory.isShared(name))
            LifeTrackBackup.restorePreferences(context, saved.preferences)
            MoneyCategory.load(context)
            assertTrue(MoneyCategory.isShared(name))
            assertEquals(original.entries, repo.loadEntries())
        } finally {
            LifeTrackBackup.restorePreferences(context, original.preferences)
            MoneyCategory.load(context)
        }
    }
}
