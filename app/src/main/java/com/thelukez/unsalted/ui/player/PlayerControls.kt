package com.thelukez.unsalted.ui.player

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.playback.PlayMode
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.ui.components.formatDuration
import com.thelukez.unsalted.ui.theme.OnDark
import com.thelukez.unsalted.ui.theme.OnDarkVariant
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

    val sliderState = rememberSliderState()
    if (sliderState.value != fraction) sliderState.value = fraction

    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            state = sliderState,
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

/** Side segment height and the taller Play block's height, in the stepped control bar. */
private val SideHeight = 56.dp
private val PlayHeight = 80.dp
private val OuterCorner = 16.dp
private val PlayCorner = 12.dp

/** Play is this many times as wide as one side segment: about 5 % narrower than the mockup's 108 : 68. */
private const val PLAY_WEIGHT = 1.48f

/** Smallest touch target of a control button. */
private val MinTarget = 48.dp

/** The bar is never narrower than this: four side segments and Play at 48 dp each, plus the two 2 dp gaps. */
private val MinBarWidth = MinTarget * (4 + PLAY_WEIGHT) + 4.dp

/**
 * Shuffle, previous, play/pause, next, repeat as one joined bar: four 56 dp side segments with a
 * taller 80 dp Play block stepping out of the middle. Shuffle and repeat are tinted while active.
 */
@Composable
fun PlayerControls(
    isPlaying: Boolean,
    playMode: PlayMode,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
) {
    val active = PlayerAccent
    val shuffleState = stringResource(if (playMode.shuffle) R.string.state_on else R.string.state_off)
    val (repeatIcon, repeatLabel) = when (playMode.repeat) {
        RepeatMode.Off -> R.drawable.ic_repeat to R.string.button_repeat_off
        RepeatMode.All -> R.drawable.ic_repeat to R.string.button_repeat_all
        RepeatMode.One -> R.drawable.ic_repeat_one to R.string.button_repeat_one
    }
    // In a window too narrow for 48 dp buttons the bar keeps its minimum width and scrolls sideways.
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .width(maxOf(maxWidth, MinBarWidth))
                .height(PlayHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlSegment(
                icon = R.drawable.ic_shuffle,
                label = stringResource(R.string.shuffle),
                tint = if (playMode.shuffle) active else OnDarkVariant,
                shape = RoundedCornerShape(topStart = OuterCorner, bottomStart = OuterCorner),
                onClick = actions.onToggleShuffle,
                modifier = Modifier.weight(1f).semantics { stateDescription = shuffleState },
            )
            Spacer(Modifier.width(2.dp))
            ControlSegment(
                icon = R.drawable.ic_skip_previous,
                label = stringResource(R.string.previous),
                tint = OnDark,
                iconSize = 32.dp,
                shape = RectangleShape,
                onClick = actions.onPrevious,
                modifier = Modifier.weight(1f),
            )
            ControlSegment(
                icon = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                label = stringResource(if (isPlaying) R.string.pause else R.string.play),
                tint = Color.Black,
                iconSize = 44.dp,
                height = PlayHeight,
                container = OnDark,
                shape = RoundedCornerShape(PlayCorner),
                onClick = actions.onTogglePlayPause,
                modifier = Modifier.weight(PLAY_WEIGHT),
            )
            ControlSegment(
                icon = R.drawable.ic_skip_next,
                label = stringResource(R.string.next),
                tint = OnDark,
                iconSize = 32.dp,
                shape = RectangleShape,
                onClick = actions.onNext,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(2.dp))
            ControlSegment(
                icon = repeatIcon,
                label = stringResource(repeatLabel),
                tint = if (playMode.repeat != RepeatMode.Off) active else OnDarkVariant,
                shape = RoundedCornerShape(topEnd = OuterCorner, bottomEnd = OuterCorner),
                onClick = actions.onCycleRepeat,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** One clickable part of the control bar. */
@Composable
private fun ControlSegment(
    @DrawableRes icon: Int,
    label: String,
    tint: Color,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
    height: Dp = SideHeight,
    container: Color = OnDark.copy(alpha = 0.14f),
) {
    Box(
        modifier = modifier
            // The width of a weighted segment is set by the Row, so MinBarWidth is what guarantees 48 dp.
            .sizeIn(minWidth = MinTarget, minHeight = MinTarget)
            .height(height)
            .clip(shape)
            .background(container)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}
