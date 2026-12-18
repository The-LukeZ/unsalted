package com.thelukez.unsalted.ui.player

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.thelukez.unsalted.ui.theme.Background
import com.thelukez.unsalted.ui.theme.Coral
import com.thelukez.unsalted.ui.theme.OnDark
import com.thelukez.unsalted.ui.theme.OnDarkVariant
import com.thelukez.unsalted.ui.theme.SurfaceContainerHigh
import com.thelukez.unsalted.ui.theme.Tertiary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

/** Summed RGB distance a tinted row must keep from the placeholder artwork gray. */
private const val MIN_PLACEHOLDER_DISTANCE = 35

class QueueRowColorsTest {
    private val colors = darkColorScheme(
        primary = Coral,
        tertiary = Tertiary,
        background = Background,
        onSurface = OnDark,
        onSurfaceVariant = OnDarkVariant,
        surfaceContainerHigh = SurfaceContainerHigh,
    )

    private fun container(current: Boolean = false, queued: Boolean = false, dragging: Boolean = false) =
        queueRowContainer(colors, isCurrent = current, isQueued = queued, isDragging = dragging)

    @Test fun plainRowUsesBackground() = assertEquals(colors.background, container())

    @Test fun draggingWinsOverEverything() =
        assertEquals(colors.surfaceContainerHighest, container(current = true, queued = true, dragging = true))

    @Test fun currentRowIsPrimaryTintOverBackground() =
        assertEquals(
            colors.primary.copy(alpha = CURRENT_TINT_ALPHA).compositeOver(colors.background),
            container(current = true),
        )

    @Test fun currentWinsOverQueued() =
        assertEquals(container(current = true), container(current = true, queued = true))

    @Test fun queuedRowIsTertiaryTintOverBackground() =
        assertEquals(
            colors.tertiary.copy(alpha = QUEUED_TINT_ALPHA).compositeOver(colors.background),
            container(queued = true),
        )

    @Test fun tintedRowsAreOpaque() {
        assertEquals(1f, container(current = true).alpha, 0f)
        assertEquals(1f, container(queued = true).alpha, 0f)
    }

    @Test fun tintedRowsStandOutFromPlaceholderGray() {
        assertTrue(rgbDistance(colors.surfaceContainerHigh, container(current = true)) >= MIN_PLACEHOLDER_DISTANCE)
        assertTrue(rgbDistance(colors.surfaceContainerHigh, container(queued = true)) >= MIN_PLACEHOLDER_DISTANCE)
    }

    @Test fun textKeepsFourPointFiveContrastOnTintedRows() {
        listOf(container(current = true), container(queued = true)).forEach { row ->
            assertTrue(contrast(colors.onSurface, row) >= 4.5f)
            assertTrue(contrast(colors.onSurfaceVariant, row) >= 4.5f)
        }
        assertTrue(contrast(colors.primary, container(current = true)) >= 4.5f)
    }

    @Test fun accentBarIsFullStrengthPrimaryForCurrent() = assertEquals(colors.primary, accent(current = true))

    @Test fun accentBarIsFullStrengthTertiaryForQueued() = assertEquals(colors.tertiary, accent(queued = true))

    @Test fun currentAccentWinsOverQueued() = assertEquals(colors.primary, accent(current = true, queued = true))

    @Test fun plainAndDraggingRowsHaveNoAccentBar() {
        assertNull(accent())
        assertNull(accent(current = true, queued = true, dragging = true))
    }

    private fun accent(current: Boolean = false, queued: Boolean = false, dragging: Boolean = false) =
        queueRowAccent(colors, isCurrent = current, isQueued = queued, isDragging = dragging)

    private fun rgbDistance(a: Color, b: Color): Int =
        abs(a.red - b.red).times(255).roundToInt() +
            abs(a.green - b.green).times(255).roundToInt() +
            abs(a.blue - b.blue).times(255).roundToInt()

    private fun contrast(a: Color, b: Color): Float {
        val hi = maxOf(a.luminance(), b.luminance()) + 0.05f
        val lo = minOf(a.luminance(), b.luminance()) + 0.05f
        return hi / lo
    }
}
