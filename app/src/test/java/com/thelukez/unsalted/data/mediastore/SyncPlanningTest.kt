package com.thelukez.unsalted.data.mediastore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SyncPlanningTest {
    private val vol = VolumeState("external_primary", "v1", 50)
    private val stored = SyncState(mapOf("external_primary" to VolumeMark("v1", 40)), "fp")

    @Test fun firstRunIsFull() = assertEquals(SyncPlan.Full, decideSync(null, listOf(vol), "fp", forceFull = false))

    @Test fun sameStateIsIncrementalFromStoredGeneration() =
        assertEquals(SyncPlan.Incremental(mapOf("external_primary" to 40L)), decideSync(stored, listOf(vol), "fp", false))

    @Test fun versionChangeIsFull() =
        assertEquals(SyncPlan.Full, decideSync(stored, listOf(vol.copy(version = "v2")), "fp", false))

    @Test fun volumeSetChangeIsFull() =
        assertEquals(SyncPlan.Full, decideSync(stored, listOf(vol, VolumeState("1234-abcd", "x", 1)), "fp", false))

    @Test fun filterChangeIsFull() = assertEquals(SyncPlan.Full, decideSync(stored, listOf(vol), "other", false))

    @Test fun forcedIsFull() = assertEquals(SyncPlan.Full, decideSync(stored, listOf(vol), "fp", forceFull = true))

    @Test fun fingerprintIgnoresFolderOrderAndCase() = assertEquals(
        LibraryFilter(excludedFolders = setOf("A/", "b/")).fingerprint(),
        LibraryFilter(excludedFolders = setOf("B/", "a/")).fingerprint(),
    )

    @Test fun fingerprintChangesWithMinDuration() = assertNotEquals(
        LibraryFilter(minDurationMs = 30_000).fingerprint(),
        LibraryFilter(minDurationMs = 60_000).fingerprint(),
    )
}
