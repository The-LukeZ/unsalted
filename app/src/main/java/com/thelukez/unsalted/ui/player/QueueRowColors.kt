package com.thelukez.unsalted.ui.player

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/** Playing row: a faint tint of the primary accent. */
internal const val CURRENT_TINT_ALPHA = 0.24f

/** Row tint for songs added with "Add to queue"; the queued icon next to the artist carries the meaning too. */
internal const val QUEUED_TINT_ALPHA = 0.22f

/**
 * Row background by state. Tints are composited over the background so the result is opaque:
 * the swipe-to-remove background behind the row must not show through.
 */
internal fun queueRowContainer(
    colors: ColorScheme,
    isCurrent: Boolean,
    isQueued: Boolean,
    isDragging: Boolean,
): Color = when {
    isDragging -> colors.surfaceContainerHighest
    isCurrent -> colors.primary.copy(alpha = CURRENT_TINT_ALPHA).compositeOver(colors.background)
    isQueued -> colors.tertiary.copy(alpha = QUEUED_TINT_ALPHA).compositeOver(colors.background)
    else -> colors.background
}

/** Full-strength color of the accent bar on the row's start edge, or null for plain and dragging rows. */
internal fun queueRowAccent(
    colors: ColorScheme,
    isCurrent: Boolean,
    isQueued: Boolean,
    isDragging: Boolean,
): Color? = when {
    isDragging -> null
    isCurrent -> colors.primary
    isQueued -> colors.tertiary
    else -> null
}
