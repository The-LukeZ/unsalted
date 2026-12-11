package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.domain.playback.PlayMode
import com.thelukez.lzmusic.domain.playback.RepeatMode
import com.thelukez.lzmusic.ui.components.formatDuration
import com.thelukez.lzmusic.ui.theme.OnDark
import com.thelukez.lzmusic.ui.theme.OnDarkVariant
import kotlinx.coroutines.delay

/** How long the thumb stays where it was released, until the player reports the new position. */
private const val SEEK_SETTLE_MS = 800L

/**
 * Seek slider with elapsed and total time. Dragging only moves the thumb; the seek happens on
 * release. [positionMs] is read here, so the position ticks recompose this bar and nothing above it.
 */
@Composable
fun SeekBar(
    positionMs: () -> Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(dragging, dragFraction) {
        if (!dragging && dragFraction != null) {
            delay(SEEK_SETTLE_MS)
            dragFraction = null
        }
    }

    val fraction = dragFraction
        ?: if (durationMs > 0) (positionMs().toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shownMs = (fraction * durationMs).toLong()
    val elapsed = formatDuration(shownMs)
    val total = formatDuration(durationMs)
    val seekBarLabel = stringResource(R.string.seek_bar)
    val seekPosition = stringResource(R.string.seek_position, elapsed, total)

    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            value = fraction,
            onValueChange = {
                dragging = true
                dragFraction = it
            },
            onValueChangeFinished = {
                dragFraction?.let { onSeekTo((it * durationMs).toLong()) }
                dragging = false
            },
            enabled = durationMs > 0,
            colors = SliderDefaults.colors(
                thumbColor = OnDark,
                activeTrackColor = OnDark,
                inactiveTrackColor = OnDark.copy(alpha = 0.2f),
                disabledThumbColor = OnDark.copy(alpha = 0.4f),
                disabledActiveTrackColor = OnDark.copy(alpha = 0.4f),
                disabledInactiveTrackColor = OnDark.copy(alpha = 0.2f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = seekBarLabel
                    stateDescription = seekPosition
                },
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(elapsed, style = MaterialTheme.typography.labelMedium, color = OnDarkVariant)
            Text(total, style = MaterialTheme.typography.labelMedium, color = OnDarkVariant)
        }
    }
}

/** Shuffle, previous, play/pause, next, repeat. Shuffle and repeat are tinted while active. */
@Composable
fun PlayerControls(
    isPlaying: Boolean,
    playMode: PlayMode,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
) {
    val active = MaterialTheme.colorScheme.primary
    val shuffleState = stringResource(if (playMode.shuffle) R.string.state_on else R.string.state_off)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = actions.onToggleShuffle,
            modifier = Modifier.semantics { stateDescription = shuffleState },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_shuffle),
                contentDescription = stringResource(R.string.shuffle),
                tint = if (playMode.shuffle) active else OnDarkVariant,
            )
        }
        IconButton(onClick = actions.onPrevious, modifier = Modifier.size(56.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_previous),
                contentDescription = stringResource(R.string.previous),
                tint = OnDark,
                modifier = Modifier.size(36.dp),
            )
        }
        FilledIconButton(
            onClick = actions.onTogglePlayPause,
            modifier = Modifier.size(72.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = OnDark,
                contentColor = Color.Black,
            ),
        ) {
            Icon(
                painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                modifier = Modifier.size(40.dp),
            )
        }
        IconButton(onClick = actions.onNext, modifier = Modifier.size(56.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_next),
                contentDescription = stringResource(R.string.next),
                tint = OnDark,
                modifier = Modifier.size(36.dp),
            )
        }
        IconButton(onClick = actions.onCycleRepeat) {
            val (icon, label) = when (playMode.repeat) {
                RepeatMode.Off -> R.drawable.ic_repeat to R.string.button_repeat_off
                RepeatMode.All -> R.drawable.ic_repeat to R.string.button_repeat_all
                RepeatMode.One -> R.drawable.ic_repeat_one to R.string.button_repeat_one
            }
            Icon(
                painter = painterResource(icon),
                contentDescription = stringResource(label),
                tint = if (playMode.repeat != RepeatMode.Off) active else OnDarkVariant,
            )
        }
    }
}
