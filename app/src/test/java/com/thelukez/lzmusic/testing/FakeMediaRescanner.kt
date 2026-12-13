package com.thelukez.lzmusic.testing

import com.thelukez.lzmusic.data.mediastore.MediaRescanner
import kotlinx.coroutines.CompletableDeferred

class FakeMediaRescanner : MediaRescanner {
    val paths = mutableListOf<String>()

    /** When set, [rescanAndWait] suspends until it completes; otherwise the scan finishes at once. */
    var scanDone: CompletableDeferred<Unit>? = null

    /** Completes when [rescanAndWait] is first called. */
    val scanStarted = CompletableDeferred<Unit>()

    override fun rescan(absolutePath: String) {
        paths += absolutePath
    }

    override suspend fun rescanAndWait(absolutePath: String) {
        paths += absolutePath
        scanStarted.complete(Unit)
        scanDone?.await()
    }
}
