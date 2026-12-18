package com.thelukez.unsalted.ui.player

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class EqualizerLaunchTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun missingAppShowsUnavailableToast() {
        openPhoneEqualizer(context, 1) { throw ActivityNotFoundException() }
        assertEquals("This phone has no equalizer app", ShadowToast.getTextOfLatestToast())
    }

    @Test fun securityExceptionShowsItsOwnToast() {
        openPhoneEqualizer(context, 1) { throw SecurityException("denied") }
        assertEquals("Equalizer could not open", ShadowToast.getTextOfLatestToast())
    }
}
