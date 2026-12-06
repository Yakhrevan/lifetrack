package com.yakhrevan.lifetrack

import android.content.Context

/** Canonical tracker read-modify-write operations are serialized across repository instances. */
internal class LifeTrackRepository(context: Context) {
    private val app = context.applicationContext
    private val preferences = app.getSharedPreferences(STORE_NAME, Context.MODE_PRIVATE)

    fun loadEntries(): List<LogEntry> = synchronized(lock) {
        val schema = preferences.getInt(SCHEMA_KEY, 1)
        check(schema <= SCHEMA_VERSION) { "This data requires a newer LifeTrack version." }
        val raw = preferences.getString(ENTRIES_KEY, null)
        val result = try { EntryCodec.decode(raw) } catch (failure: Exception) {
            if (!raw.isNullOrBlank()) preferences.edit().putString(CORRUPT_BACKUP_KEY, raw).commit()
            throw IllegalStateException("Tracker data could not be read safely. Restore a verified backup.", failure)
        }
        if (result.skippedRaw.isNotEmpty()) {
            preferences.edit().putString(SKIPPED_KEY, result.skippedRaw.toString()).commit()
            error("Unreadable tracker records preserved; writes blocked until recovery.")
        }
        var entries = EntryCodec.newestFirst(result.entries)
        if (schema < SCHEMA_VERSION) {
            val legacy = app.getSharedPreferences("lifetrack_water_v2", Context.MODE_PRIVATE)
                .getString("water_entries_list", null)
            entries = WaterEntryMigration.merge(entries, legacy)
            val editor = preferences.edit()
            if (!raw.isNullOrBlank()) editor.putString("entries_pre_schema2", raw)
            if (!legacy.isNullOrBlank()) editor.putString("water_pre_schema2", legacy)
            check(editor.putString(ENTRIES_KEY, EntryCodec.encode(entries)).putInt(SCHEMA_KEY, SCHEMA_VERSION).commit())
        } else if (result.needsRewrite) {
            backupRaw(raw)
            write(entries)
        }
        entries
    }

    fun mutateEntries(transform: (List<LogEntry>) -> List<LogEntry>): List<LogEntry> = synchronized(lock) {
        val current = loadEntries()
        val next = EntryCodec.newestFirst(transform(current))
        if (next != current) write(next)
        next
    }

    fun upsert(entry: LogEntry): List<LogEntry> = mutateEntries { current ->
        val problem = MoneyLedger.changeError(current, entry)
        require(problem == null) { problem ?: "Invalid entry" }
        listOf(entry) + current.filterNot { it.id == entry.id }
    }

    fun delete(id: String): List<LogEntry> = mutateEntries { current ->
        current.firstOrNull { it.id == id }?.let { entry ->
            val problem = MoneyLedger.deleteError(current, entry)
            require(problem == null) { problem ?: "Invalid deletion" }
        }
        current.filterNot { it.id == id }
    }

    /** Intentional full replacement (restore/test fixtures), not ordinary CRUD. */
    fun saveEntries(entries: List<LogEntry>) = replaceEntriesDurably(entries)

    fun replaceEntriesDurably(entries: List<LogEntry>) = synchronized(lock) {
        check(preferences.getInt(SCHEMA_KEY, 1) <= SCHEMA_VERSION) { "Newer data schema; update LifeTrack." }
        write(entries)
    }

    fun clearEntries() = synchronized(lock) {
        val current = loadEntries()
        backupRaw(preferences.getString(ENTRIES_KEY, null))
        // The existing history-reset action explicitly preserves hydration history.
        write(current.filter { it.category.equals("Water", true) })
    }

    private fun write(entries: List<LogEntry>) {
        check(preferences.edit().putString(ENTRIES_KEY, EntryCodec.encode(EntryCodec.uniqueById(entries)))
            .putInt(SCHEMA_KEY, SCHEMA_VERSION).commit()) { "Could not durably save tracker entries." }
    }
    private fun backupRaw(raw: String?) {
        if (!raw.isNullOrBlank()) check(preferences.edit().putString(LAST_BACKUP_KEY, raw).commit())
    }

    private companion object {
        val lock = Any()
        const val STORE_NAME = "lifetrack"
        const val ENTRIES_KEY = "entries"
        const val CORRUPT_BACKUP_KEY = "entries_corrupt_backup"
        const val SKIPPED_KEY = "entries_skipped_items"
        const val LAST_BACKUP_KEY = "entries_last_backup"
        const val SCHEMA_KEY = "entries_schema_version"
        const val SCHEMA_VERSION = 2
    }
}
