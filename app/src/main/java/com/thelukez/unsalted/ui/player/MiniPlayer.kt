package com.thelukez.unsalted.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.R
import com.thelukez.unsalted.ui.components.MarqueeText
import com.thelukez.unsalted.ui.components.SongArtworkImage
import com.thelukez.unsalted.ui.components.artistLabel
import com.thelukez.unsalted.ui.theme.OnDark
import com.thelukez.unsalted.ui.theme.OnDarkVariant

val MiniPlayerHeight = 72.dp
private val ProgressHeight = 2.dp

/** Space the docked mini-player takes from the bottom of the screen: its height plus the navigation bar. */
@Composable
fun miniPlayerDockHeight(): Dp =
    MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * The docked player: artwork, title, artist, play/pause, and a thin progress line along the top.
 * [backgroundColor] is the animated album color; [positionMs] is read while drawing, so the
 * 250 ms position ticks do not recompose it.
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    backgroundColor: Color,
    positionMs: () -> Long,
    onTogglePlayPause: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = state.current ?: return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPlayerHeight)
            .background(backgroundColor)
            .clickable(onClickLabel = stringResource(R.string.open_now_playing), onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp).height(MiniPlayerHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SongArtworkImage(
                songId = current.songId,
                contentDescription = null,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)),
                darkPlaceholder = true,
            )
            Column(modifier = Modifier.weight(1f)) {
                MarqueeText(
                    text = current.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = OnDark,
                    key = current.songId,
                )
                MarqueeText(
                    text = artistLabel(current.artist),
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnDarkVariant,
                    key = current.songId,
                )
            }
            // Styled like Now Playing's Play block (white, rounded), but square.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(OnDark)
                    .clickable(role = Role.Button, onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = stringResource(if (state.isPlaying) R.string.pause else R.string.play),
                    tint = Color.Black,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        // Decorative; the player screen has the accessible seek bar.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ProgressHeight)
                .clearAndSetSemantics {}
                .drawBehind {
                    val fraction = if (state.durationMs > 0) {
                        (positionMs().toFloat() / state.durationMs).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    drawRect(OnDark.copy(alpha = 0.2f))
                    drawRect(OnDark, size = Size(size.width * fraction, size.height))
                },
        )
    }
}
