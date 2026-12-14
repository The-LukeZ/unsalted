package com.thelukez.lzmusic.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.MoreExecutors
import com.thelukez.lzmusic.MainActivity
import com.thelukez.lzmusic.R
import com.thelukez.lzmusic.data.artwork.SongCoverLoader
import com.thelukez.lzmusic.data.repository.FavoritesRepository
import com.thelukez.lzmusic.data.repository.PlayStatsRepository
import com.thelukez.lzmusic.data.repository.PlaybackStateRepository
import com.thelukez.lzmusic.di.ApplicationScope
import com.thelukez.lzmusic.domain.playback.SleepTimerState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import javax.inject.Inject

@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    /** Main-thread scope for the service's lifetime; canceled in [onDestroy]. */
    val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** One audio session for the whole service lifetime; the phone's equalizer attaches to it. */
    var audioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
        private set

    @Inject lateinit var favorites: FavoritesRepository

    @Inject lateinit var playStats: PlayStatsRepository

    @Inject lateinit var playbackState: PlaybackStateRepository

    /** Queue writes run here so they outlive the service. */
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    /** Library song ID of the current item; null when idle or the item is not a library song. */
    private val currentSongId = MutableStateFlow<Long?>(null)
    private var currentIsFavorite = false

    private val errorSkipPolicy = ErrorSkipPolicy()
    private val bitmapExecutor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private var exoPlayer: ExoPlayer? = null
    private var librarySession: MediaLibrarySession? = null
    private var sleepTimer: SleepTimer? = null
    private var playCountTracker: PlayCountTracker? = null
    private var queuePersister: QueuePersister? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()
        val exo = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setMaxSeekToPreviousPositionMs(PREVIOUS_RESTARTS_AFTER_MS)
            .build()
        audioSessionId = getSystemService(AudioManager::class.java).generateAudioSessionId()
        exo.setAudioSessionId(audioSessionId)
        sendAudioEffectBroadcast(AudioEffectSession.openIntent(packageName, audioSessionId))
        exo.addListener(PlayerListener(exo))
        exo.addListener(AudioSessionListener())
        exoPlayer = exo
        val timer = SleepTimer(serviceScope, SystemClock::elapsedRealtime, ExoSleepTimerTarget(exo))
        sleepTimer = timer
        exo.addListener(SleepTimerListener(timer))
        playCountTracker = PlayCountTracker(exo, playStats, serviceScope)
        val shufflingPlayer = ShufflingPlayer(exo)
        val persister = QueuePersister(exo, playbackState, serviceScope, appScope)
        queuePersister = persister
        val restorer = PlaybackRestorer(playbackState, serviceScope)

        val bitmapLoader = CacheBitmapLoader(
            SongArtBitmapLoader(SongCoverLoader(this), DataSourceBitmapLoader.Builder(this).build(), bitmapExecutor),
        )
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        librarySession = MediaLibrarySession.Builder(
            this,
            shufflingPlayer,
            LibrarySessionCallback(favorites, serviceScope, packageName, timer) { isForPlayback ->
                restorer.resumption(shufflingPlayer, isForPlayback)
            },
        )
            .setBitmapLoader(bitmapLoader)
            .setSessionActivity(sessionActivity)
            .setSessionExtras(serviceSessionExtras(audioSessionId, timer.state.value))
            .build()
        exo.addListener(ButtonsListener(exo))
        refreshButtons(exo)
        // The persister starts only after the restore, so the empty player at start never overwrites the save.
        serviceScope.launch {
            try {
                restorer.restoreInto(shufflingPlayer)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w(TAG, "Could not restore the saved queue", e)
            } finally {
                persister.start()
            }
        }
        serviceScope.launch {
            timer.state.collect { publishSessionExtras() }
        }
        serviceScope.launch {
            currentSongId
                .flatMapLatest { id -> if (id == null) flowOf(false) else favorites.isFavorite(id) }
                .collect { favorite ->
                    currentIsFavorite = favorite
                    exoPlayer?.let(::refreshButtons)
                }
        }
    }

    /** `setSessionExtras` replaces the whole bundle, so the audio session id and the timer go out together. */
    private fun publishSessionExtras() {
        val timerState = sleepTimer?.state?.value ?: SleepTimerState.Off
        librarySession?.setSessionExtras(serviceSessionExtras(audioSessionId, timerState))
    }

    private fun refreshButtons(exo: ExoPlayer) {
        librarySession?.setMediaButtonPreferences(notificationButtons(exo.playMode(), currentIsFavorite, buttonLabels()))
    }

    private fun buttonLabels() = ButtonLabels(
        repeatOff = getString(R.string.button_repeat_off),
        repeatAll = getString(R.string.button_repeat_all),
        repeatOne = getString(R.string.button_repeat_one),
        shuffle = getString(R.string.button_shuffle),
        addToFavorites = getString(R.string.button_add_to_favorites),
        removeFromFavorites = getString(R.string.button_remove_from_favorites),
    )

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = librarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!isPlaybackOngoing) pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        sleepTimer?.cancel()
        sleepTimer = null
        playCountTracker?.release()
        playCountTracker = null
        // Before the player is released: the final position write reads it.
        queuePersister?.release()
        queuePersister = null
        sendAudioEffectBroadcast(AudioEffectSession.closeIntent(packageName, audioSessionId))
        librarySession?.release()
        librarySession = null
        exoPlayer?.release()
        exoPlayer = null
        bitmapExecutor.shutdown()
        serviceScope.cancel()
        super.onDestroy()
    }

    /** Tells the phone's equalizer, and the app, when the player moves to another audio session. */
    private inner class AudioSessionListener : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == this@PlaybackService.audioSessionId) return
            sendAudioEffectBroadcast(AudioEffectSession.closeIntent(packageName, this@PlaybackService.audioSessionId))
            this@PlaybackService.audioSessionId = audioSessionId
            sendAudioEffectBroadcast(AudioEffectSession.openIntent(packageName, audioSessionId))
            publishSessionExtras()
        }
    }

    /** Tells the sleep timer when the player paused because the current song ended, and when playback starts. */
    private inner class SleepTimerListener(private val timer: SleepTimer) : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) timer.onPlaybackStarted()
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) timer.onPausedAtEndOfItem()
        }
    }

    private class ExoSleepTimerTarget(private val exo: ExoPlayer) : SleepTimerTarget {
        override var volume: Float
            get() = exo.volume
            set(value) { exo.volume = value }
        override var pauseAtEndOfMediaItems: Boolean
            get() = exo.pauseAtEndOfMediaItems
            set(value) { exo.pauseAtEndOfMediaItems = value }

        override fun pause() = exo.pause()
    }

    private inner class PlayerListener(private val exo: ExoPlayer) : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) errorSkipPolicy.onItemStarted()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!error.isSkippable()) return
            val title = exo.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
            when (errorSkipPolicy.onItemFailed(exo.hasNextMediaItem(), exo.mediaItemCount)) {
                SkipDecision.SkipToNext -> {
                    toast(getString(R.string.playback_skipped, title))
                    // playWhenReady is untouched by an error, so a paused queue stays paused.
                    exo.seekToNextMediaItem()
                    exo.prepare()
                }
                SkipDecision.Stop -> {
                    toast(getString(R.string.playback_failed, title))
                    exo.stop()
                }
            }
        }
    }

    /** Redraws the notification buttons when the play mode or the current song changes. */
    private inner class ButtonsListener(private val exo: ExoPlayer) : Player.Listener {
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refreshButtons(exo)

        override fun onRepeatModeChanged(repeatMode: Int) = refreshButtons(exo)

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            currentSongId.value = mediaItem?.mediaId?.toLongOrNull()
            refreshButtons(exo)
        }
    }

    private fun PlaybackException.isSkippable(): Boolean =
        errorCode in PlaybackException.ERROR_CODE_IO_UNSPECIFIED..PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
            errorCode in PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED..PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
            errorCode in PlaybackException.ERROR_CODE_DECODER_INIT_FAILED..PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED

    /** The audio effect session broadcasts are best effort; a failure must never take the service down. */
    private fun sendAudioEffectBroadcast(intent: Intent) {
        try {
            sendBroadcast(intent)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Audio effect broadcast failed: ${intent.action}", e)
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private companion object {
        const val PREVIOUS_RESTARTS_AFTER_MS = 3_000L
        const val TAG = "PlaybackService"
    }
}
