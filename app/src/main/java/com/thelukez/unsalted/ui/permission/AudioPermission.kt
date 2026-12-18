package com.thelukez.unsalted.ui.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

const val AUDIO_PERMISSION = Manifest.permission.READ_MEDIA_AUDIO

enum class AudioPermissionState { Granted, NotGranted, Denied, PermanentlyDenied }

/**
 * State after the system permission dialog returns. Android stops showing the dialog once the
 * user picked "Don't allow" twice and answers "denied" immediately, without a rationale.
 */
fun audioPermissionAfterRequest(granted: Boolean, shouldShowRationale: Boolean): AudioPermissionState = when {
    granted -> AudioPermissionState.Granted
    shouldShowRationale -> AudioPermissionState.Denied
    else -> AudioPermissionState.PermanentlyDenied
}

/** Re-check on resume: picks up a grant made in Settings, or a revoke while the app was away. */
fun audioPermissionOnResume(current: AudioPermissionState, granted: Boolean): AudioPermissionState = when {
    granted -> AudioPermissionState.Granted
    current == AudioPermissionState.Granted -> AudioPermissionState.NotGranted
    else -> current
}

@Stable
class AudioPermissionController internal constructor(
    private val context: Context,
    private val launch: () -> Unit,
    stateHolder: () -> AudioPermissionState,
) {
    private val readState = stateHolder
    val state: AudioPermissionState get() = readState()

    fun request() = launch()

    fun openAppSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun Context.hasAudioPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, AUDIO_PERMISSION) == PackageManager.PERMISSION_GRANTED

@Composable
fun rememberAudioPermission(): AudioPermissionController {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var state by rememberSaveable {
        mutableStateOf(if (context.hasAudioPermission()) AudioPermissionState.Granted else AudioPermissionState.NotGranted)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val rationale = activity?.shouldShowRequestPermissionRationale(AUDIO_PERMISSION) ?: false
        state = audioPermissionAfterRequest(granted, rationale)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        state = audioPermissionOnResume(state, context.hasAudioPermission())
    }
    return remember(context, launcher) {
        AudioPermissionController(context, { launcher.launch(AUDIO_PERMISSION) }) { state }
    }
}
