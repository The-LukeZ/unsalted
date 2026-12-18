package com.thelukez.unsalted.ui.support

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import com.thelukez.unsalted.R
import com.thelukez.unsalted.data.repository.SettingsRepository
import com.thelukez.unsalted.domain.settings.SUPPORT_URL
import kotlinx.coroutines.launch

/** Asks for a tip. "Open Ko-fi" and "Not now" both end the prompt; the caller starts the next 30 day wait. */
@Composable
fun TipPromptDialog(onOpenSupport: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tip_prompt_title)) },
        text = { Text(stringResource(R.string.tip_prompt_body)) },
        confirmButton = { TextButton(onClick = onOpenSupport) { Text(stringResource(R.string.tip_prompt_open)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.tip_prompt_dismiss)) } },
    )
}

/**
 * Shows [TipPromptDialog] once the prompt is due (see `shouldShowTipPrompt`). Checked when this enters the
 * composition, so it never opens over something the user is already editing.
 */
@Composable
fun TipPromptHost(settings: SettingsRepository) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var show by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val installedMs = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0)).firstInstallTime
        show = settings.tipPromptDue(System.currentTimeMillis(), installedMs)
    }
    if (show) {
        TipPromptDialog(
            onOpenSupport = {
                show = false
                scope.launch { settings.markTipPromptShown(System.currentTimeMillis()) }
                openSupportPage(uriHandler, context)
            },
            onDismiss = {
                show = false
                scope.launch { settings.markTipPromptShown(System.currentTimeMillis()) }
            },
        )
    }
}

/** Opens [SUPPORT_URL] in the default browser; with no browser installed, shows a toast instead. */
internal fun openSupportPage(uriHandler: UriHandler, context: Context) {
    try {
        uriHandler.openUri(SUPPORT_URL)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.no_browser, Toast.LENGTH_SHORT).show()
    } catch (_: IllegalArgumentException) {
        // AndroidUriHandler wraps ActivityNotFoundException in an IllegalArgumentException.
        Toast.makeText(context, R.string.no_browser, Toast.LENGTH_SHORT).show()
    }
}
