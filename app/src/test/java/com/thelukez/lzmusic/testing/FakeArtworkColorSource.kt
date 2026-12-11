package com.thelukez.lzmusic.testing

import com.thelukez.lzmusic.data.artwork.ArtworkColorSource

/** Maps album ids to fixed swatches; unmapped albums have no art. */
class FakeArtworkColorSource(val swatches: MutableMap<Long, Int> = mutableMapOf()) : ArtworkColorSource {
    override suspend fun swatchArgb(albumId: Long): Int? = swatches[albumId]
}
