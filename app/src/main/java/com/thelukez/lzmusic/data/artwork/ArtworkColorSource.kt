package com.thelukez.lzmusic.data.artwork

import android.content.Context
import android.util.LruCache
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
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
class CoilPaletteColorSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val artworkVersions: ArtworkVersions,
) : ArtworkColorSource {

    /** A cached lookup; [argb] is null for songs without art. */
    private class Entry(val argb: Int?)

    /** Keyed by song art, version included, so an edited cover gets a new color. */
    private val cache = LruCache<SongArt, Entry>(CACHE_SIZE)

    override fun swatchArgb(songId: Long): Flow<Int?> =
        artworkVersions.versions
            .map { it.song(songId) }
            .distinctUntilChanged()
            .mapLatest { version -> lookup(SongArt(songId, version)) }

    private suspend fun lookup(art: SongArt): Int? {
        cache.get(art)?.let { return it.argb }
        val request = ImageRequest.Builder(context)
            .data(art)
            .size(Size(SAMPLE_SIZE_PX, SAMPLE_SIZE_PX))
            .allowHardware(false)
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val argb = (result as? SuccessResult)?.let { success ->
            withContext(Dispatchers.Default) {
                Palette.from(success.image.toBitmap()).generate().dominantSwatch?.rgb
            }
        }
        cache.put(art, Entry(argb))
        return argb
    }

    private companion object {
        const val SAMPLE_SIZE_PX = 128
        const val CACHE_SIZE = 64
    }
}
