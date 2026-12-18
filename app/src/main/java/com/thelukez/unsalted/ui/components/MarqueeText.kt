package com.thelukez.unsalted.ui.components

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

private val FadeWidth = 24.dp

/** Whether one line of text [textWidthPx] wide overflows [maxWidthPx] and so has to scroll. */
internal fun needsMarquee(textWidthPx: Int, maxWidthPx: Int): Boolean = textWidthPx > maxWidthPx

/**
 * One line of text. When it does not fit, it scrolls horizontally and fades out at the right
 * edge instead of being cut off with an ellipsis. Text that fits stays still and does not fade.
 * A new [key] restarts the scroll from the start; it defaults to [text], and callers
 * that show songs pass the song id, so the next song with the same title restarts it too.
 */
@Composable
fun MarqueeText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    key: Any = text,
) {
    BoxWithConstraints(modifier = modifier) {
        val measurer = rememberTextMeasurer()
        val textWidth = remember(text, style, measurer) {
            measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
        }
        val scrolls = constraints.hasBoundedWidth && needsMarquee(textWidth, constraints.maxWidth)
        if (!scrolls) {
            Text(text = text, style = style, color = color, maxLines = 1, softWrap = false)
        } else {
            key(key) {
                Text(
                    text = text,
                    style = style,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startX = size.width - FadeWidth.toPx(),
                                    endX = size.width,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                        .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500),
                )
            }
        }
    }
}
