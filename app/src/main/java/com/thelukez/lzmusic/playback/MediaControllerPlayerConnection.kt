package com.thelukez.lzmusic.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.thelukez.lzmusic.data.artwork.ArtworkVersions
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
        val future = buildController(controllerListener)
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

    /** Carries the album's artwork version, so an edited cover is not served from a cache. */
    private fun Song.toVersionedMediaItem(): MediaItem = toMediaItem(artworkVersions.versionOf(albumId))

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

    override suspend fun holdForEdit(songId: Long): EditHold? = withContext(Dispatchers.Main.immediate) {
        val connected = controller ?: return@withContext null
        if (connected.currentMediaItem?.mediaId != songId.toString()) return@withContext null
        val playing = connected.playWhenReady &&
            (connected.playbackState == Player.STATE_BUFFERING || connected.playbackState == Player.STATE_READY)
        if (!playing) {
            // Paused, idle or ended: nothing plays from the file during the write; the refresh reopens it.
            return@withContext EditHold(songId, connected.currentMediaItemIndex, connected.currentPosition, wasPlaying = false, stopped = false)
        }
        val hold = EditHold(songId, connected.currentMediaItemIndex, connected.currentPosition, connected.playWhenReady)
        connected.pause()
        connected.stop()
        withTimeoutOrNull(HOLD_TIMEOUT_MS) { connected.awaitIdle() }
        hold
    }

    override suspend fun refreshSongs(songs: List<Song>, hold: EditHold?) = withContext(Dispatchers.Main.immediate) {
        val connected = controller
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
     * then resumes [hold] if the player is still stopped and the held song is still in the queue. A hold that
     * did not stop the player reopens its song instead ([reopenCurrent]).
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
        if (!hold.stopped) {
            reopenCurrent(hold.songId)
            return
        }
        if (playbackState != Player.STATE_IDLE) return
        val mediaId = hold.songId.toString()
        val index = hold.index.takeIf { it < mediaItemCount && getMediaItemAt(it).mediaId == mediaId }
            ?: (0 until mediaItemCount).firstOrNull { getMediaItemAt(it).mediaId == mediaId }
            ?: return
        prepare()
        seekTo(index, hold.positionMs)
        if (hold.wasPlaying) play()
    }

    /**
     * Opens the current song again when it is [songId] and the player is not idle: replacing an item with the same
     * URI keeps the open source and its buffer, which may hold bytes read while the file was written, at offsets
     * the new tag may have moved. Keeps the position and the play state.
     */
    private fun MediaController.reopenCurrent(songId: Long) {
        if (playbackState == Player.STATE_IDLE || currentMediaItem?.mediaId != songId.toString()) return
        val index = currentMediaItemIndex
        val position = currentPosition
        val play = playWhenReady
        stop()
        prepare()
        seekTo(index, position)
        playWhenReady = play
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
