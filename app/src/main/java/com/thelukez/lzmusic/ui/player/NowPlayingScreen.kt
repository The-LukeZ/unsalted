package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.playback.SleepTimerState
import com.thelukez.lzmusic.ui.components.ArtworkImage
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
 * The expanded player. The top bar and artwork form the drag handle for collapsing: [headerModifier]
 * goes on them alone, so the seek bar and the scrolling below never compete with the sheet drag.
 * The content scrolls when a large font size makes it taller than the screen.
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
    headerModifier: Modifier = Modifier,
) {
    val current = state.current ?: return
    val gradient = Brush.verticalGradient(
        listOf(backgroundColor, MaterialTheme.colorScheme.background),
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(gradient)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Column(modifier = headerModifier) {
            TopBar(
                sleepTimer = state.sleepTimer,
                sleepRemainingMs = sleepRemainingMs,
                onCollapse = onCollapse,
                onOpenSheet = onOpenSheet,
                onOpenSleepTimer = onOpenSleepTimer,
            )
            ArtworkImage(
                albumId = current.albumId,
                contentDescription = null,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp)),
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = OnDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artistLabel(current.artist),
                    style = MaterialTheme.typography.titleMedium,
                    color = OnDarkVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = actions.onToggleFavorite) {
                Icon(
                    painter = painterResource(
                        if (state.isFavorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border,
                    ),
                    contentDescription = stringResource(
                        if (state.isFavorite) R.string.button_remove_from_favorites else R.string.button_add_to_favorites,
                    ),
                    tint = if (state.isFavorite) MaterialTheme.colorScheme.primary else OnDark,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        SeekBar(
            positionMs = positionMs,
            durationMs = state.durationMs,
            onSeekTo = actions.onSeekTo,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(8.dp))
        PlayerControls(
            isPlaying = state.isPlaying,
            playMode = state.playMode,
            actions = actions,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = onOpenQueue,
            colors = ButtonDefaults.textButtonColors(contentColor = OnDark),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Icon(painter = painterResource(R.drawable.ic_queue_music), contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.queue))
        }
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
