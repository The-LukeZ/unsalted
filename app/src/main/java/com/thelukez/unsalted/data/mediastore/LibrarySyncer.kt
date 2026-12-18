package com.thelukez.unsalted.data.mediastore

import android.os.SystemClock
import android.util.Log
import com.thelukez.unsalted.BuildConfig
import com.thelukez.unsalted.data.db.SongDao
import com.thelukez.unsalted.data.db.SongEntity
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.data.tags.TagEditCoordinator
import com.thelukez.unsalted.di.IoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SyncResult {
    data class Success(val added: Int, val updated: Int, val removed: Int, val full: Boolean) : SyncResult
    data class Failed(val reason: String) : SyncResult
}

/**
 * Mirrors MediaStore into Room. Room is the UI's only data source.
 * A sync is incremental (only rows changed since the last one) unless [decideSync] says otherwise.
 * Sync only touches `songs`; playlist entries, play stats and favorites are never deleted.
 */
@Singleton
class LibrarySyncer @Inject constructor(
    private val source: MediaStoreSource,
    private val dao: SongDao,
    private val settings: SettingsRepository,
    private val rescanner: MediaRescanner,
    private val stateStore: SyncStateStore,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val mutex = Mutex()
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    suspend fun syncAll(full: Boolean = false): SyncResult = mutex.withLock {
        _isSyncing.value = true
        try {
            withContext(io) { runSync(full) }
        } finally {
            _isSyncing.value = false
        }
    }

    private suspend fun runSync(forceFull: Boolean): SyncResult {
        val start = SystemClock.elapsedRealtime()
        try {
            // Volumes first: a change that lands while we read is then re-read next time (>= generation).
            val volumes = source.volumes()
            val filter = settings.libraryFilter.first()
            val fingerprint = filter.fingerprint()
            // Sync marks outlive the database after a restore or reinstall: an empty table needs a full read.
            val plan = decideSync(stateStore.read(), volumes, fingerprint, forceFull || dao.songCount() == 0)
            val result = when (plan) {
                SyncPlan.Full -> fullSync(filter)
                is SyncPlan.Incremental -> incrementalSync(plan, volumes, filter)
            }
            if (result is SyncResult.Success) {
                val marks = volumes.associate { it.name to VolumeMark(it.version, it.generation) }
                stateStore.write(SyncState(marks, fingerprint))
                Log.i(
                    TAG,
                    "Library sync (${if (result.full) "full" else "incremental"}): " +
                        "+${result.added} ~${result.updated} -${result.removed} " +
                        "in ${SystemClock.elapsedRealtime() - start} ms",
                )
            }
            return result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Library sync failed", e)
            return SyncResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun fullSync(filter: LibraryFilter): SyncResult {
        val rows = source.queryAllSongs()
        val existing = dao.getAll()
        // Storage not ready (e.g. right after boot) can look like an empty library; never wipe on that.
        if (rows.isEmpty() && existing.isNotEmpty()) return SyncResult.Failed("MediaStore returned no songs")

        val (incoming, rejected) = rows.map { it.toEntity() }.partition(filter::accepts)
        logRejected(rejected, filter)
        val diff = computeSyncDiff(existing, incoming)
        dao.applySync(diff.upserts, diff.deleteIds)
        rescanRenamed(lazy { existing.associateBy { it.id } }, diff.upserts, rows)
        return successOf(existing, diff.upserts, diff.deleteIds.size, full = true)
    }

    private suspend fun incrementalSync(
        plan: SyncPlan.Incremental,
        volumes: List<VolumeState>,
        filter: LibraryFilter,
    ): SyncResult {
        val changedRows = volumes.flatMap { source.querySongsChangedSince(it.name, plan.sinceByVolume.getValue(it.name)) }
        val allIds = source.queryAllIds()
        val existing = dao.getAll()
        // Same guard as a full sync: an empty id list while Room has songs means storage is not ready.
        if (allIds.isEmpty() && existing.isNotEmpty()) return SyncResult.Failed("MediaStore returned no songs")

        val existingById = existing.associateBy { it.id }
        val (accepted, rejected) = changedRows.map { it.toEntity() }.partition(filter::accepts)
        logRejected(rejected, filter)
        // A changed row can be identical to Room's (the boundary generation is read again); skip those.
        // An id missing from allIds was deleted while we read.
        val upserts = accepted.filter { it.id in allIds && existingById[it.id] != it }
        val deleteIds = LinkedHashSet<Long>()
        rejected.mapNotNullTo(deleteIds) { it.id.takeIf(existingById::containsKey) }
        existing.mapNotNullTo(deleteIds) { it.id.takeIf { id -> id !in allIds } }
        dao.applySync(upserts, deleteIds.toList())
        rescanRenamed(lazyOf(existingById), upserts, changedRows)
        return successOf(existing, upserts, deleteIds.size, full = false)
    }

    private fun successOf(existing: List<SongEntity>, upserts: List<SongEntity>, removed: Int, full: Boolean): SyncResult {
        val existingIds = existing.mapTo(HashSet(existing.size)) { it.id }
        val added = upserts.count { it.id !in existingIds }
        return SyncResult.Success(added, upserts.size - added, removed, full)
    }

    /**
     * MediaProvider updates the name and path of a renamed or moved file but does not rescan it, so
     * the title it derived from the old name stays stale. Ask the system to rescan such files, in one request.
     * Runs after Room holds the new name, so the sync that MediaStore's own update triggers sees
     * no name change and does not rescan again. A slow or failing scan never fails the sync.
     */
    private suspend fun rescanRenamed(
        existingById: Lazy<Map<Long, SongEntity>>,
        changed: List<SongEntity>,
        rows: List<MediaStoreSong>,
    ) {
        // Only the rows that changed can be renamed; the full-library map is built just then.
        if (changed.isEmpty()) return
        val renamedIds = changed.mapNotNullTo(HashSet()) { song ->
            val old = existingById.value[song.id] ?: return@mapNotNullTo null
            song.id.takeIf { old.displayName != song.displayName || old.relativePath != song.relativePath }
        }
        if (renamedIds.isEmpty()) return
        val paths = rows.filter { it.id in renamedIds }.mapNotNull { it.dataPath?.takeIf(String::isNotBlank) }
        if (paths.isEmpty()) return
        try {
            val timeoutMs = TagEditCoordinator.rescanTimeoutMs(paths.size)
            if (withTimeoutOrNull(timeoutMs) { rescanner.rescanAndWait(paths) } == null) {
                Log.w(TAG, "Rescan of ${paths.size} renamed songs did not finish in $timeoutMs ms")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Rescan request for ${paths.size} renamed songs failed", e)
        }
    }

    /** Debug builds only: names every row the filter leaves out and why, to explain a smaller library than expected. */
    private fun logRejected(rejected: List<SongEntity>, filter: LibraryFilter) {
        if (!BuildConfig.DEBUG) return
        for (song in rejected) {
            Log.d(TAG, "Filtered out song ${song.id} ${song.relativePath}${song.displayName}: ${filter.rejectionReason(song)}")
        }
    }

    private companion object {
        const val TAG = "LibrarySync"
    }
}
