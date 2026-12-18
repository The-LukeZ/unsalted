package com.thelukez.unsalted.data.mediastore

import android.content.Context
import android.media.MediaScannerConnection
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlin.coroutines.resume

/** Asks the system to re-read files so MediaStore recomputes their titles and tags. */
interface MediaRescanner {
    /**
     * Requests one scan of every path in [absolutePaths] and suspends until MediaStore reports each of them
     * finished; returns at once for an empty list. It has no timeout of its own: callers that must not hang
     * wrap it in one.
     */
    suspend fun rescanAndWait(absolutePaths: List<String>)
}

class SystemMediaRescanner @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaRescanner {
    override suspend fun rescanAndWait(absolutePaths: List<String>) {
        if (absolutePaths.isEmpty()) return
        suspendCancellableCoroutine { continuation ->
            // The callback runs once per path.
            val remaining = AtomicInteger(absolutePaths.size)
            MediaScannerConnection.scanFile(context, absolutePaths.toTypedArray(), null) { path, uri ->
                // A null URI means the scanner refused or failed on the file.
                if (uri == null) Log.w(TAG, "Rescan produced no MediaStore entry for $path")
                if (remaining.decrementAndGet() == 0 && continuation.isActive) continuation.resume(Unit)
            }
        }
    }

    private companion object {
        const val TAG = "MediaRescanner"
    }
}
