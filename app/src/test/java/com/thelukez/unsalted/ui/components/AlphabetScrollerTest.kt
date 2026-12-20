package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlphabetScrollerTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun sectionAtMapsYToEqualSlots() {
        assertEquals(0, alphabetSectionAt(0f, 100, 4))
        assertEquals(0, alphabetSectionAt(24.9f, 100, 4))
        assertEquals(1, alphabetSectionAt(25f, 100, 4))
        assertEquals(3, alphabetSectionAt(99f, 100, 4))
    }

    @Test
    fun sectionAtClampsOutsideTheStrip() {
        assertEquals(0, alphabetSectionAt(-50f, 100, 4))
        assertEquals(3, alphabetSectionAt(500f, 100, 4))
    }

    @Test
    fun sectionAtIsNoneWithoutSectionsOrHeight() {
        assertEquals(-1, alphabetSectionAt(10f, 100, 0))
        assertEquals(-1, alphabetSectionAt(10f, 0, 4))
    }

    @Test
    fun bubbleTopCentresOnFingerAndStaysOnScreen() {
        assertEquals(170, alphabetBubbleTop(200f, 60, 1000))
        assertEquals(0, alphabetBubbleTop(5f, 60, 1000))
        assertEquals(940, alphabetBubbleTop(995f, 60, 1000))
        assertEquals(0, alphabetBubbleTop(10f, 60, 40))
    }

    private val sections = listOf('#' to 0, 'A' to 3, 'B' to 7, 'C' to 9)

    private fun setScroller(jumps: MutableList<Int> = mutableListOf()) {
        compose.setContent {
            UnsaltedTheme {
                Box(Modifier.height(400.dp).width(200.dp)) {
                    Box(Modifier.align(Alignment.CenterEnd)) {
                        AlphabetScroller(
                            sections = sections,
                            onJump = { jumps += it },
                            modifier = Modifier.testTag("scroller").height(400.dp),
                        )
                    }
                }
            }
        }
    }

    private fun bubbleLetter(letter: String) = hasText(letter) and hasAnyAncestor(hasTestTag(AlphabetBubbleTag))

    @Test
    fun bubbleShowsLetterWhilePressedAndHidesAfterRelease() {
        val jumps = mutableListOf<Int>()
        setScroller(jumps)
        compose.onAllNodesWithTag(AlphabetBubbleTag, useUnmergedTree = true).assertCountEquals(0)

        compose.onNodeWithTag("scroller").performTouchInput {
            down(Offset(width / 2f, height * 0.4f))
        }
        compose.waitForIdle()
        compose.onAllNodesWithTag(AlphabetBubbleTag, useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodes(bubbleLetter("A"), useUnmergedTree = true).assertCountEquals(1)

        compose.onNodeWithTag("scroller").performTouchInput { moveTo(Offset(width / 2f, height * 0.9f)) }
        compose.waitForIdle()
        compose.onAllNodes(bubbleLetter("C"), useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodes(bubbleLetter("A"), useUnmergedTree = true).assertCountEquals(0)
        assertEquals(listOf(3, 9), jumps)

        compose.onNodeWithTag("scroller").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        compose.onAllNodesWithTag(AlphabetBubbleTag, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun bubbleShowsHashForTheOtherSection() {
        setScroller()
        compose.onNodeWithTag("scroller").performTouchInput { down(Offset(width / 2f, 2f)) }
        compose.waitForIdle()
        compose.onAllNodes(bubbleLetter("#"), useUnmergedTree = true).assertCountEquals(1)
    }
}
