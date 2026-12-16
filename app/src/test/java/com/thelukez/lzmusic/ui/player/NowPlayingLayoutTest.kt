package com.thelukez.lzmusic.ui.player

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingLayoutTest {
    @Test
    fun widerThanTallIsLandscape() {
        assertTrue(isLandscapeLayout(800.dp, 360.dp))
    }

    @Test
    fun tallerThanWideIsPortrait() {
        assertFalse(isLandscapeLayout(360.dp, 800.dp))
    }

    @Test
    fun squareIsPortrait() {
        assertFalse(isLandscapeLayout(500.dp, 500.dp))
    }

    @Test
    fun landscapeArtworkIsAsHighAsTheScreenOnAWidePhone() {
        assertEquals(360.dp, landscapeArtworkSide(800.dp, 360.dp))
    }

    @Test
    fun landscapeArtworkIsCappedAtHalfTheWidth() {
        assertEquals(300.dp, landscapeArtworkSide(600.dp, 500.dp))
    }
}
