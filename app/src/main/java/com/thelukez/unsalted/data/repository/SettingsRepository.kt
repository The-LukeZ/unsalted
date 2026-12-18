package com.thelukez.unsalted.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.thelukez.unsalted.data.mediastore.LibraryFilter
import com.thelukez.unsalted.domain.LibraryTab
import com.thelukez.unsalted.domain.LibraryTabOrder
import com.thelukez.unsalted.domain.settings.Appearance
import com.thelukez.unsalted.domain.settings.TIP_PROMPT_INTERVAL_MS
import com.thelukez.unsalted.domain.settings.ThemeMode
import com.thelukez.unsalted.domain.settings.shouldShowTipPrompt
import com.thelukez.unsalted.domain.sort.AlbumSortField
import com.thelukez.unsalted.domain.sort.ArtistSortField
import com.thelukez.unsalted.domain.sort.PlaylistSortField
import com.thelukez.unsalted.domain.sort.SongSortField
import com.thelukez.unsalted.domain.sort.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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

    val songSort: Flow<SortOrder<SongSortField>> = sortFlow(SORT_SONGS)
    val albumSort: Flow<SortOrder<AlbumSortField>> = sortFlow(SORT_ALBUMS)
    val artistSort: Flow<SortOrder<ArtistSortField>> = sortFlow(SORT_ARTISTS)
    val playlistSort: Flow<SortOrder<PlaylistSortField>> = sortFlow(SORT_PLAYLISTS)

    suspend fun setSongSort(order: SortOrder<SongSortField>) = storeSort(SORT_SONGS, order)

    suspend fun setAlbumSort(order: SortOrder<AlbumSortField>) = storeSort(SORT_ALBUMS, order)

    suspend fun setArtistSort(order: SortOrder<ArtistSortField>) = storeSort(SORT_ARTISTS, order)

    suspend fun setPlaylistSort(order: SortOrder<PlaylistSortField>) = storeSort(SORT_PLAYLISTS, order)

    /** The Library tabs in the user's order; always every tab exactly once. */
    val libraryTabOrder: Flow<List<LibraryTab>> = dataStore.data
        .map { LibraryTabOrder.decode(it[LIBRARY_TAB_ORDER]) }
        .distinctUntilChanged()

    suspend fun setLibraryTabOrder(order: List<LibraryTab>) {
        dataStore.edit { it[LIBRARY_TAB_ORDER] = LibraryTabOrder.encode(order) }
    }

    val appearance: Flow<Appearance> = dataStore.data
        .map { prefs ->
            Appearance(
                themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[THEME_MODE] } ?: Appearance().themeMode,
                useWallpaperColors = prefs[USE_WALLPAPER_COLORS] ?: Appearance().useWallpaperColors,
            )
        }
        .distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.name }
    }

    suspend fun setUseWallpaperColors(enabled: Boolean) {
        dataStore.edit { it[USE_WALLPAPER_COLORS] = enabled }
    }

    /** Whether the monthly tip prompt is due now; [installedMs] is `PackageInfo.firstInstallTime`. */
    suspend fun tipPromptDue(nowMs: Long, installedMs: Long): Boolean =
        shouldShowTipPrompt(nowMs, installedMs, dataStore.data.first()[TIP_LAST_SHOWN_MS])

    /** Records that the user answered the tip prompt, so the next one waits [TIP_PROMPT_INTERVAL_MS]. */
    suspend fun markTipPromptShown(nowMs: Long) {
        dataStore.edit { it[TIP_LAST_SHOWN_MS] = nowMs }
    }

    private inline fun <reified F : Enum<F>> sortFlow(key: Preferences.Key<String>): Flow<SortOrder<F>> =
        dataStore.data.map { parseSort<F>(it[key]) }.distinctUntilChanged()

    private suspend fun storeSort(key: Preferences.Key<String>, order: SortOrder<*>) {
        dataStore.edit { it[key] = "${order.field.name}:${if (order.descending) DESC else ASC}" }
    }

    private companion object {
        const val ASC = "asc"
        const val DESC = "desc"

        val MIN_TRACK_LENGTH_MS = longPreferencesKey("min_track_length_ms")
        val EXCLUDED_FOLDERS = stringSetPreferencesKey("excluded_folders")
        val SORT_SONGS = stringPreferencesKey("sort_songs")
        val SORT_ALBUMS = stringPreferencesKey("sort_albums")
        val SORT_ARTISTS = stringPreferencesKey("sort_artists")
        val SORT_PLAYLISTS = stringPreferencesKey("sort_playlists")

        /** A [ThemeMode] name; anything unknown reads as the default. */
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_WALLPAPER_COLORS = booleanPreferencesKey("use_wallpaper_colors")

        /** Comma-separated [LibraryTab] names, for example "Playlists,Albums,Artists,Folders". */
        val LIBRARY_TAB_ORDER = stringPreferencesKey("library_tab_order")

        /** Epoch millis of the last answered tip prompt. */
        val TIP_LAST_SHOWN_MS = longPreferencesKey("tip_last_shown_ms")

        /**
         * Reads "<Field>:asc" or "<Field>:desc"; anything else gives the first field, ascending. The stored
         * direction is always explicit, so an old "DateAdded:asc" now reads as oldest first.
         */
        inline fun <reified F : Enum<F>> parseSort(stored: String?): SortOrder<F> {
            val default = SortOrder(enumValues<F>().first())
            val (name, direction) = stored?.split(':', limit = 2)?.takeIf { it.size == 2 } ?: return default
            val field = enumValues<F>().firstOrNull { it.name == name } ?: return default
            return when (direction) {
                ASC -> SortOrder(field, descending = false)
                DESC -> SortOrder(field, descending = true)
                else -> default
            }
        }
    }
}
