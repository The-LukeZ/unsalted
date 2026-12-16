package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.playback.PlayMode
import com.thelukez.lzmusic.domain.playback.SleepTimerState
import com.thelukez.lzmusic.ui.components.MarqueeText
import com.thelukez.lzmusic.ui.components.SongArtworkImage
import com.thelukez.lzmusic.ui.components.artistLabel
import com.thelukez.lzmusic.ui.theme.OnDark
import com.thelukez.lzmusic.ui.theme.OnDarkVariant

/** Test tag of the artwork, both layouts. */
internal const val ARTWORK_TAG = "nowPlayingArtwork"

/** Everything the Now Playing screen can ask the player to do; bound to [PlayerViewModel]. */
data class NowPlayingActions(
    val onTogglePlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onToggleFavorite: () -> Unit,
)

/**
 * The expanded player, in a portrait column or, when wider than tall, a landscape row (see
 * [isLandscapeLayout]). Both layouts use the same pieces and actions.
 *
 * The controls sit low: free height is split between a gap above the artwork and a gap between the
 * title row and the seek bar, and Queue comes last with a 16 dp margin below it.
 *
 * A vertical drag anywhere on the screen collapses the sheet. [nestedScrollConnection] is the sheet's
 * connection: it sits above the scrolling column, so the content scrolls first (when a large font
 * makes it overflow) and the rest of a downward drag, from the content's top, pulls the sheet down.
 * The seek bar only reacts to horizontal drags, so a vertical drag that starts on it collapses too.
 * [dragModifier] is the sheet's own drag; it stays only on the landscape artwork, which sits outside
 * the scroll.
 * [backgroundColor] is the animated album color, so the gradient fades on song change.
 * [positionMs] is read inside the seek bar only, [sleepRemainingMs] inside the sleep-timer indicator only.
 */
@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    backgroundColor: Color,
    positionMs: () -> Long,
    sleepRemainingMs: () -> Long?,
    actions: NowPlayingActions,
    onCollapse: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSheet: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
    dragModifier: Modifier = Modifier,
    nestedScrollConnection: NestedScrollConnection? = null,
) {
    val current = state.current ?: return
    val gradient = Brush.verticalGradient(
        listOf(backgroundColor, MaterialTheme.colorScheme.background),
    )
    val topBar: @Composable () -> Unit = {
        TopBar(
            sleepTimer = state.sleepTimer,
            sleepRemainingMs = sleepRemainingMs,
            onCollapse = onCollapse,
            onOpenSheet = onOpenSheet,
            onOpenSleepTimer = onOpenSleepTimer,
        )
    }
    val artwork: @Composable (Modifier) -> Unit = { artworkModifier ->
        SongArtworkImage(
            songId = current.songId,
            contentDescription = null,
            modifier = artworkModifier.clip(RoundedCornerShape(12.dp)).testTag(ARTWORK_TAG),
        )
    }
    val trackInfo: @Composable () -> Unit = {
        TrackInfoRow(
            songId = current.songId,
            title = current.title,
            artist = current.artist,
            isFavorite = state.isFavorite,
            onToggleFavorite = actions.onToggleFavorite,
        )
    }
    val seekBar: @Composable () -> Unit = {
        // 95 % of the width inside the 8 dp padding, centered. Both layouts use this slot.
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SeekBar(
                positionMs = positionMs,
                durationMs = state.durationMs,
                onSeekTo = actions.onSeekTo,
                modifier = Modifier.padding(horizontal = 8.dp).fillMaxWidth(0.95f),
            )
        }
    }
    val playbackRegion: @Composable () -> Unit = {
        PlaybackRegion(
            isPlaying = state.isPlaying,
            playMode = state.playMode,
            actions = actions,
            onOpenQueue = onOpenQueue,
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(gradient)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
    ) {
        // The content is at least screen high, so the drag region reaches the bottom edge, and
        // scrolls when a large font size makes it taller.
        val screenHeight = maxHeight
        val scrollState = rememberScrollState()
        // Above the scrolling column, so its scroll offers the leftover drag to the sheet.
        val sheetScroll = if (nestedScrollConnection != null) Modifier.nestedScroll(nestedScrollConnection) else Modifier
        if (isLandscapeLayout(maxWidth, maxHeight)) {
            val artworkSide = landscapeArtworkSide(maxWidth, maxHeight)
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(artworkSide)
                        .then(dragModifier)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    artwork(Modifier.fillMaxWidth().aspectRatio(1f))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(sheetScroll)
                        .verticalScroll(scrollState),
                ) {
                    Column(modifier = Modifier.heightIn(min = screenHeight)) {
                        topBar()
                        trackInfo()
                        Spacer(Modifier.height(8.dp))
                        Spacer(Modifier.weight(1f))
                        seekBar()
                        playbackRegion()
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().then(sheetScroll).verticalScroll(scrollState)) {
                Column(modifier = Modifier.heightIn(min = screenHeight)) {
                    topBar()
                    Spacer(Modifier.weight(1f))
                    artwork(
                        Modifier
                            .padding(horizontal = 24.dp)
                            .fillMaxWidth()
                            .aspectRatio(1f),
                    )
                    Spacer(Modifier.height(24.dp))
                    trackInfo()
                    Spacer(Modifier.height(8.dp))
                    Spacer(Modifier.weight(1f))
                    seekBar()
                    playbackRegion()
                }
            }
        }
    }
}

/** Title and artist with the favorite heart. */
@Composable
private fun TrackInfoRow(
    songId: Long,
    title: String,
    artist: String?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            MarqueeText(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = OnDark,
                key = songId,
            )
            MarqueeText(
                text = artistLabel(artist),
                style = MaterialTheme.typography.titleMedium,
                color = OnDarkVariant,
                key = songId,
            )
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                painter = painterResource(
                    if (isFavorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border,
                ),
                contentDescription = stringResource(
                    if (isFavorite) R.string.button_remove_from_favorites else R.string.button_add_to_favorites,
                ),
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else OnDark,
            )
        }
    }
}

/** Playback controls, then a compact tonal Queue button. */
@Composable
private fun PlaybackRegion(
    isPlaying: Boolean,
    playMode: PlayMode,
    actions: NowPlayingActions,
    onOpenQueue: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        PlayerControls(
            isPlaying = isPlaying,
            playMode = playMode,
            actions = actions,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(
            onClick = onOpenQueue,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = OnDark.copy(alpha = 0.12f),
                contentColor = OnDark,
            ),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Icon(painter = painterResource(R.drawable.ic_queue_music), contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.queue))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TopBar(
    sleepTimer: SleepTimerState,
    sleepRemainingMs: () -> Long?,
    onCollapse: () -> Unit,
    onOpenSheet: () -> Unit,
    onOpenSleepTimer: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = onCollapse) {
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = stringResource(R.string.collapse_player),
                tint = OnDark,
            )
        }
        Spacer(Modifier.weight(1f))
        if (sleepTimer != SleepTimerState.Off) {
            SleepTimerIndicator(sleepTimer, sleepRemainingMs, onClick = onOpenSleepTimer)
        }
        IconButton(onClick = onOpenSheet) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options),
                tint = OnDark,
            )
        }
    }
}

/** Timer icon and time left (or "End of track"); tapping it opens the sleep timer sheet. */
@Composable
private fun SleepTimerIndicator(
    timer: SleepTimerState,
    remainingMs: () -> Long?,
    onClick: () -> Unit,
) {
    val label = if (timer is SleepTimerState.Until) {
        formatRemaining(remainingMs() ?: 0)
    } else {
        stringResource(R.string.sleep_indicator_end_of_track)
    }
    val description = if (timer is SleepTimerState.Until) {
        stringResource(R.string.sleep_indicator_description, label)
    } else {
        stringResource(R.string.sleep_indicator_description_end_of_track)
    }
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painter = painterResource(R.drawable.ic_timer), contentDescription = null, tint = OnDark)
        Spacer(Modifier.size(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = OnDark,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
