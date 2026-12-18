package com.thelukez.unsalted.ui.tags

import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelukez.unsalted.R
import com.thelukez.unsalted.data.tags.TagBatchState
import com.thelukez.unsalted.data.tags.TagEditCoordinator
import com.thelukez.unsalted.ui.player.MiniPlayerHeight
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class TagBatchViewModel @Inject constructor(private val coordinator: TagEditCoordinator) : ViewModel() {
    val state: StateFlow<TagBatchState> = coordinator.state

    fun dismissSummary() = coordinator.dismissSummary()
}

/** A batch with problems is summed up in a dialog; a clean one only in a toast that goes away by itself. */
val TagBatchState.Finished.needsSummaryDialog: Boolean
    get() = problems.isNotEmpty()

/**
 * App-wide view of a tag edit batch: a progress banner above the mini-player while it runs (only the banner
 * itself takes touches, so the rest of the app stays usable) with the screen kept on, then the result: a toast
 * when every song was saved, a summary dialog when there were problems. [playerVisible] and [bottomBarHeight]
 * place the banner like the docked mini-player is placed.
 */
@Composable
fun TagBatchDialogs(
    playerVisible: Boolean,
    bottomBarHeight: Dp,
    modifier: Modifier = Modifier,
    viewModel: TagBatchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val running = state as? TagBatchState.Running

    val window = LocalActivity.current?.window
    DisposableEffect(window, running != null) {
        if (running != null) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    if (running != null) {
        val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val bottom = maxOf(bottomBarHeight, navigationBar) + if (playerVisible) MiniPlayerHeight else 0.dp
        Box(modifier.fillMaxSize().padding(bottom = bottom + 8.dp), contentAlignment = Alignment.BottomCenter) {
            ProgressBanner(running)
        }
    }

    val finished = state as? TagBatchState.Finished
    val context = LocalContext.current
    LaunchedEffect(finished) {
        if (finished == null || finished.needsSummaryDialog) return@LaunchedEffect
        val text = context.resources.getQuantityString(R.plurals.tag_batch_saved, finished.succeeded, finished.succeeded)
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.dismissSummary()
    }
    if (finished != null && finished.needsSummaryDialog) {
        SummaryDialog(finished, onDismiss = viewModel::dismissSummary)
    }
}

@Composable
private fun ProgressBanner(running: TagBatchState.Running) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.tag_batch_progress, running.done, running.total))
            LinearProgressIndicator(
                progress = { if (running.total == 0) 0f else running.done.toFloat() / running.total },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SummaryDialog(finished: TagBatchState.Finished, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tag_batch_summary_title)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(pluralStringResource(R.plurals.tag_batch_saved, finished.succeeded, finished.succeeded))
                if (finished.problems.isNotEmpty()) {
                    Text(stringResource(R.string.tag_batch_problems))
                    for (problem in finished.problems) {
                        Text(
                            text = stringResource(R.string.tag_batch_problem, problem.displayName, problem.message),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.tag_ok)) } },
    )
}
