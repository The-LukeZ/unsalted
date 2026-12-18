package com.thelukez.unsalted

import android.app.Application
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.thelukez.unsalted.data.artwork.AlbumArtFetcher
import com.thelukez.unsalted.data.artwork.AlbumArtKeyer
import com.thelukez.unsalted.data.artwork.SongArtFetcher
import com.thelukez.unsalted.data.artwork.SongArtKeyer
import com.thelukez.unsalted.data.artwork.SongCoverLoader
import com.thelukez.unsalted.data.tags.EditRecovery
import com.thelukez.unsalted.data.tags.RecoveryResult
import com.thelukez.unsalted.di.ApplicationScope
import com.thelukez.unsalted.di.IoDispatcher
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class UnsaltedApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var editRecovery: EditRecovery

    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    @Inject @IoDispatcher lateinit var io: CoroutineDispatcher

    override fun onCreate() {
        super.onCreate()
        // Fire-and-forget: finish tag write-backs that a killed process left open. It does not run before
        // other reads; the recovery at the start of every edit batch (TagEditCoordinator) covers edits.
        appScope.launch(io) {
            for (result in editRecovery.recover()) {
                if (result is RecoveryResult.Failed) {
                    Log.w(TAG, "Tag edit recovery failed for song ${result.songId}: ${result.message}; backup kept at ${result.backupKeptAt}")
                }
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(AlbumArtKeyer())
                add(AlbumArtFetcher.Factory())
                add(SongArtKeyer())
                add(SongArtFetcher.Factory(SongCoverLoader(context)))
            }
            .crossfade(true)
            .build()

    private companion object {
        const val TAG = "UnsaltedApplication"
    }
}
