package com.thelukez.unsalted.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** How a song row shows the player: not its song, its song playing, or its song paused. */
enum class RowPlayback { None, Playing, Paused }

/** The song the player has loaded ([songId], null when none) and whether it is playing. */
@Immutable
data class NowPlayingMarker(val songId: Long? = null, val isPlaying: Boolean = false) {
    fun stateFor(songId: Long): RowPlayback = when {
        this.songId == null || this.songId != songId -> RowPlayback.None
        isPlaying -> RowPlayback.Playing
        else -> RowPlayback.Paused
    }
}

/**
 * The player's current song for the song rows. It holds a [State], not a value, so the provider does not recompose
 * when the song changes; each row reads it through [rememberRowPlayback].
 */
val LocalNowPlaying = staticCompositionLocalOf<State<NowPlayingMarker>> { mutableStateOf(NowPlayingMarker()) }

/** This row's [RowPlayback]. The row recomposes only when its own state changes, not on every song change. */
@Composable
internal fun rememberRowPlayback(songId: Long): RowPlayback {
    val marker = LocalNowPlaying.current
    val playback by remember(marker, songId) { derivedStateOf { marker.value.stateFor(songId) } }
    return playback
}

private const val PausedFraction = 0.3f
private const val BarCount = 3

/**
 * Three bars that mark the playing song: they bounce while [playback] is [RowPlayback.Playing], stand still at a
 * low height while [RowPlayback.Paused], and draw nothing for [RowPlayback.None].
 */
@Composable
fun PlayingIndicator(playback: RowPlayback, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    if (playback == RowPlayback.None) return
    val barColor = if (color == Color.Unspecified) MaterialTheme.colorScheme.primary else color
    // The animated values are State objects read inside drawBehind, so a frame redraws the bars and never
    // recomposes this function (or the song row around it).
    val heights: List<State<Float>> = if (playback == RowPlayback.Playing) {
        val transition = rememberInfiniteTransition(label = "playingBars")
        List(BarCount) { i ->
            transition.animateFloat(
                initialValue = PausedFraction,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 450, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(i * 150),
                ),
                label = "bar$i",
            )
        }
    } else {
        remember { List(BarCount) { mutableStateOf(PausedFraction) } }
    }
    Spacer(
        modifier
            .size(16.dp)
            .drawBehind {
                val gap = size.width / 8f
                val barWidth = (size.width - gap * (BarCount - 1)) / BarCount
                heights.forEachIndexed { i, fraction ->
                    val h = size.height * fraction.value
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(i * (barWidth + gap), size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth / 3f),
                    )
                }
            },
    )
}
