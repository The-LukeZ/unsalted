package com.thelukez.unsalted.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.thelukez.unsalted.R
import com.thelukez.unsalted.domain.playback.SleepTimerState
import com.thelukez.unsalted.playback.SleepTimer

private val PresetMinutes = listOf(15, 30, 45, 60)

/** What the sleep timer sheet can ask the player to do; bound to [PlayerViewModel]. */
data class SleepTimerActions(
    val onStartMinutes: (Int) -> Unit,
    val onStartEndOfTrack: () -> Unit,
    val onCancel: () -> Unit,
)

/**
 * Sleep timer sheet. Off: the presets, end of the current track and a custom duration. Active: the
 * time left and a button to turn the timer off. Every action also closes the sheet via [onDismiss].
 * [remainingMs] is read inside the sheet so the once-a-second tick does not recompose the caller.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    timer: SleepTimerState,
    remainingMs: () -> Long?,
    actions: SleepTimerActions,
    onDismiss: () -> Unit,
) {
    var showCustom by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column {
            when (timer) {
                SleepTimerState.Off -> {
                    PresetMinutes.forEach { minutes ->
                        TimerRow(stringResource(R.string.sleep_minutes, minutes)) {
                            actions.onStartMinutes(minutes)
                            onDismiss()
                        }
                    }
                    TimerRow(stringResource(R.string.sleep_end_of_track)) {
                        actions.onStartEndOfTrack()
                        onDismiss()
                    }
                    TimerRow(stringResource(R.string.sleep_custom)) { showCustom = true }
                }
                is SleepTimerState.Until, SleepTimerState.EndOfTrack -> {
                    val remaining = remainingMs()
                    ListItem(
                        headlineContent = {
                            Text(
                                if (timer is SleepTimerState.Until) {
                                    stringResource(R.string.sleep_remaining, formatRemaining(remaining ?: 0))
                                } else {
                                    stringResource(R.string.sleep_until_track_end)
                                },
                            )
                        },
                        leadingContent = {
                            Icon(painter = painterResource(R.drawable.ic_timer), contentDescription = null)
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    TimerRow(stringResource(R.string.sleep_turn_off)) {
                        actions.onCancel()
                        onDismiss()
                    }
                }
            }
        }
    }
    if (showCustom) {
        CustomMinutesDialog(
            onConfirm = { minutes ->
                showCustom = false
                actions.onStartMinutes(minutes)
                onDismiss()
            },
            onDismiss = { showCustom = false },
        )
    }
}

@Composable
private fun CustomMinutesDialog(onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val minutes = parseCustomMinutes(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sleep_custom_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.sleep_custom_field)) },
                supportingText = { Text(stringResource(R.string.sleep_custom_hint, SleepTimer.MAX_MINUTES)) },
                isError = text.isNotBlank() && minutes == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { minutes?.let(onConfirm) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { minutes?.let(onConfirm) }, enabled = minutes != null) {
                Text(stringResource(R.string.sleep_start))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.sleep_cancel)) }
        },
    )
}

@Composable
private fun TimerRow(label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
