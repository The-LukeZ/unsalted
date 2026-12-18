package com.thelukez.unsalted.ui.permission

import com.thelukez.unsalted.ui.permission.AudioPermissionState.Denied
import com.thelukez.unsalted.ui.permission.AudioPermissionState.Granted
import com.thelukez.unsalted.ui.permission.AudioPermissionState.NotGranted
import com.thelukez.unsalted.ui.permission.AudioPermissionState.PermanentlyDenied
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioPermissionTest {
    @Test fun grantedAfterRequest() = assertEquals(Granted, audioPermissionAfterRequest(true, false))
    @Test fun deniedOnceCanAskAgain() = assertEquals(Denied, audioPermissionAfterRequest(false, true))
    @Test fun deniedWithoutRationaleIsPermanent() = assertEquals(PermanentlyDenied, audioPermissionAfterRequest(false, false))
    @Test fun grantInSettingsIsPickedUpOnResume() = assertEquals(Granted, audioPermissionOnResume(PermanentlyDenied, true))
    @Test fun resumeWithoutGrantKeepsPermanentState() = assertEquals(PermanentlyDenied, audioPermissionOnResume(PermanentlyDenied, false))
    @Test fun revokedWhileGrantedFallsBack() = assertEquals(NotGranted, audioPermissionOnResume(Granted, false))
}
