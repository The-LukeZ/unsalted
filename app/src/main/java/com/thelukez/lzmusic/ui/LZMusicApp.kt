package com.thelukez.lzmusic.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.thelukez.lzmusic.ui.library.LibraryScreen
import com.thelukez.lzmusic.ui.navigation.AlbumRoute
import com.thelukez.lzmusic.ui.navigation.ArtistRoute
import com.thelukez.lzmusic.ui.navigation.FolderRoute
import com.thelukez.lzmusic.ui.navigation.LibraryRoute
import com.thelukez.lzmusic.ui.permission.AudioPermissionState
import com.thelukez.lzmusic.ui.permission.PermissionScreen
import com.thelukez.lzmusic.ui.permission.rememberAudioPermission

/** App root: audio permission gate, then the navigation host. Each screen draws its own Scaffold. */
@Composable
fun LZMusicApp() {
    val permission = rememberAudioPermission()
    if (permission.state == AudioPermissionState.Granted) {
        LibraryNavHost()
    } else {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            PermissionScreen(
                state = permission.state,
                onRequest = permission::request,
                onOpenSettings = permission::openAppSettings,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

@Composable
private fun LibraryNavHost() {
    val backStack = rememberNavBackStack(LibraryRoute)
    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<LibraryRoute> {
                LibraryScreen(
                    onOpenAlbum = { backStack.add(AlbumRoute(it)) },
                    onOpenArtist = { backStack.add(ArtistRoute(it)) },
                    onOpenFolder = { backStack.add(FolderRoute(it)) },
                )
            }
            // Detail screens arrive in Task 11; until then these routes show an empty page.
            entry<AlbumRoute> { Box(Modifier.fillMaxSize()) }
            entry<ArtistRoute> { Box(Modifier.fillMaxSize()) }
            entry<FolderRoute> { Box(Modifier.fillMaxSize()) }
        },
    )
}
