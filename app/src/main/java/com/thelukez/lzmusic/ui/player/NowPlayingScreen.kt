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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.playback.PlayMode
import com.thelukez.lzmusic.domain.playback.SleepTimerState
import com.thelukez.lzmusic.ui.components.MarqueeText
import com.thelukez.lzmusic.ui.components.SongArtworkImage
import com.thelukez.lzmusic.ui.components.artistLabel
import com.thelukez.lzmusic.ui.theme.OnDark
import com.thelukez.lzmusic.ui.theme.OnDarkVariant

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
 * [dragModifier] is the sheet's collapse drag. It goes on everything except the seek bar, whose
 * drag only seeks: the top bar, the artwork, the title row, the gaps around them, and the region
 * from the playback controls down. While the content overflows and scrolls (large font, landscape)
 * the title row, the gap above the seek bar, the controls region and the landscape top bar give up
 * the drag so they can scroll; the portrait top bar, the gap above the artwork and the artwork keep
 * it, and the landscape artwork sits outside the scroll.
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
            modifier = artworkModifier.clip(RoundedCornerShape(12.dp)),
        )
    }
    val trackInfo: @Composable () -> Unit = {
        TrackInfoRow(
            title = current.title,
            artist = current.artist,
            isFavorite = state.isFavorite,
            onToggleFavorite = actions.onToggleFavorite,
        )
    }
    val seekBar: @Composable () -> Unit = {
        SeekBar(
            positionMs = positionMs,
            durationMs = state.durationMs,
            onSeekTo = actions.onSeekTo,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
    val playbackRegion: @Composable (Modifier) -> Unit = { regionModifier ->
        PlaybackRegion(
            isPlaying = state.isPlaying,
            playMode = state.playMode,
            actions = actions,
            onOpenQueue = onOpenQueue,
            modifier = regionModifier,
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
        // A drag node inside the scrolling column would win every vertical drag in its region, so
        // while the content overflows (large font, landscape) those regions scroll instead.
        val scrollAwareDrag = if (isContentScrollable(scrollState.maxValue)) Modifier else dragModifier
        if (isLandscapeLayout(maxWidth, maxHeight)) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f, matchHeightConstraintsFirst = true)
                        .padding(16.dp)
                        .then(dragModifier),
                ) {
                    artwork(Modifier.fillMaxSize())
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(scrollState),
                ) {
                    Column(modifier = Modifier.heightIn(min = screenHeight)) {
                        Column(modifier = scrollAwareDrag) {
                            topBar()
                            trackInfo()
                            Spacer(Modifier.height(8.dp))
                        }
                        Spacer(Modifier.weight(1f).then(scrollAwareDrag))
                        seekBar()
                        playbackRegion(scrollAwareDrag)
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                Column(modifier = Modifier.heightIn(min = screenHeight)) {
                    Column(modifier = dragModifier) { topBar() }
                    Spacer(Modifier.weight(1f).then(dragModifier))
                    artwork(
                        Modifier
                            .then(dragModifier)
                            .padding(horizontal = 24.dp)
                            .fillMaxWidth()
                            .aspectRatio(1f),
                    )
                    Column(modifier = scrollAwareDrag) {
                        Spacer(Modifier.height(24.dp))
                        trackInfo()
                        Spacer(Modifier.height(8.dp))
                    }
                    Spacer(Modifier.weight(1f).then(scrollAwareDrag))
                    seekBar()
                    playbackRegion(scrollAwareDrag)
                }
            }
        }
    }
}

/** Title and artist with the favorite heart. */
@Composable
private fun TrackInfoRow(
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
            )
            MarqueeText(
                text = artistLabel(artist),
                style = MaterialTheme.typography.titleMedium,
                color = OnDarkVariant,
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

/** Playback controls, then a compact tonal Queue button. The caller's [modifier] makes it a drag region. */
@Composable
private fun PlaybackRegion(
    isPlaying: Boolean,
    playMode: PlayMode,
    actions: NowPlayingActions,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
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
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = OnDark)
    }
}
