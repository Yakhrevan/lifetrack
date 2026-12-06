package com.yakhrevan.lifetrack

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel

/** Lifecycle-owned UI state; canonical mutations stay inside the repository. */
class TrackerEntriesViewModel(application: Application) : AndroidViewModel(application) {
    internal val repository = LifeTrackRepository(application)
    val entries = mutableStateOf(repository.loadEntries())
    fun upsert(entry: LogEntry) { entries.value = repository.upsert(entry) }
    fun delete(id: String) { entries.value = repository.delete(id) }
}
