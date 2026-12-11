package com.thelukez.lzmusic.ui.components

import android.content.Intent
import com.thelukez.lzmusic.playback.songUri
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
        assertEquals(uri, intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java))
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
        assertEquals("audio/mpeg", mimeTypeOrAudio { "audio/mpeg" })
        assertEquals("audio/*", mimeTypeOrAudio { null })
        assertEquals("audio/*", mimeTypeOrAudio { throw IllegalStateException("provider died") })
        assertEquals("audio/*", mimeTypeOrAudio { throw SecurityException("no access") })
    }
}
