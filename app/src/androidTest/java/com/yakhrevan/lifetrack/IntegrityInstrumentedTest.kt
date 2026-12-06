package com.yakhrevan.lifetrack

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class IntegrityInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun concurrentCanonicalUpsertsDoNotLoseOtherRecords() {
        val repository = LifeTrackRepository(context)
        val ids = (1..24).map { UUID.randomUUID().toString() }
        val workers = Executors.newFixedThreadPool(4)
        try {
            val futures = ids.map { id ->
                workers.submit {
                    LifeTrackRepository(context).upsert(LogEntry("Expense", "Test", "1", "2026-12-06", "", id))
                }
            }
            futures.forEach { it.get(20, TimeUnit.SECONDS) }
            assertEquals(ids.toSet(), repository.loadEntries().filter { it.id in ids }.map { it.id }.toSet())
        } finally {
            workers.shutdownNow()
            repository.mutateEntries { rows -> rows.filterNot { it.id in ids } }
        }
    }
    @Test fun deletedHydrationCannotBeResurrectedByStaleLegacyCopy() {
        val repository = LifeTrackRepository(context)
        val id = UUID.randomUUID().toString()
        val prefs = context.getSharedPreferences("lifetrack_water_v2", Context.MODE_PRIVATE)
        val original = prefs.getString("water_entries_list", null)
        try {
            val row = LogEntry("Water", "Water", "250", "2026-12-06", "", id, waterTime = "09:00 AM", waterTimestamp = 1234L)
            repository.upsert(row)
            assertTrue(WaterRepository.loadEntries(context).any { it.id == id })
            assertTrue(prefs.edit().putString("water_entries_list", """[{"id":"$id","amountMl":250,"date":"2026-12-06","drinkType":"WATER"}]""").commit())
            WaterRepository.deleteEntry(context, id)
            assertFalse(repository.loadEntries().any { it.id == id })
            assertFalse(WaterRepository.loadEntries(context, listOf(row)).any { it.id == id })
            assertEquals(0, WaterRepository.getDayTotal(emptyList(), listOf(row), row.date))
        } finally {
            repository.mutateEntries { rows -> rows.filterNot { it.id == id } }
            val editor = prefs.edit()
            if (original == null) editor.remove("water_entries_list") else editor.putString("water_entries_list", original)
            assertTrue(editor.commit())
        }
    }
    @Test fun newPortableSettingsRoundTripInFullBackup() {
        val names = listOf("lifetrack_money_planner", "lifetrack_alarm_mode", "lifetrack_study_timer", "lifetrack_focus_prefs", "lifetrack_launcher")
        val key = "integrity_test_" + UUID.randomUUID()
        try {
            names.forEach { name -> assertTrue(context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().putString(key, name).commit()) }
            val data = LifeTrackBackup.decode(LifeTrackBackup.encode(context, LifeTrackRepository(context).loadEntries()))
            names.forEach { name -> assertEquals(name, data.preferences!!.getJSONObject(name).getJSONObject(key).getString("value")) }
        } finally {
            names.forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().remove(key).commit() }
        }
    }
}
