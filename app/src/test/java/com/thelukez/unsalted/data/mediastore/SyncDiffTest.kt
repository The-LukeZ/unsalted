package com.thelukez.unsalted.data.mediastore

import com.thelukez.unsalted.testing.songEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncDiffTest {
    @Test fun unchangedSongsAreNotUpserted() {
        val a = songEntity(1)
        val d = computeSyncDiff(listOf(a), listOf(a))
        assertTrue(d.upserts.isEmpty())
        assertTrue(d.deleteIds.isEmpty())
    }

    @Test fun newChangedAndRemoved() {
        val d = computeSyncDiff(
            listOf(songEntity(1), songEntity(2)),
            listOf(songEntity(1, title = "New"), songEntity(3)),
        )
        assertEquals(listOf(1L, 3L), d.upserts.map { it.id })
        assertEquals(listOf(2L), d.deleteIds)
    }
}
