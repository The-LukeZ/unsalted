package com.thelukez.unsalted.data.mediastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SyncStateStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.dataStore() =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tmp.root, "sync.preferences_pb") }

    @Test fun emptyStoreReadsNull() = runTest {
        assertNull(SyncStateStore(dataStore()).read())
    }

    @Test fun writtenStateRoundTrips() = runTest {
        val store = SyncStateStore(dataStore())
        val state = SyncState(
            mapOf("external_primary" to VolumeMark("v1", 40), "1234-abcd" to VolumeMark("v7", 3)),
            "30000|a/\nb/",
        )
        store.write(state)
        assertEquals(state, store.read())
    }

    @Test fun unparsableVolumeEntryReadsNull() = runTest {
        val ds = dataStore()
        ds.edit {
            it[stringSetPreferencesKey("sync_volumes")] = setOf("external_primary\tv1\tnot-a-number")
            it[stringPreferencesKey("sync_filter")] = "fp"
        }
        assertNull(SyncStateStore(ds).read())
    }

    @Test fun missingFilterReadsNull() = runTest {
        val ds = dataStore()
        ds.edit { it[stringSetPreferencesKey("sync_volumes")] = setOf("external_primary\tv1\t5") }
        assertNull(SyncStateStore(ds).read())
    }
}
