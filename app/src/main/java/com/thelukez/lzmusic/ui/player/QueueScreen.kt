package com.thelukez.lzmusic.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.playback.QueueEntry
import com.thelukez.lzmusic.ui.components.SongArtworkImage
import com.thelukez.lzmusic.ui.components.FavoriteMarker
import com.thelukez.lzmusic.ui.components.artistLabel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Width of the accent bar on the start edge of the playing and queued rows. */
private val ACCENT_BAR_WIDTH = 3.dp

/** The play queue in play order, with the playing item highlighted. Played items stay in the list. */
@Composable
fun QueueScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QueueViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    QueueContent(
        uiState = uiState,
        onBack = onBack,
        onPlay = viewModel::play,
        onMove = viewModel::move,
        onRemove = viewModel::remove,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueContent(
    uiState: QueueUiState,
    onBack: () -> Unit,
    onPlay: (QueueEntry) -> Unit,
    onMove: (fromPosition: Int, toPosition: Int) -> Unit,
    onRemove: (QueueEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    // A local copy keeps the dragged row stable: the player's list changes under it with every
    // swap, and rows are keyed by player index. It resyncs from the player once the drag ends.
    var entries by remember { mutableStateOf(uiState.entries) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.entries, dragging) {
        if (!dragging) entries = uiState.entries
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = uiState.entries.indexOfFirst { it.index == uiState.currentIndex }.coerceAtLeast(0),
    )
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        entries = entries.toMutableList().apply { add(to.index, removeAt(from.index)) }
        onMove(from.index, to.index)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.queue)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(),
        ) {
            itemsIndexed(entries, key = { _, entry -> "${entry.index}-${entry.item.songId}" }) { _, entry ->
                ReorderableItem(reorderState, key = "${entry.index}-${entry.item.songId}") { isDragging ->
                    QueueRow(
                        entry = entry,
                        isCurrent = entry.index == uiState.currentIndex,
                        isFavorite = entry.item.songId in uiState.favoriteIds,
                        isDragging = isDragging,
                        onClick = { onPlay(entry) },
                        onRemove = {
                            entries = entries - entry
                            onRemove(entry)
                        },
                        dragHandle = {
                            IconButton(
                                modifier = Modifier.draggableHandle(
                                    onDragStarted = { dragging = true },
                                    onDragStopped = { dragging = false },
                                ),
                                onClick = {},
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_drag_handle),
                                    contentDescription = stringResource(R.string.queue_drag_handle, entry.item.title),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueRow(
    entry: QueueEntry,
    isCurrent: Boolean,
    isFavorite: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    dragHandle: @Composable () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val removeLabel = stringResource(R.string.queue_remove)
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !isDragging,
        enableDismissFromEndToStart = !isDragging,
        onDismiss = { onRemove() },
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer))
        },
        modifier = Modifier.semantics { customActions = listOf(CustomAccessibilityAction(removeLabel) { onRemove(); true }) },
    ) {
        // Opaque: the swipe background behind the row must not show through.
        val container = queueRowContainer(
            colors = MaterialTheme.colorScheme,
            isCurrent = isCurrent,
            isQueued = entry.userQueued,
            isDragging = isDragging,
        )
        val accent = queueRowAccent(
            colors = MaterialTheme.colorScheme,
            isCurrent = isCurrent,
            isQueued = entry.userQueued,
            isDragging = isDragging,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(container)
                .drawBehind {
                    if (accent != null) {
                        val barWidth = ACCENT_BAR_WIDTH.toPx()
                        val left = if (layoutDirection == LayoutDirection.Rtl) size.width - barWidth else 0f
                        drawRect(accent, topLeft = Offset(left, 0f), size = Size(barWidth, size.height))
                    }
                }
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SongArtworkImage(
                songId = entry.item.songId,
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entry.userQueued) {
                        Icon(
                            painterResource(R.drawable.ic_queue_music),
                            contentDescription = stringResource(R.string.queue_queued),
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = artistLabel(entry.item.artist),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isFavorite) {
                Spacer(Modifier.width(8.dp))
                FavoriteMarker()
            }
            dragHandle()
        }
    }
}
