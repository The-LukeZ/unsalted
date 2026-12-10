package com.thelukez.lzmusic.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.thelukez.lzmusic.data.mediastore.LibraryFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val libraryFilter: Flow<LibraryFilter> = dataStore.data
        .map { prefs ->
            val defaults = LibraryFilter()
            LibraryFilter(
                minDurationMs = prefs[MIN_TRACK_LENGTH_MS] ?: defaults.minDurationMs,
                excludedFolders = prefs[EXCLUDED_FOLDERS] ?: defaults.excludedFolders,
            )
        }
        .distinctUntilChanged()

    suspend fun setMinTrackLengthMs(ms: Long) {
        dataStore.edit { it[MIN_TRACK_LENGTH_MS] = ms }
    }

    suspend fun setExcludedFolders(folders: Set<String>) {
        dataStore.edit { it[EXCLUDED_FOLDERS] = folders }
    }

    private companion object {
        val MIN_TRACK_LENGTH_MS = longPreferencesKey("min_track_length_ms")
        val EXCLUDED_FOLDERS = stringSetPreferencesKey("excluded_folders")
    }
}
