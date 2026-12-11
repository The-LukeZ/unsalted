package com.thelukez.lzmusic.ui.player

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.thelukez.lzmusic.ui.theme.Background
import com.thelukez.lzmusic.ui.theme.Coral
import com.thelukez.lzmusic.ui.theme.OnDark
import com.thelukez.lzmusic.ui.theme.OnDarkVariant
import com.thelukez.lzmusic.ui.theme.SurfaceContainerHigh
import com.thelukez.lzmusic.ui.theme.Tertiary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
        assertEquals(colors.primary.copy(alpha = CURRENT_TINT_ALPHA).compositeOver(colors.background), container(current = true))

    @Test fun currentWinsOverQueued() = assertEquals(container(current = true), container(current = true, queued = true))

    @Test fun queuedRowIsTertiaryTintOverBackground() =
        assertEquals(colors.tertiary.copy(alpha = QUEUED_TINT_ALPHA).compositeOver(colors.background), container(queued = true))

    @Test fun tintedRowsAreOpaque() {
        assertEquals(1f, container(current = true).alpha, 0f)
        assertEquals(1f, container(queued = true).alpha, 0f)
    }

    @Test fun tintedRowsDifferFromPlaceholderGray() {
        assertNotEquals(colors.surfaceContainerHigh, container(current = true))
        assertNotEquals(colors.surfaceContainerHigh, container(queued = true))
    }

    @Test fun textKeepsFourPointFiveContrastOnTintedRows() {
        listOf(container(current = true), container(queued = true)).forEach { row ->
            assertTrue(contrast(colors.onSurface, row) >= 4.5)
            assertTrue(contrast(colors.onSurfaceVariant, row) >= 4.5)
            assertTrue(contrast(colors.primary, container(current = true)) >= 4.5)
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val hi = maxOf(a.luminance(), b.luminance()) + 0.05f
        val lo = minOf(a.luminance(), b.luminance()) + 0.05f
        return hi / lo
    }
}
