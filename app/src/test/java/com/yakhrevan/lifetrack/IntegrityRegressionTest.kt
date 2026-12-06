package com.yakhrevan.lifetrack

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class IntegrityRegressionTest {
    private val day = "2026-12-06"
    private fun water(id: String, amount: String = "250") =
        LogEntry("Water", "Water", amount, day, "note", id)
    private fun legacyWater(id: String, amount: Int) =
        JSONObject().put("id", id).put("amountMl", amount).put("drinkType", "WATER")
            .put("timestamp", 1234L).put("date", day).put("time", "09:00 AM").put("note", "legacy")
    @Test fun migrationKeepsCanonicalValuesAndImportsLegacyOnlyRowsOnce() {
        val current = water("one", "300")
        val legacy = JSONArray().put(legacyWater("one", 250)).put(legacyWater("two", 500)).toString()
        val merged = WaterEntryMigration.merge(listOf(current), legacy)
        assertEquals(2, merged.size)
        assertEquals("300", merged.single { it.id == "one" }.amount)
        assertEquals("09:00 AM", merged.single { it.id == "one" }.waterTime)
        assertEquals("500", merged.single { it.id == "two" }.amount)
        assertEquals(merged, WaterEntryMigration.merge(merged, legacy))
        assertEquals(merged, EntryCodec.decode(EntryCodec.encode(merged)).entries)
    }
    @Test fun distinctPeopleWithIdenticalNamesDoNotShareBalances() {
        fun row(kind: String, id: String, contact: String, amount: String) =
            LogEntry(MoneyLedger.direction(kind), kind, amount, day, "", id,
                moneyKind = kind, moneyPerson = "Example", moneyPersonId = contact)
        val first = row(MoneyLedger.PAID, "a", "person-a", "100")
        val second = row(MoneyLedger.PAID, "b", "person-b", "200")
        val payment = row(MoneyLedger.RECEIVED, "c", "person-a", "80")
        val rows = listOf(first, second, payment)
        val state = MoneyLedger.snapshot(rows)
        assertTrue(state.issues.isEmpty())
        assertEquals(2000L, state.claims.single { it.personId == "person-a" }.remaining)
        assertEquals(20000L, state.claims.single { it.personId == "person-b" }.remaining)
        assertEquals(rows, EntryCodec.decode(EntryCodec.encode(rows)).entries)
        assertNotNull(MoneyLedger.changeError(rows, row(MoneyLedger.RECEIVED, "d", "person-a", "21")))
        assertEquals(22000L, MoneyLedger.snapshot(rows + row(MoneyLedger.RECEIVED, "d", "person-a", "21")).receivable)
    }
    @Test fun legacyPersonIdentityIsDeterministicAndBackwardCompatible() {
        val first = LogEntry("Expense", "advance", "100", day, "", "x",
            moneyKind = MoneyLedger.PAID, moneyPerson = " Example ")
        val second = LogEntry("Income", "repay", "20", day, "", "y",
            moneyKind = MoneyLedger.RECEIVED, moneyPerson = "example")
        assertEquals(MoneyLedger.personId(first), MoneyLedger.personId(second))
        assertEquals(8000L, MoneyLedger.snapshot(listOf(first, second)).receivable)
    }
    @Test fun exactChartScopesIncludeBoundariesAndExcludeGapBetweenYtdComparisons() {
        val now = LocalDate.of(2026, 12, 6)
        fun expense(id: String, date: String) = LogEntry("Expense", id, "10", date, "", id)
        val rows = listOf(expense("nov30", "2026-11-30"), expense("dec6", day),
            expense("nov29", "2026-11-29"), expense("dec7", "2026-12-07"),
            expense("prior", "2025-12-06"), expense("gap", "2025-12-07"))
        assertEquals(setOf("nov30", "dec6"), MoneyDateScope.overview("2026-12", "This Week", now).entries(rows).map { it.id }.toSet())
        assertEquals(setOf("nov30", "dec6", "nov29"), MoneyDateScope.comparison("2026-12", "Week", now).entries(rows).map { it.id }.toSet())
        assertEquals(setOf("nov30", "dec6", "nov29", "prior"), MoneyDateScope.comparison("2026-12", "Year", now).entries(rows).map { it.id }.toSet())
        assertEquals(setOf("nov30", "dec6", "nov29", "dec7"), MoneyDateScope.monthComparison("2026-12", now).entries(rows).map { it.id }.toSet())
    }
    @Test fun versionOneBackupMigratesWaterWithoutDuplicatingIds() {
        val settings = JSONObject().put("water_entries_list", JSONObject().put("type", "String")
            .put("value", JSONArray().put(legacyWater("one", 250)).put(legacyWater("two", 500)).toString()))
        val raw = JSONObject().put("format", "lifetrack_backup").put("version", 1)
            .put("entries", JSONArray(EntryCodec.encode(listOf(water("one", "300")))))
            .put("preferences", JSONObject().put("lifetrack_water_v2", settings)).toString()
        val records = LifeTrackBackup.decode(raw).entries
        assertEquals(2, records.size)
        assertEquals("300", records.single { it.id == "one" }.amount)
    }
    @Test fun backupRegistryIncludesPortableStoresButNotDeviceCredentials() {
        val stores = LifeTrackBackup.preferenceFiles
        assertTrue(stores.containsAll(listOf("lifetrack_money_planner", "lifetrack_alarm_mode", "lifetrack_study_timer",
            "lifetrack_focus_prefs", "lifetrack_habit_routines", "lifetrack_launcher")))
        assertFalse(stores.contains("lifetrack_backup_vault_v1"))
        assertFalse(stores.contains("lifetrack_external_backup_v1"))
        assertFalse(stores.contains("lifetrack_cloud_sync_v2"))
    }
}
