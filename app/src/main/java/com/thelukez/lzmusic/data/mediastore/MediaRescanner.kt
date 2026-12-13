package com.thelukez.lzmusic.data.mediastore

import android.content.Context
import android.media.MediaScannerConnection
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import kotlin.coroutines.resume

/** Asks the system to re-read a file so MediaStore recomputes its title and tags. */
interface MediaRescanner {
    /** Requests the scan and returns at once. */
    fun rescan(absolutePath: String)

    /**
     * Requests the scan and suspends until MediaStore reports it finished. It has no timeout of its own: callers
     * that must not hang wrap it in one.
     */
    suspend fun rescanAndWait(absolutePath: String)
}

class SystemMediaRescanner @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaRescanner {
    override fun rescan(absolutePath: String) {
        MediaScannerConnection.scanFile(context, arrayOf(absolutePath), null, null)
    }

    override suspend fun rescanAndWait(absolutePath: String) = suspendCancellableCoroutine { continuation ->
        MediaScannerConnection.scanFile(context, arrayOf(absolutePath), null) { _, _ ->
            if (continuation.isActive) continuation.resume(Unit)
        }
    }
}
