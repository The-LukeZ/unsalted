package com.thelukez.unsalted.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.thelukez.unsalted.R
import com.thelukez.unsalted.playback.songUri

/**
 * The send intent for a song's audio file: the MediaStore [uri] as the stream, with a read grant and
 * a [ClipData] so the grant reaches the app the user picks.
 */
fun shareSongIntent(uri: Uri, mimeType: String, title: String): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, title)
        clipData = ClipData.newRawUri(title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

/** [shareSongIntent] inside a chooser titled with the song; the chooser carries the grant and clip along. */
fun shareSongChooser(uri: Uri, mimeType: String, title: String): Intent =
    Intent.createChooser(shareSongIntent(uri, mimeType, title), title)

/**
 * The song's own MIME type when [known] has one, so a tap makes no MediaStore call. Otherwise the type from
 * [lookup], or the generic audio type when it has none or the provider throws: a tap must never crash.
 */
internal fun mimeTypeOrAudio(known: String?, lookup: () -> String?): String =
    known?.takeIf { it.isNotBlank() } ?: try {
        lookup()
    } catch (e: Exception) {
        null
    } ?: "audio/*"

/**
 * Opens the share chooser for the song with [songId]; a toast when no app can take it. Pass the song's
 * [knownMimeType] when there is one; without it the type is read from the content resolver (a main-thread call).
 */
fun shareSong(context: Context, songId: Long, title: String, knownMimeType: String? = null) {
    val uri = songUri(songId)
    try {
        val mimeType = mimeTypeOrAudio(knownMimeType) { context.contentResolver.getType(uri) }
        context.startActivity(shareSongChooser(uri, mimeType, title))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.share_unavailable, Toast.LENGTH_SHORT).show()
    }
}
