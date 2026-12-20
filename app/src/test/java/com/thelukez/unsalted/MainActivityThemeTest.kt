package com.thelukez.unsalted

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.thelukez.unsalted.data.repository.SettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The app draws nothing until the stored appearance is read, so it never draws in the wrong theme first. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainActivityThemeTest {
    @get:Rule val compose = createComposeRule()

    /** A store whose first read is held back until [release] completes. */
    private class GatedDataStore(private val release: CompletableDeferred<Unit>) : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow {
            release.await()
            emit(emptyPreferences())
        }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            error("not used")
    }

    @Test fun noContentUntilAppearanceLoaded() {
        val release = CompletableDeferred<Unit>()
        val settings = SettingsRepository(GatedDataStore(release))
        compose.setContent {
            AppearanceGate(settings) { Box(Modifier.testTag(LibraryStandInTag)) }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(LibraryStandInTag).assertDoesNotExist()

        release.complete(Unit)
        compose.waitForIdle()
        compose.onNodeWithTag(LibraryStandInTag).assertExists()
    }

    private companion object {
        const val LibraryStandInTag = "library"
    }
}
