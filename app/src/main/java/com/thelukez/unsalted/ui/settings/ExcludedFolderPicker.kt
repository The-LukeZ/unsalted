package com.thelukez.unsalted.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.model.Folder
import kotlinx.coroutines.flow.Flow

/**
 * A full-height dialog that browses the library's folders one level at a time, starting at the root.
 * [onPick] gets the open folder's path (ending in `/`); the root cannot be picked. Folders that are already
 * excluded hold no songs in Room, so they never show up here.
 */
@Composable
fun ExcludedFolderPicker(
    folderChildren: (String) -> Flow<List<Folder>>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var path by rememberSaveable { mutableStateOf("") }
    val folders by remember(path) { folderChildren(path) }.collectAsStateWithLifecycle(initialValue = emptyList())

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), contentAlignment = Alignment.CenterStart) {
                    IconButton(onClick = onDismiss) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(android.R.string.cancel))
                    }
                    Text(
                        text = stringResource(R.string.folder_picker_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 56.dp),
                    )
                }
                Text(
                    text = if (path.isEmpty()) stringResource(R.string.folder_picker_root) else path,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    if (path.isNotEmpty()) {
                        item(key = "up") {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.folder_picker_up)) },
                                leadingContent = {
                                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = null)
                                },
                                modifier = Modifier.clickable { path = parentOf(path) },
                            )
                        }
                    }
                    if (folders.isEmpty()) {
                        item(key = "empty") {
                            ListItem(
                                headlineContent = {
                                    Text(
                                        stringResource(R.string.folder_picker_empty),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                            )
                        }
                    }
                    items(folders, key = { it.path }) { folder ->
                        ListItem(
                            headlineContent = { Text(folder.name) },
                            supportingContent = {
                                Text(pluralStringResource(R.plurals.song_count, folder.songCount, folder.songCount))
                            },
                            leadingContent = { Icon(painterResource(R.drawable.ic_folder), contentDescription = null) },
                            modifier = Modifier.clickable { path = folder.path },
                        )
                    }
                }
                Button(
                    onClick = { onPick(path) },
                    enabled = path.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Text(stringResource(R.string.folder_picker_exclude))
                }
            }
        }
    }
}

/** `"Music/WhatsApp/"` gives `"Music/"`; a top-level folder gives the root `""`. */
private fun parentOf(path: String): String {
    val trimmed = path.trimEnd('/')
    return if ('/' in trimmed) trimmed.substringBeforeLast('/') + "/" else ""
}
