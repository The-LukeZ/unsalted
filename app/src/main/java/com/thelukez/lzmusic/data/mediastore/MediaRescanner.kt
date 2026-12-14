package com.thelukez.lzmusic.data.mediastore

import android.content.Context
import android.media.MediaScannerConnection
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlin.coroutines.resume

/** Asks the system to re-read a file so MediaStore recomputes its title and tags. */
interface MediaRescanner {
    /** Requests the scan and returns at once. */
    fun rescan(absolutePath: String)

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
    override fun rescan(absolutePath: String) {
        MediaScannerConnection.scanFile(context, arrayOf(absolutePath), null, null)
    }

    override suspend fun rescanAndWait(absolutePaths: List<String>) {
        if (absolutePaths.isEmpty()) return
        suspendCancellableCoroutine { continuation ->
            // The callback runs once per path.
            val remaining = AtomicInteger(absolutePaths.size)
            MediaScannerConnection.scanFile(context, absolutePaths.toTypedArray(), null) { _, _ ->
                if (remaining.decrementAndGet() == 0 && continuation.isActive) continuation.resume(Unit)
            }
        }
    }
}
