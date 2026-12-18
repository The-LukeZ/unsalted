package com.thelukez.unsalted.ui.components

import android.content.Intent
import android.net.Uri
import com.thelukez.unsalted.playback.songUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShareSongTest {
    private val uri = songUri(42)

    @Test fun sendIntentCarriesStreamTypeGrantAndClip() {
        val intent = shareSongIntent(uri, "audio/mpeg", "Some Song")

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("audio/mpeg", intent.type)
        assertEquals(uri, intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals("Some Song", intent.getStringExtra(Intent.EXTRA_TITLE))
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        val clip = intent.clipData
        assertNotNull(clip)
        assertEquals(1, clip!!.itemCount)
        assertEquals(uri, clip.getItemAt(0).uri)
    }

    @Test fun chooserWrapsSendIntentAndKeepsGrant() {
        val chooser = shareSongChooser(uri, "audio/*", "Some Song")

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertEquals("Some Song", chooser.getCharSequenceExtra(Intent.EXTRA_TITLE).toString())
        val inner = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(Intent.ACTION_SEND, inner.action)
        assertEquals("audio/*", inner.type)
        assertTrue((chooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertEquals(uri, chooser.clipData!!.getItemAt(0).uri)
    }

    @Test fun mimeTypeFallsBackWhenTheLookupThrowsOrHasNoType() {
        assertEquals("audio/mpeg", mimeTypeOrAudio(null) { "audio/mpeg" })
        assertEquals("audio/*", mimeTypeOrAudio(null) { null })
        assertEquals("audio/*", mimeTypeOrAudio(null) { throw IllegalStateException("provider died") })
        assertEquals("audio/*", mimeTypeOrAudio(null) { throw SecurityException("no access") })
    }

    @Test fun shareUsesSongMimeType() {
        var lookups = 0
        assertEquals("audio/flac", mimeTypeOrAudio("audio/flac") { lookups++; "audio/mpeg" })
        assertEquals(0, lookups)
    }

    @Test fun blankSongMimeTypeStillAsksTheProvider() {
        var lookups = 0
        assertEquals("audio/ogg", mimeTypeOrAudio("") { lookups++; "audio/ogg" })
        assertEquals(1, lookups)
    }
}
