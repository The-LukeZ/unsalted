package com.thelukez.unsalted.data.mediastore

/** A MediaStore volume as it is now. [version] changes when MediaStore rebuilds its database. */
data class VolumeState(val name: String, val version: String, val generation: Long)

/** What a finished sync saw of one volume. */
data class VolumeMark(val version: String, val generation: Long)

/** What the last successful sync saw, plus the filter it applied. */
data class SyncState(val volumes: Map<String, VolumeMark>, val filterFingerprint: String)

sealed interface SyncPlan {
    data object Full : SyncPlan

    /** Re-read rows whose GENERATION_MODIFIED is at least the given generation, per volume. */
    data class Incremental(val sinceByVolume: Map<String, Long>) : SyncPlan
}

/**
 * Incremental only when nothing but song rows can have changed: same volumes, same MediaStore
 * versions and same filter as the last successful sync.
 */
fun decideSync(stored: SyncState?, current: List<VolumeState>, fingerprint: String, forceFull: Boolean): SyncPlan {
    if (forceFull || stored == null || stored.filterFingerprint != fingerprint) return SyncPlan.Full
    if (stored.volumes.keys != current.mapTo(HashSet()) { it.name }) return SyncPlan.Full
    if (current.any { stored.volumes.getValue(it.name).version != it.version }) return SyncPlan.Full
    return SyncPlan.Incremental(current.associate { it.name to stored.volumes.getValue(it.name).generation })
}

/** Equal for filters that accept the same songs, whatever the order or case of the folders. */
fun LibraryFilter.fingerprint(): String =
    "$minDurationMs|" + excludedFolders.map { it.lowercase() }.sorted().joinToString("\n")
