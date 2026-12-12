package com.thelukez.lzmusic.ui.playlist

import com.thelukez.lzmusic.data.repository.AddResult
import com.thelukez.lzmusic.data.repository.CreateResult
import com.thelukez.lzmusic.domain.PlaylistNameError
import com.thelukez.lzmusic.domain.model.PlaylistKey
import com.thelukez.lzmusic.testing.FakePlaylistRepository
import com.thelukez.lzmusic.testing.MainDispatcherRule
import com.thelukez.lzmusic.testing.song
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistPickerViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakePlaylistRepository(MutableStateFlow(listOf(song(1), song(2), song(3))))
    // Created inside the test: viewModelScope reads Dispatchers.Main when the ViewModel is built.
    private val vm by lazy { PlaylistPickerViewModel(repo) }

    @Test fun createAndAddAddsSongs() = runTest(main.dispatcher) {
        val r = vm.createAndAdd("Mix", listOf(1, 2)) as CreateResult.Created
        assertEquals(listOf(1L, 2L), repo.songs(r.key).first().map { it.id })
    }

    @Test fun duplicateNameAddsNothing() = runTest(main.dispatcher) {
        repo.create("Mix")
        assertEquals(CreateResult.Invalid(PlaylistNameError.Duplicate), vm.createAndAdd("mix", listOf(1)))
        assertEquals(emptyList<Long>(), repo.songs(PlaylistKey.User(1)).first().map { it.id })
    }

    @Test fun addReportsAddedAndAlreadyThere() = runTest(main.dispatcher) {
        val key = (repo.create("Mix") as CreateResult.Created).key
        vm.add(key, listOf(1))
        assertEquals(AddResult(added = 2, alreadyThere = 1), vm.add(key, listOf(1, 2, 2, 3, 1)))
    }

    @Test fun addToFavoritesHeartsTheSongs() = runTest(main.dispatcher) {
        assertEquals(AddResult(2, 0), vm.add(PlaylistKey.Favorites, listOf(1, 2)))
        assertEquals(setOf(1L, 2L), repo.songs(PlaylistKey.Favorites).first().map { it.id }.toSet())
    }

    @Test fun userPlaylistsAreSortedByNameIgnoringCase() = runTest(main.dispatcher) {
        repo.create("beta")
        repo.create("Alpha")
        repo.create("Gamma")
        val playlists = vm.userPlaylists.first { it.size == 3 }
        assertEquals(listOf("Alpha", "beta", "Gamma"), playlists.map { it.name })
    }
}
