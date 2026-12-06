package com.yakhrevan.lifetrack

import org.json.JSONArray
import java.util.UUID

/** One-time import. Matching canonical IDs retain their amount, date and description. */
internal object WaterEntryMigration {
    fun merge(entries: List<LogEntry>, raw: String?): List<LogEntry> {
        if (raw.isNullOrBlank()) return entries
        val array = JSONArray(raw)
        val result = entries.associateBy { it.id }.toMutableMap()
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            val id = item.optString("id").ifBlank {
                UUID.nameUUIDFromBytes(("legacy-water:" + i + ":" + item.toString()).toByteArray(Charsets.UTF_8)).toString()
            }
            val current = result[id]
            if (current != null) {
                if (current.category.equals("Water", true)) result[id] = current.copy(
                    waterTime = current.waterTime.ifBlank { item.optString("time") },
                    waterTimestamp = current.waterTimestamp.takeIf { it > 0 } ?: item.optLong("timestamp", 0L))
            } else {
                result[id] = LogEntry("Water", item.optString("drinkType").ifBlank { "Water" },
                    item.optString("amountMl"), item.optString("date"), item.optString("note"), id,
                    waterTime = item.optString("time"), waterTimestamp = item.optLong("timestamp", 0L))
            }
        }
        return EntryCodec.newestFirst(result.values.toList())
    }
}
