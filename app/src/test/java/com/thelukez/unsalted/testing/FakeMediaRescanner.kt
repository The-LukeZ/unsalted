package com.thelukez.unsalted.testing

import com.thelukez.unsalted.data.mediastore.MediaRescanner
import kotlinx.coroutines.CompletableDeferred

class FakeMediaRescanner : MediaRescanner {
    val paths = mutableListOf<String>()

    /** The paths of every [rescanAndWait] call, one list per call. */
    val waitedScans = mutableListOf<List<String>>()

    /** When set, [rescanAndWait] suspends until it completes; otherwise the scan finishes at once. */
    var scanDone: CompletableDeferred<Unit>? = null

    /** Completes when [rescanAndWait] is first called. */
    val scanStarted = CompletableDeferred<Unit>()

    /** When set, [rescanAndWait] throws it after recording the request. */
    var failure: Exception? = null

    override suspend fun rescanAndWait(absolutePaths: List<String>) {
        paths += absolutePaths
        waitedScans += absolutePaths
        scanStarted.complete(Unit)
        failure?.let { throw it }
        scanDone?.await()
    }
}
