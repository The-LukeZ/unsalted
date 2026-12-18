package com.thelukez.unsalted.playback

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.thelukez.unsalted.data.repository.PlayStatsRepository
import com.thelukez.unsalted.domain.playback.ListenCounter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Counts a play when a library song has been listened to for half its length or 4 minutes. Every media item
 * transition starts a new occurrence, repeat-one loops included; a seek inside the item does not. One timer
 * runs only while the player is playing, so there is no polling. Use on the main thread, with a main-thread
 * [scope]. A count is written in [writeScope], which must outlive the service (the app scope) so the write of a
 * play counted as the service goes away is not cancelled with [scope]. [clock] is `SystemClock.elapsedRealtime`.
 */
class PlayCountTracker(
    private val player: Player,
    private val stats: PlayStatsRepository,
    private val scope: CoroutineScope,
    private val writeScope: CoroutineScope = scope,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : Player.Listener {
    private val counter = ListenCounter()
    private var timer: Job? = null

    init {
        player.addListener(this)
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        flushCounted()
        counter.startItem(
            songId = mediaItem?.mediaId?.toLongOrNull(),
            durationMs = mediaItem?.mediaMetadata?.durationMs ?: 0L,
            nowMs = clock(),
            playing = player.isPlaying,
        )
        rearm()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        counter.setPlaying(isPlaying, clock())
        rearm()
    }

    /** Stops the tracker. A play whose threshold was crossed but not yet written is written first. */
    fun release() {
        flushCounted()
        player.removeListener(this)
        timer?.cancel()
        timer = null
    }

    /** Records the current occurrence if it has reached its threshold by now. */
    private fun flushCounted() {
        val songId = counter.takeCounted(clock()) ?: return
        // Room's suspend functions run on their own thread, so no dispatcher is needed here.
        writeScope.launch {
            try {
                stats.recordPlay(songId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not record a play of song $songId", e)
            }
        }
    }

    /** Waits for the playing time left, only while playing; replaces any earlier wait. */
    private fun rearm() {
        timer?.cancel()
        timer = null
        if (!player.isPlaying) return
        if (counter.remainingMs(clock()) == null) return
        timer = scope.launch {
            // The delay can end a little early; ask again until the counter agrees.
            while (true) {
                val remaining = counter.remainingMs(clock()) ?: break
                if (remaining > 0) {
                    delay(remaining)
                } else {
                    flushCounted()
                }
            }
        }
    }

    private companion object {
        const val TAG = "PlayCountTracker"
    }
}
