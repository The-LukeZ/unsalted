package com.thelukez.unsalted.ui.licenses

import android.content.Context
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.testing.FakeLibraryRepository
import com.thelukez.unsalted.testing.InMemoryPreferencesDataStore
import com.thelukez.unsalted.ui.settings.SettingsScreen
import com.thelukez.unsalted.ui.settings.SettingsViewModel
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LicensesScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun settingsRowOpensTheLicenses() {
        var opened = 0
        val vm = SettingsViewModel(SettingsRepository(InMemoryPreferencesDataStore()), FakeLibraryRepository())
        compose.setContent {
            UnsaltedTheme { SettingsScreen(onBack = {}, onOpenLicenses = { opened++ }, viewModel = vm) }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Open source licenses"))
        compose.onNodeWithText("Open source licenses").performClick()
        assertEquals(1, opened)
    }

    @Test fun screenShowsTheNoticeAndTheLicenseText() {
        val texts = LicenseTexts(ApplicationProvider.getApplicationContext<Context>())
        val vm = LicensesViewModel(texts, Dispatchers.Unconfined)
        compose.setContent { UnsaltedTheme { LicensesScreen(onBack = {}, viewModel = vm) } }
        compose.waitForIdle()
        compose.onNodeWithText("JAudioTagger 3.0.1").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("GNU LESSER GENERAL PUBLIC LICENSE Version 2.1, February 1999"))
        compose.onNodeWithText("GNU LESSER GENERAL PUBLIC LICENSE Version 2.1, February 1999").assertExists()
    }
}
