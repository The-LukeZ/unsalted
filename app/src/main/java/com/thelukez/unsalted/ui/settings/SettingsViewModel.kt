package com.thelukez.unsalted.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.data.mediastore.LibraryFilter
import com.thelukez.unsalted.data.repository.LibraryRepository
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.domain.LibraryTab
import com.thelukez.unsalted.domain.LibraryTabOrder
import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.settings.Appearance
import com.thelukez.unsalted.domain.settings.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/** The minimum track lengths the user can pick, in milliseconds; 0 keeps every track. */
val MinTrackLengthChoicesMs = listOf(0L, 10_000L, 30_000L, 60_000L, 120_000L)

/** [excludedFolders] are relative paths ending in `/`, sorted case-insensitively. */
data class SettingsUiState(
    val appearance: Appearance = Appearance(),
    val minTrackLengthMs: Long = LibraryFilter().minDurationMs,
    val excludedFolders: List<String> = emptyList(),
    val tabOrder: List<LibraryTab> = LibraryTabOrder.Default,
    val isSyncing: Boolean = false,
)

private data class LibrarySettings(val minTrackLengthMs: Long, val excludedFolders: List<String>, val tabOrder: List<LibraryTab>)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    // Serializes the read-modify-write of the excluded set, so two quick taps cannot lose one of the changes.
    private val excludedMutex = Mutex()

    private val librarySettings = combine(settings.libraryFilter, settings.libraryTabOrder) { filter, tabOrder ->
        LibrarySettings(
            minTrackLengthMs = filter.minDurationMs,
            excludedFolders = filter.excludedFolders.sortedWith(String.CASE_INSENSITIVE_ORDER),
            tabOrder = tabOrder,
        )
    }

    val uiState: StateFlow<SettingsUiState> =
        combine(settings.appearance, librarySettings, library.isSyncing) { appearance, lib, syncing ->
            SettingsUiState(
                appearance = appearance,
                minTrackLengthMs = lib.minTrackLengthMs,
                excludedFolders = lib.excludedFolders,
                tabOrder = lib.tabOrder,
                isSyncing = syncing,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setUseWallpaperColors(enabled: Boolean) {
        viewModelScope.launch { settings.setUseWallpaperColors(enabled) }
    }

    fun setTabOrder(order: List<LibraryTab>) {
        viewModelScope.launch { settings.setLibraryTabOrder(order) }
    }

    // A filter change makes the next sync a full one (the filter is part of the sync fingerprint). The sync
    // is requested here too, so the change shows without waiting for the next MediaStore event.
    fun setMinTrackLength(ms: Long) {
        viewModelScope.launch {
            settings.setMinTrackLengthMs(ms)
            library.requestSync()
        }
    }

    /** Excludes [path] and everything below it. A folder already excluded is not added twice. */
    fun addExcludedFolder(path: String) {
        val folder = path.trim().trimStart('/').takeIf { it.isNotEmpty() }?.let { if (it.endsWith('/')) it else "$it/" }
            ?: return
        viewModelScope.launch {
            excludedMutex.withLock {
                val current = settings.libraryFilter.first().excludedFolders
                if (current.any { it.equals(folder, ignoreCase = true) }) return@withLock
                settings.setExcludedFolders(current + folder)
                library.requestSync()
            }
        }
    }

    fun removeExcludedFolder(path: String) {
        viewModelScope.launch {
            excludedMutex.withLock {
                val current = settings.libraryFilter.first().excludedFolders
                settings.setExcludedFolders(current - path)
                library.requestSync()
            }
        }
    }

    /** Reads MediaStore again from scratch. Does nothing while a sync runs. */
    fun rescan() {
        if (library.isSyncing.value) return
        library.requestRescan()
    }

    /** The subfolders of [path] (`""` is the root), for the folder picker. */
    fun folderChildren(path: String): Flow<List<Folder>> = library.folderChildren(path)
}
