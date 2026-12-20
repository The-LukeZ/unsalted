package com.thelukez.unsalted.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.testing.FakeLibraryRepository
import com.thelukez.unsalted.testing.InMemoryPreferencesDataStore
import com.thelukez.unsalted.ui.theme.UnsaltedTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenSupportTest {
    @get:Rule val compose = createComposeRule()

    private val opened = mutableListOf<String>()

    private fun uriHandler(onOpen: (String) -> Unit) = object : UriHandler {
        override fun openUri(uri: String) = onOpen(uri)
    }

    private fun setScreen(handler: UriHandler = uriHandler { opened += it }) {
        val vm = SettingsViewModel(SettingsRepository(InMemoryPreferencesDataStore()), FakeLibraryRepository())
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                UnsaltedTheme { SettingsScreen(onBack = {}, onOpenLicenses = {}, viewModel = vm) }
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Support Unsalted"))
    }

    @Test fun supportRowOpensTheKofiPage() {
        setScreen()
        compose.onNodeWithText("Support Unsalted").performClick()
        assertEquals(listOf("https://ko-fi.com/lukez"), opened)
    }

    @Test fun noBrowserDoesNotCrash() {
        setScreen(uriHandler { throw android.content.ActivityNotFoundException("no browser") })
        compose.onNodeWithText("Support Unsalted").performClick()
        compose.onNodeWithText("Support Unsalted").assertExists()
    }
}
