package com.thelukez.unsalted.domain.model

/** Songs directly inside [path] (a MediaStore relative path ending in `/`, or "" for the root). */
data class FolderCount(val path: String, val songCount: Int)

/** A folder in the browse tree. [path] ends with `/`; [songCount] includes all subfolders. */
data class Folder(val path: String, val name: String, val songCount: Int)
