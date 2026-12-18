package com.thelukez.unsalted.ui.player

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.thelukez.unsalted.R
import com.thelukez.unsalted.playback.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SleepTimerFormatTest {
    @Test fun customMinutesBounds() {
        assertEquals(90, parseCustomMinutes(" 90 "))
        assertEquals(1, parseCustomMinutes("1"))
        assertEquals(720, parseCustomMinutes("720"))
        assertNull(parseCustomMinutes("0"))
        assertNull(parseCustomMinutes("721"))
        assertNull(parseCustomMinutes("1.5"))
        assertNull(parseCustomMinutes("-5"))
        assertNull(parseCustomMinutes(""))
        assertNull(parseCustomMinutes("abc"))
        assertNull(parseCustomMinutes("99999999999999"))
    }

    @Test fun remainingFormat() {
        assertEquals("9:05", formatRemaining(545_000))
        assertEquals("1:00:00", formatRemaining(3_600_000))
        assertEquals("0:00", formatRemaining(0))
        assertEquals("0:00", formatRemaining(-1_000))
        assertEquals("59:59", formatRemaining(3_599_000))
        assertEquals("12:00:00", formatRemaining(43_200_000))
    }

    @Test fun fresh15MinutesShows15_00() {
        assertEquals("15:00", formatRemaining(900_000))
        // The first tick after a start is a few ms short of 15 minutes.
        assertEquals("15:00", formatRemaining(899_940))
        assertEquals("14:59", formatRemaining(898_999))
    }

    @Test fun neverShowsZeroBeforeEnd() {
        assertEquals("0:01", formatRemaining(400))
        assertEquals("0:01", formatRemaining(1))
        assertEquals("0:01", formatRemaining(1_000))
        assertEquals("0:02", formatRemaining(1_001))
        assertEquals("0:00", formatRemaining(0))
    }

    @Test fun customHintUsesMaxConstant() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hint = context.getString(R.string.sleep_custom_hint, SleepTimer.MAX_MINUTES)
        assertEquals("Whole minutes, 1 to ${SleepTimer.MAX_MINUTES}", hint)
        assertEquals(SleepTimer.MAX_MINUTES, parseCustomMinutes("${SleepTimer.MAX_MINUTES}"))
        assertNull(parseCustomMinutes("${SleepTimer.MAX_MINUTES + 1}"))
    }
}
