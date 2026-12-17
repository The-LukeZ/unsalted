package com.thelukez.lzmusic

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The app ships as "Unsalted": its id and every user-visible string that names the app. */
@RunWith(RobolectricTestRunner::class)
class AppIdentityTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun applicationIdIsUnsalted() {
        assertEquals("com.thelukez.unsalted", BuildConfig.APPLICATION_ID)
    }

    @Test fun appNameIsUnsalted() {
        assertEquals("Unsalted", context.getString(R.string.app_name))
    }

    @Test fun noStringStillNamesTheOldApp() {
        listOf(R.string.permission_title, R.string.permission_body, R.string.permission_body_permanent)
            .forEach { id -> assertFalse(context.getString(id), context.getString(id).contains("LZMusic")) }
    }
}
