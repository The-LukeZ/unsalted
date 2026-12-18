package com.thelukez.unsalted.ui.library

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.ui.components.FolderRow
import com.thelukez.unsalted.ui.components.SongRow

/** Top-level folders, then songs stored directly in the storage root. */
@Composable
fun FoldersTab(
    rootFolders: List<Folder>,
    rootSongs: List<Song>,
    onOpenFolder: (String) -> Unit,
    onPlay: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    favoriteIds: Set<Long>,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier) {
        items(rootFolders, key = { it.path }, contentType = { "folder" }) { folder ->
            FolderRow(folder = folder, onClick = { onOpenFolder(folder.path) })
        }
        items(rootSongs, key = { it.id }, contentType = { "song" }) { song ->
            SongRow(
                song = song,
                onClick = { onPlay(song) },
                onAddToQueue = { onAddToQueue(song) },
                isFavorite = song.id in favoriteIds,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
            )
        }
    }
}
