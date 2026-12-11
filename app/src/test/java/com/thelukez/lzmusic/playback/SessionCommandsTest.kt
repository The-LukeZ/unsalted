package com.thelukez.lzmusic.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCommandsTest {
    private val own = "com.thelukez.lzmusic"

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
}
