package com.thelukez.unsalted

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The app ships as "Unsalted": its id and the app name. */
@RunWith(RobolectricTestRunner::class)
class AppIdentityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun applicationIdIsUnsalted() {
        assertEquals("com.thelukez.unsalted", BuildConfig.APPLICATION_ID)
    }

    @Test fun appNameIsUnsalted() {
        assertEquals("Unsalted", context.getString(R.string.app_name))
    }
}
