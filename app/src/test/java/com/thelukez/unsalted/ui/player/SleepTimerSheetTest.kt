package com.thelukez.unsalted.ui.player

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.thelukez.unsalted.domain.playback.SleepTimerState
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SleepTimerSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test fun customFieldDoneKeyStartsTheTimer() {
        val started = mutableListOf<Int>()
        compose.setContent {
            UnsaltedTheme {
                SleepTimerSheet(
                    timer = SleepTimerState.Off,
                    remainingMs = { null },
                    actions = SleepTimerActions(
                        onStartMinutes = { started += it },
                        onStartEndOfTrack = {},
                        onCancel = {},
                    ),
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Custom…").performClick()
        compose.onNodeWithText("Minutes").performTextInput("25")
        compose.onNodeWithText("Minutes").performImeAction()
        compose.waitForIdle()

        assertEquals(listOf(25), started)
    }

    @Test fun doneKeyWithInvalidMinutesDoesNothing() {
        val started = mutableListOf<Int>()
        compose.setContent {
            UnsaltedTheme {
                SleepTimerSheet(
                    timer = SleepTimerState.Off,
                    remainingMs = { null },
                    actions = SleepTimerActions(
                        onStartMinutes = { started += it },
                        onStartEndOfTrack = {},
                        onCancel = {},
                    ),
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Custom…").performClick()
        compose.onNodeWithText("Minutes").performTextInput("9999")
        compose.onNodeWithText("Minutes").performImeAction()
        compose.waitForIdle()

        assertEquals(emptyList<Int>(), started)
    }
}
