package com.thelukez.unsalted.data.artwork

import android.content.Context
import android.util.Log
import android.util.LruCache
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton

/** Picks the color the player surfaces take from a song's cover. */
interface ArtworkColorSource {
    /**
     * The dominant swatch of the song's own cover as ARGB, or null when the song has no art. Emits again when the
     * song's cover is edited.
     */
    fun swatchArgb(songId: Long): Flow<Int?>
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class CoilPaletteColorSource internal constructor(
    private val artworkVersions: ArtworkVersions,
    /** The swatch of one cover as ARGB; null when the song has no art. Throws when the load fails, art or not. */
    private val loadSwatch: suspend (SongArt) -> Int?,
) : ArtworkColorSource {

    @Inject constructor(
        @ApplicationContext context: Context,
        artworkVersions: ArtworkVersions,
    ) : this(artworkVersions, { art -> loadSwatchWithCoil(context, art) })

    /** A cached lookup; [argb] is null for songs without art. */
    private class Entry(val argb: Int?)

    /** Keyed by song art, version included, so an edited cover gets a new color. */
    private val cache = LruCache<SongArt, Entry>(CACHE_SIZE)

    override fun swatchArgb(songId: Long): Flow<Int?> =
        artworkVersions.versions
            .map { it.song(songId) }
            .distinctUntilChanged()
            .mapLatest { version -> lookup(SongArt(songId, version)) }

    /** Caches a color and a true "no art"; a failed load gives null this time and is tried again next time. */
    private suspend fun lookup(art: SongArt): Int? {
        cache.get(art)?.let { return it.argb }
        val argb = try {
            loadSwatch(art)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not load the cover color of song ${art.songId}", e)
            return null
        }
        cache.put(art, Entry(argb))
        return argb
    }

    private companion object {
        const val TAG = "ArtworkColor"
        const val CACHE_SIZE = 64
    }
}

private const val SAMPLE_SIZE_PX = 128

private suspend fun loadSwatchWithCoil(context: Context, art: SongArt): Int? {
    val request = ImageRequest.Builder(context)
        .data(art)
        .size(Size(SAMPLE_SIZE_PX, SAMPLE_SIZE_PX))
        .allowHardware(false)
        .build()
    return when (val result = SingletonImageLoader.get(context).execute(request)) {
        is SuccessResult -> withContext(Dispatchers.Default) {
            Palette.from(result.image.toBitmap()).generate().dominantSwatch?.rgb
        }
        is ErrorResult -> if (isNoArtFailure(result.throwable)) null else throw result.throwable
    }
}

/** True when the cover load failed because the song has no art (a not-found cause), not because something broke. */
internal fun isNoArtFailure(error: Throwable): Boolean = generateSequence(error) { it.cause }.any { it is FileNotFoundException }
