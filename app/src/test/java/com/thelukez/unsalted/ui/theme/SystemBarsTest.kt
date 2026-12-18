package com.thelukez.unsalted.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    @Test fun lightThemeQueueOpenMakesBothBarIconsDark() {
        assertEquals(
            BarsOverPlayer(statusBar = false, navigationBar = false),
            barsOverPlayer(expanded = true, showQueue = true, lightTheme = true, dockCoversNavigationBar = true),
        )
    }

    @Test fun darkThemeQueueKeepsBarIconsLight() {
        assertEquals(
            BarsOverPlayer(statusBar = true, navigationBar = true),
            barsOverPlayer(expanded = true, showQueue = true, lightTheme = false, dockCoversNavigationBar = true),
        )
    }

    @Test fun lightThemeExpandedWithoutQueueKeepsBarIconsLight() {
        assertEquals(
            BarsOverPlayer(statusBar = true, navigationBar = true),
            barsOverPlayer(expanded = true, showQueue = false, lightTheme = true, dockCoversNavigationBar = true),
        )
    }

    @Test fun closingTheQueueBringsTheLightIconsBack() {
        val open = barsOverPlayer(expanded = true, showQueue = true, lightTheme = true, dockCoversNavigationBar = true)
        val closed = barsOverPlayer(expanded = true, showQueue = false, lightTheme = true, dockCoversNavigationBar = true)
        assertNotEquals(open, closed)
        assertEquals(BarsOverPlayer(statusBar = true, navigationBar = true), closed)
    }

    @Test fun collapsedWithTheQueueFlagStillSetKeepsTheDockIconsLight() {
        assertEquals(
            BarsOverPlayer(statusBar = false, navigationBar = true),
            barsOverPlayer(expanded = false, showQueue = true, lightTheme = true, dockCoversNavigationBar = true),
        )
        assertEquals(
            BarsOverPlayer(statusBar = false, navigationBar = false),
            barsOverPlayer(expanded = false, showQueue = true, lightTheme = true, dockCoversNavigationBar = false),
        )
    }
}
