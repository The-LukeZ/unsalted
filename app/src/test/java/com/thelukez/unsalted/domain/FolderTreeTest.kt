package com.thelukez.unsalted.domain

import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.model.FolderCount
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderTreeTest {
    private val counts = listOf(
        FolderCount("Music/", 2), FolderCount("Music/Rock/", 3),
        FolderCount("Music/Rock/80s/", 1), FolderCount("Download/", 1), FolderCount("A/B/C/", 4),
    )

    @Test fun rootChildrenCountRecursively() = assertEquals(
        listOf(Folder("A/", "A", 4), Folder("Download/", "Download", 1), Folder("Music/", "Music", 6)),
        FolderTree.children(counts, ""),
    )

    @Test fun nestedChildren() =
        assertEquals(listOf(Folder("Music/Rock/", "Rock", 4)), FolderTree.children(counts, "Music/"))

    @Test fun intermediateFolderWithoutSongsAppears() =
        assertEquals(listOf(Folder("A/B/", "B", 4)), FolderTree.children(counts, "A/"))

    @Test fun leafHasNoChildren() =
        assertEquals(emptyList<Folder>(), FolderTree.children(counts, "Music/Rock/80s/"))

    @Test fun rootSongsDoNotCreateAFolder() =
        assertEquals(emptyList<Folder>(), FolderTree.children(listOf(FolderCount("", 3)), ""))

    @Test fun nameOfPath() = assertEquals("Rock", FolderTree.nameOf("Music/Rock/"))
}
