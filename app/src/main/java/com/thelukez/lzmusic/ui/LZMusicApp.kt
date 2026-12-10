package com.thelukez.lzmusic.ui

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
import com.thelukez.lzmusic.ui.detail.AlbumDetailScreen
import com.thelukez.lzmusic.ui.detail.ArtistDetailScreen
import com.thelukez.lzmusic.ui.detail.FolderScreen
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
            entry<AlbumRoute> { route ->
                AlbumDetailScreen(
                    albumId = route.albumId,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenArtist = { backStack.add(ArtistRoute(it)) },
                )
            }
            entry<ArtistRoute> { route ->
                ArtistDetailScreen(
                    artistKey = route.artistKey,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenAlbum = { backStack.add(AlbumRoute(it)) },
                )
            }
            entry<FolderRoute> { route ->
                FolderScreen(
                    path = route.path,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenFolder = { backStack.add(FolderRoute(it)) },
                )
            }
        },
    )
}
