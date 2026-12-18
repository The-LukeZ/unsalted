package com.thelukez.unsalted.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatDurationTest {
    @Test fun zeroIsZeroMinutes() = assertEquals("0:00", formatDuration(0))
    @Test fun padsSeconds() = assertEquals("3:05", formatDuration(185_000))
    @Test fun dropsMilliseconds() = assertEquals("3:05", formatDuration(185_999))
    @Test fun keepsMinutesPastAnHour() = assertEquals("62:05", formatDuration(3_725_000))
    @Test fun negativeClampsToZero() = assertEquals("0:00", formatDuration(-1))
}
