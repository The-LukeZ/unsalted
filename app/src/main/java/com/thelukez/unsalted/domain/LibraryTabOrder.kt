package com.thelukez.unsalted.domain

/**
 * The Library screen's tabs. Declaration order is the default order. The names are stored as the
 * user's tab order, so never rename one. A former `Songs` tab (now the All songs playlist) may still
 * be stored; [LibraryTabOrder.sanitize] drops it like any unknown name.
 */
enum class LibraryTab { Playlists, Albums, Artists, Folders }

/** Reading and writing the user's tab order. Every result holds each tab exactly once. */
object LibraryTabOrder {
    val Default: List<LibraryTab> = LibraryTab.entries.toList()

    /**
     * Keeps the known names in their stored order (first place wins for duplicates) and appends the
     * missing tabs in default order, so a corrupt value or a tab added later never hides a tab.
     */
    fun sanitize(stored: List<String>?): List<LibraryTab> {
        val known = stored.orEmpty()
            .mapNotNull { name -> LibraryTab.entries.firstOrNull { it.name == name.trim() } }
            .distinct()
        return known + Default.filterNot { it in known }
    }

    fun encode(order: List<LibraryTab>): String = sanitize(order.map { it.name }).joinToString(",") { it.name }

    fun decode(stored: String?): List<LibraryTab> = sanitize(stored?.split(','))
}

/** This list with the item at [from] moved to [to]; unchanged when either index is out of range. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}
