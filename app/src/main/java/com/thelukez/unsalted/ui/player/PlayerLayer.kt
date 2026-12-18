package com.thelukez.unsalted.ui.player

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.unsalted.R
import com.thelukez.unsalted.playback.AudioEffectSession
import com.thelukez.unsalted.ui.components.LocalEditTags
import com.thelukez.unsalted.ui.components.shareSong
import com.thelukez.unsalted.ui.playlist.rememberAddToPlaylist
import com.thelukez.unsalted.ui.theme.LocalPlayerBehindBars
import com.thelukez.unsalted.ui.theme.barsOverPlayer
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class PlayerSheetValue { Collapsed, Expanded }

private val SheetStateSaver = Saver<AnchoredDraggableState<PlayerSheetValue>, Boolean>(
    save = { it.currentValue == PlayerSheetValue.Expanded },
    restore = {
        AnchoredDraggableState(if (it) PlayerSheetValue.Expanded else PlayerSheetValue.Collapsed)
    },
)

/**
 * Full-size overlay above the navigation host. Collapsed, a [MiniPlayer] docks above the
 * navigation bar; swipe it up (or tap it) to expand, swipe down anywhere on Now Playing or
 * press back to collapse. Draws nothing while no song is loaded.
 *
 * [bottomBarHeight] is the height of a screen bottom bar under the mini-player (the Library tabs,
 * navigation bar included), 0 for none: collapsed, the mini-player docks on top of it and leaves it visible.
 *
 * [onOpenAlbum] and [onOpenArtist] serve the Now Playing sheet's Go to album / Go to artist rows.
 */
@Composable
fun PlayerLayer(
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
    bottomBarHeight: Dp = 0.dp,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    if (!uiState.isVisible) return
    val positionMs by viewModel.positionMs.collectAsStateWithLifecycle()
    val audioSessionId by viewModel.audioSessionId.collectAsStateWithLifecycle()
    val sleepRemainingMs by viewModel.sleepRemainingMs.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        NowPlayingActions(
            onTogglePlayPause = viewModel::togglePlayPause,
            onNext = viewModel::next,
            onPrevious = viewModel::previous,
            onSeekTo = viewModel::seekTo,
            onToggleShuffle = viewModel::toggleShuffle,
            onCycleRepeat = viewModel::cycleRepeat,
            onToggleFavorite = viewModel::toggleFavorite,
        )
    }
    val sleepActions = remember(viewModel) {
        SleepTimerActions(
            onStartMinutes = viewModel::startSleepTimer,
            onStartEndOfTrack = viewModel::startSleepTimerEndOfTrack,
            onCancel = viewModel::cancelSleepTimer,
        )
    }
    PlayerSheet(
        uiState = uiState,
        positionMs = { positionMs },
        sleepRemainingMs = { sleepRemainingMs },
        actions = actions,
        sleepActions = sleepActions,
        audioSessionId = { audioSessionId },
        onClearUserQueue = viewModel::clearUserQueue,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist,
        bottomBarHeight = bottomBarHeight,
        modifier = modifier,
    )
}

/**
 * Opens the phone's own equalizer for Unsalted's audio session; a toast when the phone has none.
 * [launch] must start the panel for a result: the AOSP equalizer (MusicFX) finishes at once when it
 * has no calling package, which is only set for activities started for a result.
 */
internal fun openPhoneEqualizer(context: Context, sessionId: Int?, launch: (Intent) -> Unit) {
    try {
        launch(AudioEffectSession.panelIntent(context.packageName, sessionId))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.equalizer_unavailable, Toast.LENGTH_SHORT).show()
    } catch (e: SecurityException) {
        Log.w("PlayerLayer", "Not allowed to open the phone's equalizer", e)
        Toast.makeText(context, R.string.equalizer_failed, Toast.LENGTH_SHORT).show()
    } catch (e: RuntimeException) {
        Log.w("PlayerLayer", "Could not open the phone's equalizer", e)
        Toast.makeText(context, R.string.equalizer_unavailable, Toast.LENGTH_SHORT).show()
    }
}

/**
 * Tells the activity which system bars are over the player. The player is dark in every theme, so the bar icons
 * must be light there: the status bar once the sheet is more than half open, and the navigation bar then too, or
 * while the mini-player is docked on it ([dockCoversNavigationBar]; with a screen bottom bar the bar covers it).
 * The queue follows the theme, so over the light queue ([showQueue] in a light theme) the icons are dark again.
 */
@Composable
private fun PlayerBarIcons(progress: () -> Float, dockCoversNavigationBar: Boolean, showQueue: Boolean) {
    val behind = LocalPlayerBehindBars.current ?: return
    val lightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    LaunchedEffect(behind, dockCoversNavigationBar, showQueue, lightTheme) {
        snapshotFlow { progress() > 0.5f }.collect { expanded ->
            val bars = barsOverPlayer(expanded, showQueue, lightTheme, dockCoversNavigationBar)
            behind.statusBar = bars.statusBar
            behind.navigationBar = bars.navigationBar
        }
    }
    DisposableEffect(behind) {
        onDispose {
            behind.statusBar = false
            behind.navigationBar = false
        }
    }
}

@Composable
private fun PlayerSheet(
    uiState: PlayerUiState,
    positionMs: () -> Long,
    sleepRemainingMs: () -> Long?,
    actions: NowPlayingActions,
    sleepActions: SleepTimerActions,
    audioSessionId: () -> Int?,
    onClearUserQueue: () -> Boolean,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    bottomBarHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The result is ignored; the launcher only makes the activity a for-result start.
    val equalizerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    val sheetState = rememberSaveable(saver = SheetStateSaver) { AnchoredDraggableState(PlayerSheetValue.Collapsed) }
    var showOptions by rememberSaveable { mutableStateOf(false) }
    var showSleepTimer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    val background by animateColorAsState(Color(uiState.backgroundArgb), label = "playerBackground")
    // With a screen bottom bar (the Library tabs) the mini-player docks on top of it; the bar already
    // covers the navigation bar.
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockHeight = MiniPlayerHeight + maxOf(bottomBarHeight, navigationBarHeight)
    val addToPlaylist = rememberAddToPlaylist()
    val editTags = LocalEditTags.current

    fun collapse() {
        scope.launch { sheetState.animateTo(PlayerSheetValue.Collapsed) }
    }

    BackHandler(enabled = sheetState.currentValue == PlayerSheetValue.Expanded) { collapse() }
    // Registered after the collapse handler, so back closes the queue first.
    BackHandler(enabled = showQueue) { showQueue = false }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val collapsedOffsetPx = constraints.maxHeight - with(density) { dockHeight.toPx() }
        val anchors = remember(collapsedOffsetPx) {
            DraggableAnchors {
                PlayerSheetValue.Collapsed at collapsedOffsetPx
                PlayerSheetValue.Expanded at 0f
            }
        }
        SideEffect { sheetState.updateAnchors(anchors) }

        // 0 collapsed, 1 expanded. Measured against the anchors the sheet state holds, not against
        // collapsedOffsetPx: while the dock moves (Library tab bar), a new collapsedOffsetPx is composed
        // before SideEffect snaps the offset to it, and the stale offset would read as a partly open sheet.
        fun progress(): Float = sheetProgress(
            offset = sheetState.offset,
            collapsedAnchor = sheetState.anchors.positionOf(PlayerSheetValue.Collapsed),
            expanded = sheetState.currentValue == PlayerSheetValue.Expanded,
        )
        // The mini-player and Now Playing cross-fade; each leaves composition once it is invisible.
        // progress() reads only snapshot state, so the derived states need no keys.
        val showMiniPlayer by remember { derivedStateOf { progress() < 1f } }
        val showNowPlaying by remember { derivedStateOf { progress() > 0f } }
        PlayerBarIcons(
            progress = ::progress,
            dockCoversNavigationBar = bottomBarHeight == 0.dp,
            showQueue = showQueue,
        )
        // The queue belongs to the expanded player; closing the player closes it too.
        LaunchedEffect(showNowPlaying) {
            if (!showNowPlaying) {
                showQueue = false
                // A drag that reached the Collapsed bound hid Now Playing without a release.
                sheetState.snapToCollapsedIfStale()
            }
        }

        // The sheet's own drag: the mini-player and, in landscape, the Now Playing artwork use it. The
        // rest of Now Playing reaches the sheet through the nested-scroll connection instead, so a
        // drag down anywhere collapses it while the scrolling content (large font) scrolls first.
        val flingBehavior = rememberSheetFlingBehavior(sheetState)
        val dragModifier = Modifier.anchoredDraggable(
            state = sheetState,
            orientation = Orientation.Vertical,
            flingBehavior = flingBehavior,
        )
        val settler = remember(sheetState, flingBehavior, scope) { SheetSettler(scope, sheetState, flingBehavior) }
        val wheel = remember { MouseWheelTracker() }
        val sheetScroll = remember(sheetState, settler, wheel) {
            sheetNestedScrollConnection(sheetState, isMouseWheel = { wheel.isWheeling }) { velocityY ->
                settler.settle(velocityY)
            }
        }

        // The pointer modifiers sit on the player itself (the mini-player, and Now Playing with the queue),
        // not on the full-screen Box: a pointerInput node is hit by every pointer in its bounds, which would
        // block the screen under the layer from all touches.
        // Collapsed, the sheet's part below the mini-player is cut off so the bottom bar under it shows;
        // it is uncovered gradually while the sheet expands, so Now Playing still fills the screen.
        val bottomBarPx = with(density) { bottomBarHeight.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(bottom = size.height - bottomBarPx * (1f - progress())) {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset {
                        val offset = sheetState.offset.takeUnless { it.isNaN() }
                            ?: if (progress() == 1f) 0f else collapsedOffsetPx
                        IntOffset(0, offset.roundToInt())
                    }
                    .background(background),
            ) {
                if (showMiniPlayer) {
                    MiniPlayer(
                        state = uiState,
                        backgroundColor = background,
                        positionMs = positionMs,
                        onTogglePlayPause = actions.onTogglePlayPause,
                        onClick = { scope.launch { sheetState.animateTo(PlayerSheetValue.Expanded) } },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .graphicsLayer { alpha = (1f - 2f * progress()).coerceIn(0f, 1f) }
                            .grabStopsSettle(settler)
                            .then(dragModifier),
                    )
                }
                if (showNowPlaying) {
                    Box(Modifier.fillMaxSize().trackMouseWheel(wheel).grabStopsSettle(settler)) {
                        NowPlayingScreen(
                            state = uiState,
                            backgroundColor = background,
                            positionMs = positionMs,
                            sleepRemainingMs = sleepRemainingMs,
                            actions = actions,
                            onCollapse = ::collapse,
                            onOpenQueue = { showQueue = true },
                            onOpenSheet = { showOptions = true },
                            onOpenSleepTimer = { showSleepTimer = true },
                            modifier = Modifier.graphicsLayer { alpha = (2f * progress() - 1f).coerceIn(0f, 1f) },
                            dragModifier = dragModifier,
                            nestedScrollConnection = sheetScroll,
                        )
                        if (showQueue) {
                            QueueScreen(onBack = { showQueue = false })
                        }
                    }
                }
            }
        }
    }

    if (showOptions) {
        val current = uiState.current
        NowPlayingSheet(
            onEqualizer = {
                showOptions = false
                openPhoneEqualizer(context, audioSessionId(), { equalizerLauncher.launch(it) })
            },
            onSleepTimer = {
                showOptions = false
                showSleepTimer = true
            },
            onAddToPlaylist = current?.let { item ->
                {
                    showOptions = false
                    addToPlaylist(listOf(item.songId))
                }
            },
            onEditTags = editTags?.let { edit ->
                current?.let { item ->
                    {
                        showOptions = false
                        // The editor opens behind the Now Playing sheet, so bring the sheet down first.
                        collapse()
                        edit(listOf(item.songId))
                    }
                }
            },
            onGoToAlbum = current?.let { item ->
                {
                    showOptions = false
                    collapse()
                    onOpenAlbum(item.albumId)
                }
            },
            onGoToArtist = current?.let { item ->
                {
                    showOptions = false
                    collapse()
                    onOpenArtist(item.artistKey)
                }
            },
            onShare = {
                showOptions = false
                current?.let { shareSong(context, it.songId, it.title) }
            },
            showClearQueue = uiState.hasQueuedSongs,
            onClearQueue = {
                showOptions = false
                if (onClearUserQueue()) {
                    Toast.makeText(context, R.string.user_queue_cleared, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showOptions = false },
        )
    }

    if (showSleepTimer) {
        SleepTimerSheet(
            timer = uiState.sleepTimer,
            remainingMs = sleepRemainingMs,
            actions = sleepActions,
            onDismiss = { showSleepTimer = false },
        )
    }
}
