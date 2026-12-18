package com.thelukez.unsalted.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TipPromptTest {
    private val day = 24L * 60 * 60 * 1000
    private val installed = 1_000_000_000_000L

    @Test fun supportUrlIsTheKofiPage() = assertEquals("https://ko-fi.com/lukez", SUPPORT_URL)

    @Test fun justInstalledShowsNothing() = assertFalse(shouldShowTipPrompt(installed, installed, null))

    @Test fun sixDaysAfterInstallShowsNothing() =
        assertFalse(shouldShowTipPrompt(installed + 6 * day, installed, null))

    @Test fun sevenDaysAfterInstallShows() = assertTrue(shouldShowTipPrompt(installed + 7 * day, installed, null))

    @Test fun afterAShownPromptWaitsThirtyDays() {
        val shown = installed + 8 * day
        assertFalse(shouldShowTipPrompt(shown + 29 * day, installed, shown))
        assertTrue(shouldShowTipPrompt(shown + 30 * day, installed, shown))
    }

    @Test fun clockSetBackNeverShows() {
        assertFalse(shouldShowTipPrompt(installed - 60 * day, installed, null))
        val shown = installed + 8 * day
        assertFalse(shouldShowTipPrompt(shown - 60 * day, installed, shown))
    }
}
