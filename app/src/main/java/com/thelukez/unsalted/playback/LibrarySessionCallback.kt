package com.thelukez.unsalted.playback

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.thelukez.unsalted.data.repository.FavoritesRepository
import com.thelukez.unsalted.data.repository.toggleOrLog
import com.thelukez.unsalted.domain.playback.nextInCycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Browsing is not offered yet: the root is browsable but empty. Controllers send items without a URI;
 * [onAddMediaItems] adds it back, and the default `onSetMediaItems` goes through it.
 * The notification buttons arrive as custom commands: the play-mode cycle is applied to the session's player
 * (the [ShufflingPlayer]), and the heart is toggled on [scope]. The service redraws the buttons.
 * The sleep-timer commands are for our own UI only and drive [sleepTimer]; so is the shuffled queue reorder.
 * Playback resumption (Bluetooth play on an empty player, the system resume card) is answered by [onResumption].
 */
class LibrarySessionCallback(
    private val favorites: FavoritesRepository,
    private val scope: CoroutineScope,
    private val ownPackage: String,
    private val sleepTimer: SleepTimer,
    private val onResumption: (isForPlayback: Boolean) -> ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
        { Futures.immediateFailedFuture(UnsupportedOperationException()) },
) : MediaLibrarySession.Callback {

    private fun MediaSession.allowsCustomCommands(controller: MediaSession.ControllerInfo) =
        canUseCustomCommands(
            isNotificationController = isMediaNotificationController(controller),
            isTrusted = controller.isTrusted,
            controllerPackage = controller.packageName,
            ownPackage = ownPackage,
        )

    private fun MediaSession.allowsOwnUiOnly(controller: MediaSession.ControllerInfo) =
        canUseOwnUiCommands(
            isNotificationController = isMediaNotificationController(controller),
            controllerPackage = controller.packageName,
            ownPackage = ownPackage,
        )

    /**
     * Every controller gets the default playback commands (Bluetooth, Auto and Wear need them); the custom ones only if
     * trusted.
     */
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        val defaults = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
        val commands = if (session.allowsCustomCommands(controller)) {
            defaults.buildUpon()
                .add(SessionCommands.cyclePlayMode)
                .add(SessionCommands.toggleFavorite)
                .build()
        } else {
            defaults
        }.let { base ->
            if (session.allowsOwnUiOnly(controller)) {
                base.buildUpon()
                    .add(SessionCommands.setSleepTimer)
                    .add(SessionCommands.cancelSleepTimer)
                    .add(SessionCommands.moveInPlayOrder)
                    .build()
            } else {
                base
            }
        }
        return MediaSession.ConnectionResult.accept(commands, MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        val ownUiOnly = customCommand.customAction == SessionCommands.SET_SLEEP_TIMER ||
            customCommand.customAction == SessionCommands.CANCEL_SLEEP_TIMER ||
            customCommand.customAction == SessionCommands.MOVE_IN_PLAY_ORDER
        val allowed = if (ownUiOnly) session.allowsOwnUiOnly(controller) else session.allowsCustomCommands(controller)
        if (!allowed) {
            val denied = SessionError(
                SessionError.ERROR_PERMISSION_DENIED,
                "Custom commands are not allowed for this controller",
            )
            return Futures.immediateFuture(SessionResult(denied))
        }
        val player = session.player
        when (customCommand.customAction) {
            SessionCommands.SET_SLEEP_TIMER -> {
                val durationMs = args.getLong(SessionCommands.ARG_DURATION_MS, 0L)
                when {
                    durationMs == SessionCommands.END_OF_TRACK -> sleepTimer.startEndOfTrack()
                    durationMs > 0 -> sleepTimer.start(durationMs)
                    else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                }
            }
            SessionCommands.CANCEL_SLEEP_TIMER -> sleepTimer.cancel()
            SessionCommands.MOVE_IN_PLAY_ORDER -> {
                val from = args.getInt(SessionCommands.ARG_FROM_INDEX, -1)
                val to = args.getInt(SessionCommands.ARG_TO_INDEX, -1)
                // The session's player is the ShufflingPlayer; it ignores indices that are not in the order.
                (player as? ShufflingPlayer)?.moveInPlayOrder(from, to)
                    ?: return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            SessionCommands.CYCLE_PLAY_MODE -> player.applyPlayMode(player.playMode().nextInCycle())
            SessionCommands.TOGGLE_FAVORITE -> {
                val songId = player.currentMediaItem?.mediaId?.toLongOrNull()
                if (songId != null) scope.launch { favorites.toggleOrLog(songId) }
            }
            else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> {
        val root = MediaItem.Builder()
            .setMediaId(ROOT_ID)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build(),
            )
            .build()
        return Futures.immediateFuture(LibraryResult.ofItem(root, params))
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
        Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.of(), params))

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>,
    ): ListenableFuture<List<MediaItem>> =
        Futures.immediateFuture(mediaItems.map { it.withPlayableUri() })

    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        isForPlayback: Boolean,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = onResumption(isForPlayback)

    private companion object {
        const val ROOT_ID = "root"
    }
}
