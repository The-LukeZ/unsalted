package com.thelukez.unsalted.ui.playlist

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AddedToPlaylistMessageTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    @Test fun pluralAdded() =
        assertEquals("Added 3 songs to Rock", addedToPlaylistMessage(resources, "Rock", added = 3, alreadyThere = 0))

    @Test fun singularAdded() =
        assertEquals("Added 1 song to Rock", addedToPlaylistMessage(resources, "Rock", added = 1, alreadyThere = 0))

    @Test fun mentionsSongsThatWereThere() =
        assertEquals("Added 2 songs to Rock, 1 already there", addedToPlaylistMessage(resources, "Rock", added = 2, alreadyThere = 1))

    @Test fun nothingNewStillSaysSo() =
        assertEquals("Added 0 songs to Rock, 2 already there", addedToPlaylistMessage(resources, "Rock", added = 0, alreadyThere = 2))
}
