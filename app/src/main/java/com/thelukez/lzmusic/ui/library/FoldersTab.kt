package com.thelukez.lzmusic.ui.library

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.thelukez.lzmusic.domain.model.Folder
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.ui.components.FolderRow
import com.thelukez.lzmusic.ui.components.SongRow

/** Top-level folders, then songs stored directly in the storage root. */
@Composable
fun FoldersTab(
    rootFolders: List<Folder>,
    songs: List<Song>,
    onOpenFolder: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rootSongs = remember(songs) { songs.filter { it.relativePath == "" } }
    LazyColumn(modifier) {
        items(rootFolders, key = { it.path }, contentType = { "folder" }) { folder ->
            FolderRow(folder = folder, onClick = { onOpenFolder(folder.path) })
        }
        items(rootSongs, key = { it.id }, contentType = { "song" }) { song ->
            SongRow(song = song, onClick = {})
        }
    }
}
