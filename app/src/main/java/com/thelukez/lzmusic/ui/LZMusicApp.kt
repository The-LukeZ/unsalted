package com.thelukez.lzmusic.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thelukez.lzmusic.ui.permission.AudioPermissionState
import com.thelukez.lzmusic.ui.permission.PermissionScreen
import com.thelukez.lzmusic.ui.permission.rememberAudioPermission

/** App root: audio permission gate, then the library (navigation arrives in Task 10). */
@Composable
fun LZMusicApp() {
    val permission = rememberAudioPermission()
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        if (permission.state == AudioPermissionState.Granted) {
            Box(Modifier.fillMaxSize().padding(innerPadding))
        } else {
            PermissionScreen(
                state = permission.state,
                onRequest = permission::request,
                onOpenSettings = permission::openAppSettings,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}
