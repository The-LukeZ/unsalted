package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.R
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
 * [positionMs] is read inside the seek bar only.
 */
@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    backgroundColor: Color,
    positionMs: () -> Long,
    actions: NowPlayingActions,
    onCollapse: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSheet: () -> Unit,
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
            TopBar(onCollapse = onCollapse, onOpenSheet = onOpenSheet)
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
private fun TopBar(onCollapse: () -> Unit, onOpenSheet: () -> Unit) {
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
        // The sleep-timer indicator (Task 12) goes here.
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onOpenSheet) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options),
                tint = OnDark,
            )
        }
    }
}
