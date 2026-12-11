package com.thelukez.lzmusic.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
}
