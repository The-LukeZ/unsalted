package com.thelukez.lzmusic.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import com.thelukez.lzmusic.R

/** Width the strip takes at the end edge. The tabs reserve it so showing or hiding the letters never reflows the list. */
val AlphabetScrollerWidth = 28.dp

/**
 * A vertical letter strip. Tapping or dragging over a letter calls [onJump] with the list index of its section.
 * [sections] pairs each letter with that index, in list order. Each letter is also an accessibility click action.
 * When not [visible] only the empty space is kept, so the list beside it keeps its width.
 */
@Composable
fun AlphabetScroller(
    sections: List<Pair<Char, Int>>,
    onJump: (Int) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    if (!visible) {
        Spacer(modifier.width(AlphabetScrollerWidth))
        return
    }
    val currentSections by rememberUpdatedState(sections)
    val currentOnJump by rememberUpdatedState(onJump)
    var heightPx by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .width(AlphabetScrollerWidth)
            .fillMaxHeight()
            .onSizeChanged { heightPx = it.height }
            .pointerInput(Unit) {
                awaitEachGesture {
                    var lastSection = -1
                    fun jumpTo(y: Float) {
                        val list = currentSections
                        if (list.isEmpty() || heightPx <= 0) return
                        val section = (y / heightPx * list.size).toInt().coerceIn(0, list.lastIndex)
                        if (section != lastSection) {
                            lastSection = section
                            currentOnJump(list[section].second)
                        }
                    }

                    val down = awaitFirstDown()
                    down.consume()
                    jumpTo(down.position.y)
                    do {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull()?.let {
                            jumpTo(it.position.y)
                            it.consume()
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val otherDescription = stringResource(R.string.alphabet_jump_to_other)
        sections.forEach { (letter, index) ->
            val description =
                if (letter == '#') otherDescription else stringResource(R.string.alphabet_jump_to_letter, letter)
            Box(
                modifier = Modifier
                    .weight(1f, fill = true)
                    .clearAndSetSemantics {
                        contentDescription = description
                        onClick {
                            currentOnJump(index)
                            true
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = letter.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
