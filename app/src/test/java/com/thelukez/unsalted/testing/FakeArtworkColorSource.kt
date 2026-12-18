package com.thelukez.unsalted.testing

import com.thelukez.unsalted.data.artwork.ArtworkColorSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Maps song ids to swatches; unmapped songs have no art. Changing [swatches] stands in for a cover edit. */
class FakeArtworkColorSource(val swatches: MutableStateFlow<Map<Long, Int>> = MutableStateFlow(emptyMap())) : ArtworkColorSource {
    override fun swatchArgb(songId: Long): Flow<Int?> = swatches.map { it[songId] }.distinctUntilChanged()
}
