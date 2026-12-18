package com.thelukez.unsalted.data.mediastore

import com.thelukez.unsalted.data.db.SongEntity

data class SyncDiff(val upserts: List<SongEntity>, val deleteIds: List<Long>)

/** Upserts songs that are new or changed; deletes ids no longer present. Keeps [incoming] order. */
fun computeSyncDiff(existing: List<SongEntity>, incoming: List<SongEntity>): SyncDiff {
    val existingById = existing.associateBy { it.id }
    val incomingIds = incoming.mapTo(HashSet(incoming.size)) { it.id }
    return SyncDiff(
        upserts = incoming.filter { existingById[it.id] != it },
        deleteIds = existing.map { it.id }.filter { it !in incomingIds },
    )
}
