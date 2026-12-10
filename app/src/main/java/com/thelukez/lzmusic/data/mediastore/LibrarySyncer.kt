package com.thelukez.lzmusic.data.mediastore

import android.os.SystemClock
import android.util.Log
import com.thelukez.lzmusic.data.db.SongDao
import com.thelukez.lzmusic.data.repository.SettingsRepository
import com.thelukez.lzmusic.di.IoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SyncResult {
    data class Success(val added: Int, val updated: Int, val removed: Int) : SyncResult
    data class Failed(val reason: String) : SyncResult
}

/** Mirrors MediaStore into Room. Room is the UI's only data source. */
@Singleton
class LibrarySyncer @Inject constructor(
    private val source: MediaStoreSource,
    private val dao: SongDao,
    private val settings: SettingsRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val mutex = Mutex()
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    suspend fun syncAll(): SyncResult = mutex.withLock {
        _isSyncing.value = true
        try {
            withContext(io) { runSync() }
        } finally {
            _isSyncing.value = false
        }
    }

    private suspend fun runSync(): SyncResult {
        val start = SystemClock.elapsedRealtime()
        val rows = try {
            source.queryAllSongs()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Library sync failed", e)
            return SyncResult.Failed(e.message ?: e.javaClass.simpleName)
        }
        val existing = dao.getAll()
        // Storage not ready (e.g. right after boot) can look like an empty library; never wipe on that.
        if (rows.isEmpty() && existing.isNotEmpty()) return SyncResult.Failed("MediaStore returned no songs")

        val filter = settings.libraryFilter.first()
        val incoming = rows.map { it.toEntity() }.filter(filter::accepts)
        val diff = computeSyncDiff(existing, incoming)
        dao.applySync(diff.upserts, diff.deleteIds)

        val existingIds = existing.mapTo(HashSet(existing.size)) { it.id }
        val added = diff.upserts.count { it.id !in existingIds }
        val result = SyncResult.Success(added, diff.upserts.size - added, diff.deleteIds.size)
        Log.i(
            TAG,
            "Library sync: ${incoming.size} songs, +${result.added} ~${result.updated} -${result.removed} " +
                "in ${SystemClock.elapsedRealtime() - start} ms",
        )
        return result
    }

    private companion object {
        const val TAG = "LibrarySync"
    }
}
