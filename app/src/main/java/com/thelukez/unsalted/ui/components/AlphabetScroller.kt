package com.thelukez.unsalted.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.thelukez.unsalted.R
import kotlin.math.roundToInt

/**
 * Width the strip takes at the end edge. The tabs reserve it so showing or hiding the letters never reflows the list.
 */
val AlphabetScrollerWidth = 28.dp

/** Test tag of the letter bubble shown while the strip is touched. */
internal const val AlphabetBubbleTag = "alphabet_bubble"

private val BubbleSize = 60.dp
private val BubbleGap = 8.dp

/** Section under [y] when the strip is [heightPx] tall and has [count] equal slots, or -1 when there is none. */
internal fun alphabetSectionAt(y: Float, heightPx: Int, count: Int): Int {
    if (count <= 0 || heightPx <= 0) return -1
    return (y / heightPx * count).toInt().coerceIn(0, count - 1)
}

/** Top edge for a bubble of [bubbleHeightPx] centred on [fingerY], kept inside a strip [heightPx] tall. */
internal fun alphabetBubbleTop(fingerY: Float, bubbleHeightPx: Int, heightPx: Int): Int {
    val centred = (fingerY - bubbleHeightPx / 2f).roundToInt()
    return centred.coerceIn(0, maxOf(0, heightPx - bubbleHeightPx))
}

/**
 * A vertical letter strip. Tapping or dragging over a letter calls [onJump] with the list index of its section.
 * [sections] pairs each letter with that index, in list order. Each letter is also an accessibility click action.
 * While touched, a bubble to the left of the strip shows the letter under the finger.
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
    var pressed by remember { mutableStateOf(false) }
    var activeSection by remember { mutableIntStateOf(-1) }
    // Kept after release so the bubble still shows its letter while it fades out.
    var bubbleLetter by remember { mutableStateOf<Char?>(null) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    val gapPx = with(LocalDensity.current) { BubbleGap.roundToPx() }

    Box(modifier = modifier.width(AlphabetScrollerWidth).fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(AlphabetScrollerWidth)
                .fillMaxHeight()
                .onSizeChanged { heightPx = it.height }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        var lastSection = -1
                        fun jumpTo(y: Float) {
                            val list = currentSections
                            val section = alphabetSectionAt(y, heightPx, list.size)
                            if (section < 0) return
                            fingerY = y
                            activeSection = section
                            bubbleLetter = list[section].first
                            if (section != lastSection) {
                                lastSection = section
                                currentOnJump(list[section].second)
                            }
                        }

                        try {
                            val down = awaitFirstDown()
                            down.consume()
                            pressed = true
                            jumpTo(down.position.y)
                            do {
                                val event = awaitPointerEvent()
                                event.changes.firstOrNull()?.let {
                                    jumpTo(it.position.y)
                                    it.consume()
                                }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            pressed = false
                        }
                    }
                },
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val otherDescription = stringResource(R.string.alphabet_jump_to_other)
            sections.forEachIndexed { position, (letter, index) ->
                val description =
                    if (letter == '#') otherDescription else stringResource(R.string.alphabet_jump_to_letter, letter)
                val active = pressed && position == activeSection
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
                        color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                        fontWeight = if (active) FontWeight.ExtraBold else null,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        // Zero-size overlay placed left of the strip: it never takes space or touches from the list.
        Box(
            modifier = Modifier.layout { measurable, _ ->
                val placeable = measurable.measure(Constraints())
                layout(0, 0) {
                    placeable.place(
                        x = -(placeable.width + gapPx),
                        y = alphabetBubbleTop(fingerY, placeable.height, heightPx),
                    )
                }
            },
        ) {
            AnimatedVisibility(visible = pressed && bubbleLetter != null, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    modifier = Modifier
                        .size(BubbleSize)
                        .testTag(AlphabetBubbleTag)
                        // Decorative: the strip letters already carry the semantics.
                        .clearAndSetSemantics {},
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shadowElevation = 4.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = (bubbleLetter ?: ' ').toString(),
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}
