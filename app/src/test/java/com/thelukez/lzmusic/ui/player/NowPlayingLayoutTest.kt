package com.thelukez.lzmusic.ui.player

import androidx.compose.ui.unit.dp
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
    fun overflowingContentIsScrollable() {
        assertTrue(isContentScrollable(1))
        assertTrue(isContentScrollable(Int.MAX_VALUE))
    }

    @Test
    fun fittingContentIsNotScrollable() {
        assertFalse(isContentScrollable(0))
    }
}
