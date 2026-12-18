package com.thelukez.unsalted.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.thelukez.unsalted.data.artwork.ArtworkVersions
import com.thelukez.unsalted.domain.model.Song
import com.thelukez.unsalted.domain.playback.RepeatMode
import com.thelukez.unsalted.domain.playback.SleepTimerState
import com.thelukez.unsalted.domain.playback.sleepTimerStateFrom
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.random.Random

/**
 * [PlayerConnection] over a [MediaController]. The controller exists only between [onStart] and [onStop],
 * so the app holds no binding to the service while in the background. Commands issued while connecting
 * wait for the controller; commands after release are dropped. All access is on the main thread.
 * [buildController] connects to the service; tests pass one that connects to their own session, and their own
 * [clock] (milliseconds, monotonic).
 */
@Singleton
class MediaControllerPlayerConnection internal constructor(
    private val artworkVersions: ArtworkVersions,
    private val buildController: (MediaController.Listener) -> ListenableFuture<MediaController>,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : PlayerConnection {

    @Inject constructor(
        @ApplicationContext context: Context,
        artworkVersions: ArtworkVersions,
    ) : this(artworkVersions, { listener ->
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        MediaController.Builder(context, token).setListener(listener).buildAsync()
    })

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

    /** Tag edit refreshes that arrived while disconnected, by song ID, and the hold to resume; see [refreshSongs]. */
    private val pendingSongs = LinkedHashMap<Long, Song>()
    private var pendingHold: EditHold? = null
    private var pendingHoldAtMs = 0L

    /**
     * The hold of the song a tag write is stopping, from [holdForEdit] until the [refreshSongs] that resumes it, and
     * when it started. Play commands for that song are not run meanwhile; see [togglePlayPause].
     */
    private var activeHold: EditHold? = null
    private var activeHoldAtMs = 0L

    /** True when play was pressed during the hold: the held song plays after the write even if it was paused. */
    private var playQueuedDuringHold = false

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
        _audioSessionId.value = AudioEffectSession.sessionIdFrom(extras, known = _audioSessionId.value)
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
        val future = buildController(controllerListener)
        connectJob = scope.launch {
            val connected = try {
                future.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Service refused or failed: drop queued commands and allow a retry on the next start.
                Log.w(TAG, "Connecting to the playback service failed", e)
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
            applyPendingRefresh(connected)
            deferred.complete(connected)
        }
    }

    private fun applyPendingRefresh(connected: MediaController) {
        if (pendingSongs.isEmpty() && pendingHold == null) return
        val songs = pendingSongs.values.toList()
        val hold = pendingHold?.takeIf { clock() - pendingHoldAtMs <= PENDING_HOLD_MAX_AGE_MS }
        pendingSongs.clear()
        pendingHold = null
        connected.refresh(songs, hold)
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
        // Not playing any more as far as position collectors can tell, so their ticker stops.
        _state.update { it.copy(isConnected = false, isPlaying = false) }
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

    /** Carries the song's artwork version, so an edited cover is not served from a cache. */
    private fun Song.toVersionedMediaItem(): MediaItem = toMediaItem(artworkVersions.songVersion(id))

    override fun playSongs(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        withController { it.playKeepingUserQueue(songs, startIndex) { song -> song.toVersionedMediaItem() } }
    }

    override fun shuffleSongs(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController {
            it.shuffleModeEnabled = true
            it.playKeepingUserQueue(songs, Random.nextInt(songs.size)) { song -> song.toVersionedMediaItem() }
        }
    }

    override fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController { it.addToUserQueue(songs) { song -> song.toVersionedMediaItem() } }
    }

    override fun togglePlayPause() = withController {
        val hold = activeHold?.takeIf { clock() - activeHoldAtMs <= PENDING_HOLD_MAX_AGE_MS }
        if (hold != null && it.playbackState == Player.STATE_IDLE &&
            it.currentMediaItem?.mediaId == hold.songId.toString()
        ) {
            // The writer is changing this song's file: preparing now would reopen it mid-write. The player shows
            // paused during the hold, so a tap always means play; the refresh runs it once the write is done.
            playQueuedDuringHold = true
            return@withController
        }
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
    override fun clearUserQueue(): Boolean {
        if (connection == null) return false
        withController { it.clearUserQueue() }
        return true
    }

    override fun moveInPlayOrder(fromIndex: Int, toIndex: Int) = withController {
        val args = Bundle().apply {
            putInt(SessionCommands.ARG_FROM_INDEX, fromIndex)
            putInt(SessionCommands.ARG_TO_INDEX, toIndex)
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

    override suspend fun holdForEdit(songId: Long): EditHold? = withContext(Dispatchers.Main.immediate) {
        val connected = controller ?: return@withContext null
        if (connected.currentMediaItem?.mediaId != songId.toString()) return@withContext null
        // An idle or ended player reads nothing from the file: no hold, and the refresh does not start it.
        if (connected.playbackState != Player.STATE_BUFFERING && connected.playbackState != Player.STATE_READY) {
            return@withContext null
        }
        val playing = connected.playWhenReady
        val hold = EditHold(songId, connected.currentMediaItemIndex, connected.currentPosition, playing)
        activeHold = hold
        activeHoldAtMs = clock()
        playQueuedDuringHold = false
        connected.pause()
        connected.stop()
        // A paused prepared song keeps buffering and a seek re-reads its file, so it is stopped too, but nothing
        // plays from it: only a playing song is waited for.
        if (playing) withTimeoutOrNull(HOLD_TIMEOUT_MS) { connected.awaitIdle() }
        hold
    }

    override suspend fun refreshSongs(songs: List<Song>, hold: EditHold?) = withContext(Dispatchers.Main.immediate) {
        val connected = controller
        if (hold != null && hold == activeHold) activeHold = null
        if (connected != null) {
            connected.refresh(songs, hold)
        } else {
            // Also while connecting: the connect job applies these once the controller is there.
            for (song in songs) pendingSongs[song.id] = song
            if (hold != null) {
                pendingHold = hold
                pendingHoldAtMs = clock()
            }
        }
    }

    /**
     * Replaces the queue items of [songs] in place (the service's [ShufflingPlayer] keeps the play order),
     * then resumes [hold] if the player is still stopped and the held song is still in the queue.
     */
    private fun MediaController.refresh(songs: List<Song>, hold: EditHold?) {
        if (songs.isNotEmpty()) {
            val byMediaId = songs.associateBy { it.id.toString() }
            for (index in 0 until mediaItemCount) {
                val old = getMediaItemAt(index)
                val song = byMediaId[old.mediaId] ?: continue
                val item = song.toVersionedMediaItem()
                replaceMediaItem(index, if (old.isUserQueueItem) item.asUserQueueItem() else item)
            }
        }
        if (hold == null) return
        val resumePlaying = hold.wasPlaying || playQueuedDuringHold
        playQueuedDuringHold = false
        if (playbackState != Player.STATE_IDLE) return
        val mediaId = hold.songId.toString()
        val index = hold.index.takeIf { it < mediaItemCount && getMediaItemAt(it).mediaId == mediaId }
            ?: (0 until mediaItemCount).firstOrNull { getMediaItemAt(it).mediaId == mediaId }
            ?: return
        prepare()
        seekTo(index, hold.positionMs)
        if (resumePlaying) play()
    }

    private suspend fun Player.awaitIdle() {
        if (playbackState == Player.STATE_IDLE) return
        suspendCancellableCoroutine { continuation ->
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState != Player.STATE_IDLE) return
                    removeListener(this)
                    continuation.resume(Unit)
                }
            }
            addListener(listener)
            continuation.invokeOnCancellation { removeListener(listener) }
        }
    }

    private companion object {
        const val TAG = "PlayerConnection"
        const val POSITION_INTERVAL_MS = 250L
        const val HOLD_TIMEOUT_MS = 2_000L

        /** A hold kept while disconnected resumes only if the app reconnects within this time. */
        const val PENDING_HOLD_MAX_AGE_MS = 30_000L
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
