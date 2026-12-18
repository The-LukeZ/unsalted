package com.thelukez.unsalted.data.mediastore

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Trailing debounce: [action] runs once, [debounceMs] after the last [notifyChanged] of a burst.
 * Runs never overlap. A change that arrives while [action] runs is kept (conflated to one) and
 * causes exactly one follow-up run, debounced again.
 */
class DebouncedTrigger(
    private val scope: CoroutineScope,
    private val debounceMs: Long,
    private val action: suspend () -> Unit,
    private val onError: (Exception) -> Unit = {},
) {
    private val signal = Channel<Unit>(Channel.CONFLATED)

    /** Starts the loop on [scope]. Call once. */
    fun start() {
        scope.launch {
            for (ignored in signal) {
                // Wait until no further change arrives for debounceMs.
                while (withTimeoutOrNull(debounceMs) { signal.receive() } != null) Unit
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    onError(e)
                }
            }
        }
    }

    /** Thread-safe and non-blocking. */
    fun notifyChanged() {
        signal.trySend(Unit)
    }
}
