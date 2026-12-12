package com.thelukez.lzmusic.ui.navigation

/**
 * Pops the top entry unless it is the root (the first entry), so the back stack is never empty.
 * Returns whether an entry was removed.
 */
fun <T> MutableList<T>.popAboveRoot(): Boolean {
    if (size <= 1) return false
    removeAt(lastIndex)
    return true
}

/**
 * Pops [key] when it is the top entry and not the root; does nothing otherwise. A screen closes itself with
 * this, so a stale or repeated close (its back arrow tapped again while it slides out, or a close event that
 * arrives after the user already left) can never pop another screen or the root. Returns whether it popped.
 */
fun <T> MutableList<T>.popIfTop(key: T): Boolean {
    if (size <= 1 || last() != key) return false
    removeAt(lastIndex)
    return true
}
