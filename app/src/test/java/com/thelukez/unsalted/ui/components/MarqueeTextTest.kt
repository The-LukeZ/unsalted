package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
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
            UnsaltedTheme {
                Box(Modifier.width(100.dp)) {
                    MarqueeText(text = longTitle, style = MaterialTheme.typography.bodyLarge, color = Color.White)
                }
            }
        }
        // The accessibility text always holds the whole title, so look at the drawn text: no "..." at its end.
        val layouts = mutableListOf<TextLayoutResult>()
        val node = compose.onNodeWithText(longTitle).fetchSemanticsNode()
        assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
        assertFalse("title was cut off with an ellipsis", layouts.single().isLineEllipsized(0))
    }

    // The same title on the next song must start from the left again: the key is the song, not the text.
    @Test fun marqueeRestartsOnSongChangeWithSameTitle() {
        var songId by mutableStateOf(1L)
        // Infinite animations run only while the test clock is under manual control.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            UnsaltedTheme {
                Box(Modifier.width(100.dp).testTag("marquee")) {
                    MarqueeText(
                        text = longTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        key = songId,
                    )
                }
            }
        }
        fun snapshot() = compose.onNodeWithTag("marquee").captureToImage().toPixelMap()
        fun samePixels(a: PixelMap, b: PixelMap) =
            (0 until a.height).all { y -> (0 until a.width).all { x -> a[x, y] == b[x, y] } }

        compose.mainClock.advanceTimeByFrame()
        val atStart = snapshot()
        compose.mainClock.advanceTimeBy(4_000)
        val scrolled = snapshot()
        assertFalse("title did not scroll", samePixels(atStart, scrolled))

        songId = 2L
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        assertTrue("title back at the start", samePixels(atStart, snapshot()))
    }
}
