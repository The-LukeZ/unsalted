package com.thelukez.lzmusic.ui.library

import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.testing.FakeLibraryRepository
import com.thelukez.lzmusic.testing.MainDispatcherRule
import com.thelukez.lzmusic.testing.song
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @Test fun requestsSyncOnceOnInit() {
        val repo = FakeLibraryRepository()
        LibraryViewModel(repo)
        assertEquals(1, repo.syncRequests)
    }

    @Test fun emptyStateHiddenWhileSyncing() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply { syncing.value = true }
        val vm = LibraryViewModel(repo)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showEmpty)
        repo.syncing.value = false
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showEmpty)
    }

    @Test fun exposesRepositoryLists() = runTest(main.dispatcher) {
        val repo = FakeLibraryRepository().apply {
            songsFlow.value = listOf(song(1))
            foldersFlow[""] = MutableStateFlow(listOf(Folder("Music/", "Music", 1)))
        }
        val vm = LibraryViewModel(repo)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.songs.size)
        assertEquals("Music", vm.uiState.value.rootFolders.single().name)
    }
}
