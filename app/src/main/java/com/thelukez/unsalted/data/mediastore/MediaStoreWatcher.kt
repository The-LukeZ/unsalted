package com.thelukez.unsalted.data.mediastore

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import com.thelukez.unsalted.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Re-syncs the library when audio files change outside the app (rename, replace, copy, delete).
 * The observer only triggers [LibrarySyncer.syncAll]; the UI updates through Room.
 *
 * The observer is never unregistered: this is an app-process singleton and lives as long as the process.
 */
@Singleton
class MediaStoreWatcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val syncer: LibrarySyncer,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val started = AtomicBoolean(false)

    /** Registers the observer once; later calls do nothing. Call only after the audio permission is granted. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        val trigger = DebouncedTrigger(
            scope,
            DEBOUNCE_MS,
            action = { syncer.syncAll() },
            onError = { Log.w(TAG, "Library sync after MediaStore change failed", it) },
        )
        trigger.start()
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = trigger.notifyChanged()
        }
        context.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
    }

    private companion object {
        const val TAG = "MediaStoreWatcher"
        const val DEBOUNCE_MS = 1_000L
    }
}
