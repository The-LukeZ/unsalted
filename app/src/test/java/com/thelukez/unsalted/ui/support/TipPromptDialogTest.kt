package com.thelukez.unsalted.ui.support

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TipPromptDialogTest {
    @get:Rule val compose = createComposeRule()

    private var opened = 0
    private var dismissed = 0

    private fun setDialog() {
        compose.setContent {
            UnsaltedTheme { TipPromptDialog(onOpenSupport = { opened++ }, onDismiss = { dismissed++ }) }
        }
    }

    @Test fun showsTitleBodyAndBothButtons() {
        setDialog()
        compose.onNodeWithText("Enjoying Unsalted?").assertExists()
        compose.onNodeWithText("Unsalted is free. If you like it, you can leave a tip on Ko-fi.").assertExists()
        compose.onNodeWithText("Open Ko-fi").assertExists()
        compose.onNodeWithText("Not now").assertExists()
    }

    @Test fun openKofiCallsOnOpenSupportOnly() {
        setDialog()
        compose.onNodeWithText("Open Ko-fi").performClick()
        assertEquals(1, opened)
        assertEquals(0, dismissed)
    }

    @Test fun notNowCallsOnDismissOnly() {
        setDialog()
        compose.onNodeWithText("Not now").performClick()
        assertEquals(0, opened)
        assertEquals(1, dismissed)
    }
}
