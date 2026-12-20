package com.thelukez.unsalted.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import com.thelukez.unsalted.domain.model.QueueItem
import com.thelukez.unsalted.testing.song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MediaItemsTest {
    @Test fun mediaItemRoundTrip() {
        val item = song(42, title = "T", artist = null, albumId = 9).toMediaItem()
        assertEquals(QueueItem(42, "T", null, "Album", 9, "", 180_000), item.toQueueItem())
        assertEquals(
            songUri(42),
            item.buildUpon().setUri(null as Uri?).build().withPlayableUri().localConfiguration!!.uri,
        )
    }

    @Test fun metadataIsMapped() {
        val item = song(
            5,
            albumId = 3,
            trackNumber = 2,
            discNumber = 1,
            year = 1999,
            genre = "Rock",
            albumArtist = "AA",
        ).toMediaItem()
        val m = item.mediaMetadata
        assertEquals("5", item.mediaId)
        assertEquals(songUri(5), item.localConfiguration!!.uri)
        assertEquals(songArtUri(5), m.artworkUri)
        assertEquals("AA", m.albumArtist.toString())
        assertEquals(2, m.trackNumber); assertEquals(1, m.discNumber); assertEquals(1999, m.recordingYear)
        assertEquals("Rock", m.genre.toString())
        assertEquals(true, m.isPlayable); assertEquals(false, m.isBrowsable)
    }

    /** The bug: artwork came from the album, so a song whose cover differs from its album mates showed theirs. */
    @Test fun artworkIsTheSongsOwnCover() {
        assertEquals(songUri(5), song(5, albumId = 3).toMediaItem().mediaMetadata.artworkUri)
    }

    @Test fun artworkVersionIsAppendedWhenNonZero() {
        assertEquals(songArtUri(5), song(5, albumId = 3).toMediaItem(artworkVersion = 0).mediaMetadata.artworkUri)
        val versioned = song(5, albumId = 3).toMediaItem(artworkVersion = 2).mediaMetadata.artworkUri!!
        assertEquals("2", versioned.getQueryParameter("v"))
        assertEquals(songUri(5).path, versioned.path)
    }

    @Test fun withPlayableUriLeavesNonNumericIdAlone() {
        val item = MediaItem.Builder().setMediaId("root").build()
        assertSame(item, item.withPlayableUri())
    }

    @Test fun toQueueItemIsNullForForeignMediaId() {
        assertNull(MediaItem.Builder().setMediaId("root").build().toQueueItem())
    }

    @Test fun userQueueFlagSurvivesControllerRoundTripAndUriRewrite() {
        val queued = song(7).toMediaItem().asUserQueueItem()
        assertEquals(false, song(7).toMediaItem().isUserQueueItem)
        // What the controller sends: bundled without its URI; the service then rewrites it.
        val sent = MediaItem.fromBundle(queued.toBundle(Int.MAX_VALUE), Int.MAX_VALUE)
        assertNull(sent.localConfiguration)
        val rewritten = sent.withPlayableUri()
        assertEquals(true, rewritten.isUserQueueItem)
        assertEquals(songUri(7), rewritten.localConfiguration!!.uri)
        assertEquals(7L, rewritten.toQueueItem()!!.songId)
        assertEquals(1L, rewritten.toQueueItem()!!.albumId)
    }
}
