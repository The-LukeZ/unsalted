package com.thelukez.lzmusic.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.thelukez.lzmusic.domain.model.Song
import com.thelukez.lzmusic.domain.playback.RepeatMode
import com.thelukez.lzmusic.domain.playback.SleepTimerState
import com.thelukez.lzmusic.domain.playback.sleepTimerStateFrom
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * [PlayerConnection] over a [MediaController]. The controller exists only between [onStart] and [onStop],
 * so the app holds no binding to the service while in the background. Commands issued while connecting
 * wait for the controller; commands after release are dropped. All access is on the main thread.
 */
@Singleton
class MediaControllerPlayerConnection @Inject constructor(
    @ApplicationContext private val context: Context,
) : PlayerConnection {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerState())
    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    private val _audioSessionId = MutableStateFlow<Int?>(null)
    private val _sleepTimer = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)

    /** Bumped on seeks and item changes so a paused position flow re-emits. */
    private val discontinuities = MutableStateFlow(0)

    /** One per connection attempt; null while disconnected. */
    private var connection: CompletableDeferred<MediaController>? = null
    private var connectJob: Job? = null
    private var controller: MediaController? = null

    override val state: StateFlow<PlayerState> = _state
    override val queue: StateFlow<List<QueueEntry>> = _queue
    override val audioSessionId: StateFlow<Int?> = _audioSessionId
    override val sleepTimer: StateFlow<SleepTimerState> = _sleepTimer

    private val controllerListener = object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            applySessionExtras(extras)
        }
    }

    /** One bundle carries both the audio session id and the sleep timer state. */
    private fun applySessionExtras(extras: Bundle) {
        _audioSessionId.value = AudioEffectSession.sessionIdFrom(extras)
        _sleepTimer.value = sleepTimerStateFrom(extras)
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            _state.value = player.toPlayerState()
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                )
            ) {
                _queue.value = player.queueEntries()
            }
            if (events.containsAny(Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                discontinuities.update { it + 1 }
            }
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        if (connection != null) return
        val deferred = CompletableDeferred<MediaController>()
        connection = deferred
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(controllerListener)
            .buildAsync()
        connectJob = scope.launch {
            val connected = try {
                future.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Service refused or failed: drop queued commands and allow a retry on the next start.
                deferred.cancel()
                if (connection === deferred) connection = null
                return@launch
            }
            controller = connected
            connected.addListener(listener)
            applySessionExtras(connected.sessionExtras)
            _state.value = connected.toPlayerState()
            _queue.value = connected.queueEntries()
            // A paused player does not change isPlaying, so position collectors would keep the stale value.
            discontinuities.update { it + 1 }
            deferred.complete(connected)
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        connectJob?.cancel()
        connectJob = null
        connection?.cancel()
        connection = null
        controller?.let {
            it.removeListener(listener)
            it.release()
        }
        controller = null
        _audioSessionId.value = null
        _state.update { it.copy(isConnected = false) }
    }

    private fun withController(block: (MediaController) -> Unit) {
        val pending = connection ?: return
        scope.launch {
            val connected = try {
                pending.await()
            } catch (e: CancellationException) {
                return@launch
            }
            block(connected)
        }
    }

    override fun positionMs(): Flow<Long> =
        positionTicks(_state.map { it.isPlaying }, discontinuities, POSITION_INTERVAL_MS, ::currentPosition)

    private var lastPosition = 0L

    private fun currentPosition(): Long {
        controller?.let { lastPosition = it.currentPosition }
        return lastPosition
    }

    override fun playSongs(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        withController { it.playKeepingUserQueue(songs, startIndex) }
    }

    override fun shuffleSongs(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController {
            it.shuffleModeEnabled = true
            it.playKeepingUserQueue(songs, Random.nextInt(songs.size))
        }
    }

    override fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController { it.addToUserQueue(songs) }
    }

    override fun togglePlayPause() = withController {
        when {
            it.isPlaying -> it.pause()
            it.playbackState == Player.STATE_ENDED -> {
                it.seekToDefaultPosition()
                it.play()
            }
            else -> {
                if (it.playbackState == Player.STATE_IDLE) it.prepare()
                it.play()
            }
        }
    }

    override fun next() = withController { it.seekToNextMediaItem() }
    override fun previous() = withController { it.seekToPrevious() }
    override fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }
    override fun setShuffle(enabled: Boolean) = withController { it.shuffleModeEnabled = enabled }
    override fun setRepeat(mode: RepeatMode) = withController { it.repeatMode = mode.toPlayerRepeatMode() }

    override fun playQueueIndex(index: Int) = withController {
        it.seekToDefaultPosition(index)
        it.play()
    }

    override fun moveQueueItem(from: Int, to: Int) = withController { it.moveMediaItem(from, to) }
    override fun removeQueueItem(index: Int) = withController { it.removeMediaItem(index) }
    override fun clearUserQueue() = withController { it.clearUserQueue() }

    override fun moveInPlayOrder(fromPosition: Int, toPosition: Int) = withController {
        val args = Bundle().apply {
            putInt(SessionCommands.ARG_FROM_POSITION, fromPosition)
            putInt(SessionCommands.ARG_TO_POSITION, toPosition)
        }
        it.sendCustomCommand(SessionCommands.moveInPlayOrder, args)
    }

    override fun startSleepTimer(durationMs: Long) = sendSleepTimerCommand(durationMs)
    override fun startSleepTimerEndOfTrack() = sendSleepTimerCommand(SessionCommands.END_OF_TRACK)

    override fun cancelSleepTimer() = withController {
        it.sendCustomCommand(SessionCommands.cancelSleepTimer, Bundle.EMPTY)
    }

    private fun sendSleepTimerCommand(durationMs: Long) = withController {
        val args = Bundle().apply { putLong(SessionCommands.ARG_DURATION_MS, durationMs) }
        it.sendCustomCommand(SessionCommands.setSleepTimer, args)
    }

    private companion object {
        const val POSITION_INTERVAL_MS = 250L
    }
}

/**
 * Emits [position] when collection starts and whenever [discontinuities] changes, and every [intervalMs]
 * while [isPlaying] is true. Once when paused.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun positionTicks(
    isPlaying: Flow<Boolean>,
    discontinuities: Flow<Int>,
    intervalMs: Long,
    position: () -> Long,
): Flow<Long> =
    combine(isPlaying.distinctUntilChanged(), discontinuities) { playing, _ -> playing }
        .flatMapLatest { playing ->
            flow {
                emit(position())
                while (playing) {
                    delay(intervalMs)
                    emit(position())
                }
            }
        }
