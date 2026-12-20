package com.thelukez.unsalted.ui.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.domain.model.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLocaleControllerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun setThenCurrentRoundTripsEveryLanguage() {
        for (language in AppLanguage.entries) {
            AppLocaleController.set(context, language)
            assertEquals(language, AppLocaleController.current(context))
        }
    }

    @Test fun systemDefaultClearsTheChoice() {
        AppLocaleController.set(context, AppLanguage.German)
        AppLocaleController.set(context, AppLanguage.System)
        assertEquals(AppLanguage.System, AppLocaleController.current(context))
    }
}
