package com.thelukez.lzmusic.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioManager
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
import com.thelukez.lzmusic.data.repository.FavoritesRepository
import dagger.hilt.android.AndroidEntryPoint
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

    /** One audio session for the whole service lifetime; the equalizer attaches to it. */
    var audioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
        private set

    @Inject lateinit var favorites: FavoritesRepository

    /** Library song ID of the current item; null when idle or the item is not a library song. */
    private val currentSongId = MutableStateFlow<Long?>(null)
    private var currentIsFavorite = false

    private val errorSkipPolicy = ErrorSkipPolicy()
    private val bitmapExecutor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private var exoPlayer: ExoPlayer? = null
    private var librarySession: MediaLibrarySession? = null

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
        exo.addListener(PlayerListener(exo))
        exoPlayer = exo

        val bitmapLoader = CacheBitmapLoader(
            AlbumArtBitmapLoader(contentResolver, DataSourceBitmapLoader.Builder(this).build(), bitmapExecutor),
        )
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        librarySession = MediaLibrarySession.Builder(
            this,
            ShufflingPlayer(exo),
            LibrarySessionCallback(favorites, serviceScope, packageName),
        )
            .setBitmapLoader(bitmapLoader)
            .setSessionActivity(sessionActivity)
            .build()
        exo.addListener(ButtonsListener(exo))
        refreshButtons(exo)
        serviceScope.launch {
            currentSongId
                .flatMapLatest { id -> if (id == null) flowOf(false) else favorites.isFavorite(id) }
                .collect { favorite ->
                    currentIsFavorite = favorite
                    exoPlayer?.let(::refreshButtons)
                }
        }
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
        librarySession?.release()
        librarySession = null
        exoPlayer?.release()
        exoPlayer = null
        bitmapExecutor.shutdown()
        serviceScope.cancel()
        super.onDestroy()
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

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private companion object {
        const val PREVIOUS_RESTARTS_AFTER_MS = 3_000L
    }
}
