package com.thelukez.unsalted.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.thelukez.unsalted.ui.components.LocalNowPlaying
import com.thelukez.unsalted.ui.components.NowPlayingMarker
import com.thelukez.unsalted.ui.components.ProvideEditTags
import com.thelukez.unsalted.ui.components.ProvideFavoriteToggle
import com.thelukez.unsalted.ui.detail.AlbumDetailScreen
import com.thelukez.unsalted.ui.detail.ArtistDetailScreen
import com.thelukez.unsalted.ui.detail.FolderScreen
import com.thelukez.unsalted.ui.library.LibraryScreen
import com.thelukez.unsalted.ui.licenses.LicensesScreen
import com.thelukez.unsalted.ui.navigation.AlbumRoute
import com.thelukez.unsalted.ui.navigation.ArtistRoute
import com.thelukez.unsalted.ui.navigation.FolderRoute
import com.thelukez.unsalted.ui.navigation.LibraryRoute
import com.thelukez.unsalted.ui.navigation.LicensesRoute
import com.thelukez.unsalted.ui.navigation.PlaylistRoute
import com.thelukez.unsalted.ui.navigation.SearchRoute
import com.thelukez.unsalted.ui.navigation.SettingsRoute
import com.thelukez.unsalted.ui.navigation.TagEditorRoute
import com.thelukez.unsalted.ui.navigation.openTagEditorIfNotOpen
import com.thelukez.unsalted.ui.navigation.popAboveRoot
import com.thelukez.unsalted.ui.navigation.popIfTop
import com.thelukez.unsalted.ui.permission.AudioPermissionState
import com.thelukez.unsalted.ui.permission.PermissionScreen
import com.thelukez.unsalted.ui.permission.rememberAudioPermission
import com.thelukez.unsalted.ui.player.MiniPlayerHeight
import com.thelukez.unsalted.ui.player.PlayerLayer
import com.thelukez.unsalted.ui.player.PlayerViewModel
import com.thelukez.unsalted.ui.player.miniPlayerDockHeight
import com.thelukez.unsalted.ui.playlist.PlaylistDetailScreen
import com.thelukez.unsalted.ui.search.SearchScreen
import com.thelukez.unsalted.ui.settings.SettingsScreen
import com.thelukez.unsalted.ui.tags.TagBatchDialogs
import com.thelukez.unsalted.ui.tags.TagEditorScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** App root: audio permission gate, then the navigation host. Each screen draws its own Scaffold. */
@Composable
fun UnsaltedApp() {
    val permission = rememberAudioPermission()
    if (permission.state == AudioPermissionState.Granted) {
        // One favorites toggle for every song options sheet below.
        ProvideFavoriteToggle { LibraryNavHost() }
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
    // One "Edit tags" entry for every sheet and selection bar; the editor opens on top of the current screen.
    ProvideEditTags(openEditor = { backStack.openTagEditorIfNotOpen(it) }) {
        LibraryNavDisplay(backStack)
    }
}

@Composable
private fun LibraryNavDisplay(backStack: NavBackStack<NavKey>) {
    // Same activity-scoped instance as the one in PlayerLayer.
    val playerViewModel: PlayerViewModel = hiltViewModel()
    // Only visibility matters here; the rest of the player state would recompose the nav host.
    val playerVisible by remember(playerViewModel) {
        playerViewModel.uiState.map { it.isVisible }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = playerViewModel.uiState.value.isVisible)
    // The playing song for the song rows. The State itself is provided, never its value, so a song change
    // recomposes only the rows whose highlight changes, not this nav host.
    val nowPlaying = remember(playerViewModel) {
        playerViewModel.uiState.map { NowPlayingMarker(it.current?.songId, it.isPlaying) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = NowPlayingMarker())
    // Lists end above the mini-player, which replaces the navigation bar inset while it shows.
    // The State is passed on unread: reading it here would recompose this whole nav host on every frame of the animation.
    val bottomInset = animateDpAsState(
        targetValue = if (playerVisible) miniPlayerDockHeight() else 0.dp,
        label = "playerBottomInset",
    )
    // The Library draws its tab bar at the very bottom and leaves this much room above it for the mini-player.
    val libraryMiniPlayerSpace by animateDpAsState(
        targetValue = if (playerVisible) MiniPlayerHeight else 0.dp,
        label = "libraryMiniPlayerSpace",
    )
    // While the Library is on top, the mini-player docks on its tab bar instead of the screen bottom.
    var libraryBarHeight by remember { mutableStateOf(0.dp) }
    val libraryOnTop = backStack.lastOrNull() == LibraryRoute
    val playerBottomBar by animateDpAsState(
        targetValue = if (libraryOnTop) libraryBarHeight else 0.dp,
        label = "playerBottomBar",
    )
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalNowPlaying provides nowPlaying) {
            NavDisplay(
                backStack = backStack,
                // Never pops the root: with only the Library left, NavDisplay lets the back press leave the app.
                onBack = { backStack.popAboveRoot() },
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
                            onOpenPlaylist = { backStack.add(PlaylistRoute(it)) },
                            onOpenSearch = { backStack.add(SearchRoute) },
                            onOpenSettings = { backStack.add(SettingsRoute) },
                            miniPlayerSpace = libraryMiniPlayerSpace,
                            onBottomBarHeightChange = { libraryBarHeight = it },
                        )
                    }
                    // Each screen closes only its own entry, so a repeated or late close (the back arrow tapped again
                    // while the screen slides out, a "playlist deleted" event) cannot pop another screen or the root.
                    entry<SearchRoute> {
                        AbovePlayer(bottomInset::value) {
                            SearchScreen(
                                onBack = { backStack.popIfTop(SearchRoute) },
                                onOpenAlbum = { backStack.add(AlbumRoute(it)) },
                                onOpenArtist = { backStack.add(ArtistRoute(it)) },
                            )
                        }
                    }
                    entry<SettingsRoute> {
                        AbovePlayer(bottomInset::value) {
                            SettingsScreen(
                                onBack = { backStack.popIfTop(SettingsRoute) },
                                onOpenLicenses = { backStack.add(LicensesRoute) },
                            )
                        }
                    }
                    entry<LicensesRoute> {
                        AbovePlayer(bottomInset::value) {
                            LicensesScreen(onBack = { backStack.popIfTop(LicensesRoute) })
                        }
                    }
                    entry<AlbumRoute> { route ->
                        AbovePlayer(bottomInset::value) {
                            AlbumDetailScreen(
                                albumId = route.albumId,
                                onBack = { backStack.popIfTop(route) },
                                onOpenArtist = { backStack.add(ArtistRoute(it)) },
                            )
                        }
                    }
                    entry<ArtistRoute> { route ->
                        AbovePlayer(bottomInset::value) {
                            ArtistDetailScreen(
                                artistKey = route.artistKey,
                                onBack = { backStack.popIfTop(route) },
                                onOpenAlbum = { backStack.add(AlbumRoute(it)) },
                            )
                        }
                    }
                    entry<PlaylistRoute> { route ->
                        AbovePlayer(bottomInset::value) {
                            PlaylistDetailScreen(
                                key = route.key,
                                onBack = { backStack.popIfTop(route) },
                                onOpenAlbum = { backStack.add(AlbumRoute(it)) },
                                onOpenArtist = { backStack.add(ArtistRoute(it)) },
                            )
                        }
                    }
                    entry<FolderRoute> { route ->
                        AbovePlayer(bottomInset::value) {
                            FolderScreen(
                                path = route.path,
                                onBack = { backStack.popIfTop(route) },
                                onOpenFolder = { backStack.add(FolderRoute(it)) },
                                onOpenAlbum = { backStack.add(AlbumRoute(it)) },
                                onOpenArtist = { backStack.add(ArtistRoute(it)) },
                            )
                        }
                    }
                    entry<TagEditorRoute> { route ->
                        AbovePlayer(bottomInset::value) {
                            TagEditorScreen(draftKey = route.draftKey, onBack = { backStack.popIfTop(route) })
                        }
                    }
                },
            )
        }
        // Under the player layer, so the expanded Now Playing sheet covers the progress banner.
        TagBatchDialogs(playerVisible = playerVisible, bottomBarHeight = playerBottomBar)
        PlayerLayer(
            onOpenAlbum = { backStack.add(AlbumRoute(it)) },
            onOpenArtist = { backStack.add(ArtistRoute(it)) },
            bottomBarHeight = playerBottomBar,
        )
    }
}

/**
 * A screen whose lists end above the docked mini-player at the very bottom ([bottomInset], 0 without one).
 * [bottomInset] is read while the screen is laid out, so an animated value resizes the screen on each frame
 * without composing it, or the nav host around it, again.
 */
@Composable
internal fun AbovePlayer(bottomInset: () -> Dp, content: @Composable () -> Unit) {
    val insets = remember(bottomInset) { BottomInsets(bottomInset) }
    Box(
        Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val inset = bottomInset().roundToPx()
                val placeable = measurable.measure(constraints.offset(vertical = -inset))
                layout(
                    constraints.constrainWidth(placeable.width),
                    constraints.constrainHeight(placeable.height + inset),
                ) { placeable.place(0, 0) }
            }
            .consumeWindowInsets(insets),
    ) {
        content()
    }
}

/** Only a bottom inset, read from [bottom] each time it is asked for (while measuring). */
private class BottomInsets(private val bottom: () -> Dp) : WindowInsets {
    override fun getBottom(density: Density): Int = with(density) { bottom().roundToPx() }
    override fun getTop(density: Density): Int = 0
    override fun getLeft(density: Density, layoutDirection: LayoutDirection): Int = 0
    override fun getRight(density: Density, layoutDirection: LayoutDirection): Int = 0
}
