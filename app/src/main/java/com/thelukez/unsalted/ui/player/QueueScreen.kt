package com.thelukez.unsalted.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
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
import com.thelukez.unsalted.R
import com.thelukez.unsalted.playback.QueueEntry
import com.thelukez.unsalted.ui.components.FavoriteMarker
import com.thelukez.unsalted.ui.components.SongArtworkImage
import com.thelukez.unsalted.ui.components.artistLabel
import com.thelukez.unsalted.ui.components.favoriteMarkerSpacing
import kotlinx.coroutines.delay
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
internal fun QueueContent(
    uiState: QueueUiState,
    onBack: () -> Unit,
    onPlay: (QueueEntry) -> Unit,
    onMove: (fromPosition: Int, toPosition: Int) -> Unit,
    onRemove: (QueueEntry) -> Unit,
    modifier: Modifier = Modifier,
    topInsets: WindowInsets = WindowInsets.statusBars,
) {
    // A local copy keeps the dragged row stable: the player's list changes under it with every
    // swap, and rows are keyed by player index. After a move it also keeps the new order until the
    // player's own queue shows it, so a dropped row does not jump back for a moment.
    var entries by remember { mutableStateOf(uiState.entries) }
    var dragging by remember { mutableStateOf(false) }
    var awaitingMove by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.entries, dragging, awaitingMove) {
        when {
            dragging -> Unit
            !awaitingMove || sameSongOrder(entries, uiState.entries) -> {
                entries = uiState.entries
                awaitingMove = false
            }
            else -> {
                // The move may never arrive (the player rejected it): the player's order wins then.
                delay(MOVE_SETTLE_MS)
                entries = uiState.entries
                awaitingMove = false
            }
        }
    }

    fun moveEntry(from: Int, to: Int) {
        if (from == to || from !in entries.indices || to !in entries.indices) return
        entries = entries.toMutableList().apply { add(to, removeAt(from)) }
        awaitingMove = true
        onMove(from, to)
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = uiState.entries
            .indexOfFirst { it.index == uiState.currentIndex }
            .coerceAtLeast(0),
    )
    val reorderState = rememberReorderableLazyListState(listState) { from, to -> moveEntry(from.index, to.index) }

    Column(
        modifier = modifier
            .fillMaxSize()
            // Outermost, so the status bar strip and every gap block taps too: the screen under the
            // overlay must not react to them.
            .blockTouchesBelow()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(topInsets),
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
            itemsIndexed(entries, key = { _, entry -> "${entry.index}-${entry.item.songId}" }) { position, entry ->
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
                        onMoveUp = if (position > 0) ({ moveEntry(position, position - 1) }) else null,
                        onMoveDown =
                            if (position < entries.lastIndex) ({ moveEntry(position, position + 1) }) else null,
                        dragHandle = {
                            // Reports the end of the drag too when this row leaves the list mid-drag.
                            val dragTracker = rememberRowDragTracker { dragging = it }
                            IconButton(
                                modifier = Modifier.draggableHandle(
                                    onDragStarted = { dragTracker.started() },
                                    onDragStopped = { dragTracker.stopped() },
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
internal fun QueueRow(
    entry: QueueEntry,
    isCurrent: Boolean,
    isFavorite: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    dragHandle: @Composable () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val removeLabel = stringResource(R.string.queue_remove)
    val moveUpLabel = stringResource(R.string.queue_move_up)
    val moveDownLabel = stringResource(R.string.queue_move_down)
    // On the row itself, which is the focusable node: TalkBack offers them in its actions menu.
    val actions = buildList {
        add(CustomAccessibilityAction(removeLabel) { onRemove(); true })
        if (onMoveUp != null) add(CustomAccessibilityAction(moveUpLabel) { onMoveUp(); true })
        if (onMoveDown != null) add(CustomAccessibilityAction(moveDownLabel) { onMoveDown(); true })
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !isDragging,
        enableDismissFromEndToStart = !isDragging,
        onDismiss = { onRemove() },
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer))
        },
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
                .semantics { customActions = actions }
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
                FavoriteMarker(Modifier.favoriteMarkerSpacing())
            }
            dragHandle()
        }
    }
}

/** How long a dropped order is kept while the player's queue does not show it yet. */
private const val MOVE_SETTLE_MS = 2_000L

/** True when both lists hold the same songs in the same order. */
private fun sameSongOrder(a: List<QueueEntry>, b: List<QueueEntry>): Boolean =
    a.size == b.size && a.indices.all { a[it].item.songId == b[it].item.songId }

/**
 * Makes the whole area a pointer target, so the screen under the overlay gets no touches from it, also
 * from the gaps and the status bar strip no child covers. Events are only watched, not consumed: a
 * consumed event would cancel the taps and drags of the rows.
 */
private fun Modifier.blockTouchesBelow(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent()
    }
}

/**
 * Follows the drag of one row and reports it to [report]. The drag-stopped callback never runs when the
 * row leaves the list mid-drag (it is removed or recycled), so leaving ends a drag it started.
 */
internal class RowDragTracker(private val report: (Boolean) -> Unit) {
    var active = false
        private set

    fun started() {
        active = true
        report(true)
    }

    fun stopped() {
        active = false
        report(false)
    }
}

@Composable
internal fun rememberRowDragTracker(report: (Boolean) -> Unit): RowDragTracker {
    val latest = rememberUpdatedState(report)
    val tracker = remember { RowDragTracker { latest.value(it) } }
    DisposableEffect(tracker) {
        onDispose { if (tracker.active) tracker.stopped() }
    }
    return tracker
}
