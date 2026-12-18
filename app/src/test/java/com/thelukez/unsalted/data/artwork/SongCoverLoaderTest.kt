package com.thelukez.unsalted.data.artwork

import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.test.core.app.ApplicationProvider
import coil3.request.Options
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SongCoverLoaderTest {
    private fun png(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private val thumbnailCalls = mutableListOf<Pair<Uri, Size>>()
    private val thumbnail = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
    private val mediaStoreThumbnail: (Uri, Size) -> Bitmap = { uri, size ->
        thumbnailCalls += uri to size
        thumbnail
    }

    /** The bug: an album-wide thumbnail showed another song's cover; the song's own embedded picture must win. */
    @Test fun embeddedPictureWinsOverTheMediaStoreThumbnail() {
        val loader = SongCoverLoader(embeddedPicture = { png(40, 20) }, thumbnail = mediaStoreThumbnail)

        val bitmap = loader.load(songId = 7, width = 512, height = 512)

        assertEquals(40, bitmap.width)
        assertEquals(20, bitmap.height)
        assertTrue(thumbnailCalls.isEmpty())
    }

    @Test fun embeddedPictureIsReadFromTheSongsOwnUri() {
        val read = mutableListOf<Uri>()
        val loader = SongCoverLoader(embeddedPicture = { read += it; png(4, 4) }, thumbnail = mediaStoreThumbnail)

        loader.load(songId = 7, width = 64, height = 64)

        assertEquals(listOf(Uri.parse("content://media/external/audio/media/7")), read)
    }

    /** List rows ask for 48 dp: a 1200 px cover is decoded sampled, not at full size. */
    @Test fun embeddedPictureIsSampledDownToTheRequestedSize() {
        val loader = SongCoverLoader(embeddedPicture = { png(1200, 800) }, thumbnail = mediaStoreThumbnail)

        val bitmap = loader.load(songId = 7, width = 300, height = 300)

        assertEquals(600, bitmap.width)
        assertEquals(400, bitmap.height)
    }

    /** Folder art (cover.jpg) only reaches MediaStore's per-song thumbnail. */
    @Test fun songWithoutEmbeddedPictureFallsBackToItsOwnThumbnail() {
        val loader = SongCoverLoader(embeddedPicture = { null }, thumbnail = mediaStoreThumbnail)

        val bitmap = loader.load(songId = 7, width = 96, height = 64)

        assertTrue(bitmap === thumbnail)
        assertEquals(listOf(Uri.parse("content://media/external/audio/media/7") to Size(96, 64)), thumbnailCalls)
    }

    @Test fun unreadableFileFallsBackToTheThumbnail() {
        val loader = SongCoverLoader(embeddedPicture = { throw IllegalArgumentException("bad file") }, thumbnail = mediaStoreThumbnail)

        assertTrue(loader.load(songId = 7, width = 64, height = 64) === thumbnail)
    }

    @Test fun ioFailureWhileReadingTheEmbeddedPictureFallsBackToTheThumbnail() {
        val loader = SongCoverLoader(embeddedPicture = { throw IOException("close failed") }, thumbnail = mediaStoreThumbnail)

        assertTrue(loader.load(songId = 7, width = 64, height = 64) === thumbnail)
    }

    @Test fun undecodableEmbeddedPictureFallsBackToTheThumbnail() {
        val loader = SongCoverLoader(embeddedPicture = { byteArrayOf(1, 2, 3) }, thumbnail = mediaStoreThumbnail)

        assertTrue(loader.load(songId = 7, width = 64, height = 64) === thumbnail)
    }

    @Test fun cacheKeyHoldsTheSongAndItsVersion() {
        val options = Options(ApplicationProvider.getApplicationContext())
        val keyer = SongArtKeyer()

        assertEquals("song-art:7:2", keyer.key(SongArt(7, 2), options))
        assertNotEquals(keyer.key(SongArt(7, 0), options), keyer.key(SongArt(7, 1), options))
    }
}
