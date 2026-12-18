package com.thelukez.unsalted.data.artwork

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.FileNotFoundException
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class ArtworkColorSourceTest {
    private var loads = 0
    private var outcomes = mutableListOf<() -> Int?>()
    private val versions = ArtworkVersions()
    private val source = CoilPaletteColorSource(versions) { _ ->
        loads++
        outcomes.removeFirst()()
    }

    @Test fun transientArtFailureIsNotCached() = runTest {
        outcomes += { throw IOException("decoder busy") }
        outcomes += { 0xFF112233.toInt() }

        assertNull(source.swatchArgb(1).first())
        assertEquals(0xFF112233.toInt(), source.swatchArgb(1).first())
        assertEquals(2, loads)
    }

    @Test fun paletteFailureIsNotCachedEither() = runTest {
        outcomes += { throw IllegalStateException("palette blew up") }
        outcomes += { 0xFF445566.toInt() }

        assertNull(source.swatchArgb(1).first())
        assertEquals(0xFF445566.toInt(), source.swatchArgb(1).first())
    }

    @Test fun successIsCached() = runTest {
        outcomes += { 0xFF112233.toInt() }

        assertEquals(0xFF112233.toInt(), source.swatchArgb(1).first())
        assertEquals(0xFF112233.toInt(), source.swatchArgb(1).first())
        assertEquals(1, loads)
    }

    @Test fun songWithoutArtIsCachedAsNoArt() = runTest {
        outcomes += { null }

        assertNull(source.swatchArgb(1).first())
        assertNull(source.swatchArgb(1).first())
        assertEquals(1, loads)
    }

    @Test fun editedCoverLoadsAgain() = runTest {
        outcomes += { 0xFF112233.toInt() }
        outcomes += { 0xFF445566.toInt() }

        assertEquals(0xFF112233.toInt(), source.swatchArgb(1).first())
        versions.coversEdited(listOf(1L), emptyList())
        assertEquals(0xFF445566.toInt(), source.swatchArgb(1).first())
    }

    @Test fun onlyANotFoundCauseMeansNoArt() {
        assertTrue(isNoArtFailure(FileNotFoundException("no thumbnail")))
        assertTrue(isNoArtFailure(RuntimeException("load failed", FileNotFoundException("no thumbnail"))))
        assertEquals(false, isNoArtFailure(IOException("disk error")))
        assertEquals(false, isNoArtFailure(OutOfMemoryError()))
    }
}
