package com.thelukez.unsalted.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCommandsTest {
    private val own = "com.thelukez.unsalted"

    @Test fun ownPackageIsTrusted() {
        assertTrue(canUseCustomCommands(false, false, own, own))
    }

    @Test fun notificationControllerIsTrusted() {
        assertTrue(canUseCustomCommands(true, false, "com.android.systemui", own))
    }

    @Test fun systemTrustedControllerIsTrusted() {
        assertTrue(canUseCustomCommands(false, true, "com.example.auto", own))
    }

    @Test fun otherPackageIsNotTrusted() {
        assertFalse(canUseCustomCommands(false, false, "com.evil.app", own))
    }

    @Test fun lookalikePackageIsNotTrusted() {
        assertFalse(canUseCustomCommands(false, false, "$own.evil", own))
    }

    @Test fun ownUiCommandsAreOnlyForTheAppsOwnController() {
        assertTrue(canUseOwnUiCommands(false, own, own))
    }

    @Test fun notificationControllerHasNoOwnUiCommands() {
        // Even from the app's own package: the notification gets the play mode and the heart, nothing else.
        assertFalse(canUseOwnUiCommands(true, own, own))
        assertFalse(canUseOwnUiCommands(true, "com.android.systemui", own))
    }

    @Test fun systemTrustedControllerHasNoOwnUiCommands() {
        assertFalse(canUseOwnUiCommands(false, "com.example.auto", own))
    }

    @Test fun otherPackageHasNoOwnUiCommands() {
        assertFalse(canUseOwnUiCommands(false, "com.evil.app", own))
        assertFalse(canUseOwnUiCommands(false, "$own.evil", own))
    }

    @Test fun otherPackageHasNeitherKindOfCustomCommand() {
        assertFalse(canUseCustomCommands(false, false, "com.evil.app", own))
        assertFalse(canUseOwnUiCommands(false, "com.evil.app", own))
    }
}
