package com.thelukez.lzmusic.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class PlayerSheetValue { Collapsed, Expanded }

/**
 * Full-size overlay above the navigation host. Collapsed, a [MiniPlayer] docks above the
 * navigation bar; swipe it up (or tap it) to expand, swipe down or press back to collapse.
 * Draws nothing while no song is loaded.
 *
 * [onOpenAlbum] and [onOpenArtist] are for the expanded Now Playing screen (Task 7).
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun PlayerLayer(
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    if (!uiState.isVisible) return
    val positionMs by viewModel.positionMs.collectAsStateWithLifecycle()
    PlayerSheet(
        uiState = uiState,
        positionMs = { positionMs },
        onTogglePlayPause = viewModel::togglePlayPause,
        modifier = modifier,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerSheet(
    uiState: PlayerUiState,
    positionMs: () -> Long,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val sheetState = remember { AnchoredDraggableState(PlayerSheetValue.Collapsed) }
    val background by animateColorAsState(Color(uiState.backgroundArgb), label = "playerBackground")
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackHandler(enabled = sheetState.currentValue == PlayerSheetValue.Expanded) {
        scope.launch { sheetState.animateTo(PlayerSheetValue.Collapsed) }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val collapsedOffsetPx = constraints.maxHeight - with(density) { (MiniPlayerHeight + navBarBottom).toPx() }
        val anchors = remember(collapsedOffsetPx) {
            DraggableAnchors {
                PlayerSheetValue.Collapsed at collapsedOffsetPx
                PlayerSheetValue.Expanded at 0f
            }
        }
        SideEffect { sheetState.updateAnchors(anchors) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, sheetState.offset.takeUnless { it.isNaN() }?.roundToInt() ?: collapsedOffsetPx.roundToInt()) }
                .anchoredDraggable(
                    state = sheetState,
                    orientation = Orientation.Vertical,
                    flingBehavior = AnchoredDraggableDefaults.flingBehavior(sheetState, positionalThreshold = { it * 0.5f }),
                )
                .background(background),
        ) {
            // Task 7 puts the Now Playing screen here; until then the sheet shows the mini-player.
            MiniPlayer(
                state = uiState,
                backgroundColor = background,
                positionMs = positionMs,
                onTogglePlayPause = onTogglePlayPause,
                onClick = { scope.launch { sheetState.animateTo(PlayerSheetValue.Expanded) } },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}
