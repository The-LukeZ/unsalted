package com.thelukez.unsalted.data.mediastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Remembers what the last successful library sync saw, so the next one can be incremental. */
class SyncStateStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    /** Null when nothing is stored or anything stored cannot be read; the caller then does a full sync. */
    suspend fun read(): SyncState? {
        val prefs = dataStore.data.first()
        val entries = prefs[VOLUMES] ?: return null
        val fingerprint = prefs[FILTER] ?: return null
        val volumes = HashMap<String, VolumeMark>()
        for (entry in entries) {
            val parts = entry.split('\t')
            if (parts.size != 3) return null
            val generation = parts[2].toLongOrNull() ?: return null
            volumes[parts[0]] = VolumeMark(parts[1], generation)
        }
        return SyncState(volumes, fingerprint)
    }

    suspend fun write(state: SyncState) {
        dataStore.edit {
            it[VOLUMES] = state.volumes.mapTo(HashSet()) { (name, mark) -> "$name\t${mark.version}\t${mark.generation}" }
            it[FILTER] = state.filterFingerprint
        }
    }

    private companion object {
        val VOLUMES = stringSetPreferencesKey("sync_volumes")
        val FILTER = stringPreferencesKey("sync_filter")
    }
}
