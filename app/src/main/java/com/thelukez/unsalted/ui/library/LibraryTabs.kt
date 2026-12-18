package com.thelukez.unsalted.ui.library

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.LibraryTab
import com.thelukez.unsalted.domain.LibraryTabOrder
import com.thelukez.unsalted.domain.moved
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@StringRes
fun LibraryTab.label(): Int = when (this) {
    LibraryTab.Playlists -> R.string.tab_playlists
    LibraryTab.Albums -> R.string.tab_albums
    LibraryTab.Artists -> R.string.tab_artists
    LibraryTab.Folders -> R.string.tab_folders
}

@DrawableRes
fun LibraryTab.icon(): Int = when (this) {
    LibraryTab.Playlists -> R.drawable.ic_queue_music
    LibraryTab.Albums -> R.drawable.ic_album
    LibraryTab.Artists -> R.drawable.ic_person
    LibraryTab.Folders -> R.drawable.ic_folder
}

/**
 * The Library's tab bar at the bottom of the screen, in [tabs] order. It pads itself for the
 * navigation bar. While [tabs] is null (order not read yet) it keeps its height but shows no tabs,
 * so nothing jumps and the default order never flashes.
 */
@Composable
fun LibraryTabBar(
    tabs: List<LibraryTab>?,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(modifier = modifier) {
        tabs?.forEachIndexed { index, tab ->
            NavigationBarItem(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                icon = { Icon(painterResource(tab.icon()), contentDescription = null) },
                label = { Text(stringResource(tab.label()), maxLines = 1) },
            )
        }
    }
}

private val TabOrderSaver = Saver<List<LibraryTab>, String>(
    save = { LibraryTabOrder.encode(it) },
    restore = { LibraryTabOrder.decode(it) },
)

/**
 * Lets the user drag the tabs into a new order. Nothing changes until Done; Cancel or tapping
 * outside keeps the old order. Reset to default only resets the list in the dialog.
 */
@Composable
fun TabOrderDialog(
    current: List<LibraryTab>,
    onConfirm: (List<LibraryTab>) -> Unit,
    onDismiss: () -> Unit,
) {
    var order by rememberSaveable(stateSaver = TabOrderSaver) { mutableStateOf(current) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        order = order.moved(from.index, to.index)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_tab_order)) },
        text = {
            Column {
                LazyColumn(state = listState) {
                    items(order, key = { it.name }) { tab ->
                        ReorderableItem(reorderState, key = tab.name) { isDragging ->
                            val label = stringResource(tab.label())
                            val moveUp = stringResource(R.string.tab_move_up)
                            val moveDown = stringResource(R.string.tab_move_down)
                            // Transparent on the dialog surface; the dragged row lifts onto a tonal container.
                            ListItem(
                                leadingContent = { Icon(painterResource(tab.icon()), contentDescription = null) },
                                trailingContent = {
                                    IconButton(modifier = Modifier.draggableHandle(), onClick = {}) {
                                        Icon(
                                            painterResource(R.drawable.ic_drag_handle),
                                            contentDescription = stringResource(R.string.tab_drag_handle, label),
                                        )
                                    }
                                },
                                colors = ListItemDefaults.colors(
                                    containerColor = if (isDragging) {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    } else {
                                        Color.Transparent
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    // Dragging is no option for TalkBack or switch users: offer the same move as actions.
                                    .semantics {
                                        val index = order.indexOf(tab)
                                        customActions = buildList {
                                            if (index > 0) {
                                                add(CustomAccessibilityAction(moveUp) { order = order.moved(index, index - 1); true })
                                            }
                                            if (index < order.lastIndex) {
                                                add(CustomAccessibilityAction(moveDown) { order = order.moved(index, index + 1); true })
                                            }
                                        }
                                    },
                            ) {
                                Text(label)
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { order = LibraryTabOrder.Default },
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(stringResource(R.string.tab_order_reset))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(order) }) { Text(stringResource(R.string.tab_order_done)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
