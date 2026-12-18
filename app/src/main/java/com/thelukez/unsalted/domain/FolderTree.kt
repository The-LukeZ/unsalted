package com.thelukez.unsalted.domain

import com.thelukez.unsalted.domain.model.Folder
import com.thelukez.unsalted.domain.model.FolderCount
import com.thelukez.unsalted.domain.text.normalizeKey

/** Builds folder browse levels from per-folder song counts. The root is `""`. */
object FolderTree {
    fun children(counts: List<FolderCount>, parent: String): List<Folder> {
        val totals = LinkedHashMap<String, Int>()
        for ((path, songCount) in counts) {
            if (!path.startsWith(parent)) continue
            val segment = path.substring(parent.length).substringBefore('/')
            if (segment.isEmpty()) continue
            val child = "$parent$segment/"
            totals[child] = (totals[child] ?: 0) + songCount
        }
        return totals
            .map { (path, total) -> Folder(path, nameOf(path), total) }
            .sortedWith(compareBy({ normalizeKey(it.name) }, { it.path }))
    }

    fun nameOf(path: String): String = path.trimEnd('/').substringAfterLast('/')
}
