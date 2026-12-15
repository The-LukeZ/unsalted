package com.thelukez.lzmusic.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.ui.theme.LZMusicTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Long titles scroll instead of being cut off; short ones stay still. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MarqueeTextTest {
    @get:Rule val compose = createComposeRule()

    private val longTitle = "A very long song title that never fits in one hundred dp of width at all, really"

    @Test fun shortTextDoesNotNeedMarquee() {
        assertFalse(needsMarquee(textWidthPx = 300, maxWidthPx = 300))
    }

    @Test fun longTextNeedsMarquee() {
        assertTrue(needsMarquee(textWidthPx = 301, maxWidthPx = 300))
    }

    @Test fun longTitleIsShownWhole() {
        compose.setContent {
            LZMusicTheme {
                Box(Modifier.width(100.dp)) {
                    MarqueeText(text = longTitle, style = MaterialTheme.typography.bodyLarge, color = Color.White)
                }
            }
        }
        compose.onNodeWithText(longTitle).assertExists()
    }
}
