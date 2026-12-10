package com.thelukez.lzmusic.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.thelukez.lzmusic.data.mediastore.LibraryFilter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.repo(): SettingsRepository {
        val file = File(tmp.root, "t.preferences_pb")
        return SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { file })
    }

    @Test fun defaultsWhenEmpty() = runTest { assertEquals(LibraryFilter(), repo().libraryFilter.first()) }

    @Test fun persistsValues() = runTest {
        val repo = repo()
        repo.setMinTrackLengthMs(10_000)
        repo.setExcludedFolders(setOf("Ringtones/"))
        assertEquals(LibraryFilter(10_000, setOf("Ringtones/")), repo.libraryFilter.first())
    }
}
