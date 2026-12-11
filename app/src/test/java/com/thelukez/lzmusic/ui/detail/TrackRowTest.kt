package com.thelukez.lzmusic.ui.detail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.thelukez.lzmusic.testing.song
import com.thelukez.lzmusic.ui.theme.LZMusicTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrackRowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun threeDigitTrackNumberStaysOnOneLineAtLargestFont() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                LZMusicTheme { TrackRow(song(1, trackNumber = 100), onClick = {}, onPlayNext = {}, onAddToQueue = {}) }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("100").fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        assertEquals(1, layouts.single().lineCount)
    }
}
