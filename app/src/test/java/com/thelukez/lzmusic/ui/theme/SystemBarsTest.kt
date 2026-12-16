package com.thelukez.lzmusic.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemBarsTest {
    @Test fun lightThemeWithoutPlayerGetsDarkIcons() {
        assertTrue(barIconsAreDark(darkTheme = false, playerBehind = false))
    }

    @Test fun lightThemeOverThePlayerGetsLightIcons() {
        assertFalse(barIconsAreDark(darkTheme = false, playerBehind = true))
    }

    @Test fun darkThemeAlwaysGetsLightIcons() {
        assertFalse(barIconsAreDark(darkTheme = true, playerBehind = false))
        assertFalse(barIconsAreDark(darkTheme = true, playerBehind = true))
    }
}
