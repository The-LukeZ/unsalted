package com.thelukez.lzmusic.ui.library

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.ui.components.FolderRow
import com.thelukez.lzmusic.ui.components.SongRow

/** Top-level folders, then songs stored directly in the storage root. */
@Composable
fun FoldersTab(
    rootFolders: List<Folder>,
    rootSongs: List<Song>,
    onOpenFolder: (String) -> Unit,
    onPlay: (Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier) {
        items(rootFolders, key = { it.path }, contentType = { "folder" }) { folder ->
            FolderRow(folder = folder, onClick = { onOpenFolder(folder.path) })
        }
        itemsIndexed(rootSongs, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { index, song ->
            SongRow(
                song = song,
                onClick = { onPlay(index) },
                onPlayNext = { onPlayNext(song) },
                onAddToQueue = { onAddToQueue(song) },
            )
        }
    }
}
