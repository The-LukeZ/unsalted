package com.thelukez.lzmusic.data.mediastore

import android.content.Context
import android.media.MediaScannerConnection
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Asks the system to re-read a file so MediaStore recomputes its title and tags. */
interface MediaRescanner {
    fun rescan(absolutePath: String)
}

class SystemMediaRescanner @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaRescanner {
    override fun rescan(absolutePath: String) {
        MediaScannerConnection.scanFile(context, arrayOf(absolutePath), null, null)
    }
}
