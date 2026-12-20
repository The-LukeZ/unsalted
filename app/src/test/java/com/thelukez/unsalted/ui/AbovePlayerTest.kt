package com.thelukez.unsalted.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class AbovePlayerTest {
    @get:Rule val compose = createComposeRule()

    @Test fun insetChangesResizeTheContentWithoutRecomposingIt() {
        var inset by mutableStateOf(0.dp)
        var compositions = 0
        compose.setContent {
            AbovePlayer(bottomInset = { inset }) {
                SideEffect { compositions++ }
                Box(Modifier.fillMaxSize().testTag("content"))
            }
        }
        compose.onNodeWithTag("content").assertHeightIsEqualTo(915.dp)
        val before = compositions
        inset = 120.dp
        compose.waitForIdle()
        // The inset is read when the screen is laid out; the screen is not composed again for it.
        compose.onNodeWithTag("content").assertHeightIsEqualTo(795.dp)
        assertEquals(before, compositions)
        inset = 0.dp
        compose.waitForIdle()
        compose.onNodeWithTag("content").assertHeightIsEqualTo(915.dp)
        assertEquals(before, compositions)
    }
}
