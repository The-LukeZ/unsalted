package com.thelukez.lzmusic.data.tags

import com.thelukez.lzmusic.domain.tags.FieldChange
import com.thelukez.lzmusic.domain.tags.TagEdit
import com.thelukez.lzmusic.domain.tags.TagField
import com.thelukez.lzmusic.domain.tags.sha256Hex
import com.thelukez.lzmusic.domain.tags.verifyEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class JAudioTaggerEngineTest {
    @get:Rule val temp = TemporaryFolder()

    private val engine = JAudioTaggerEngine()

    private val titleEdit = TagEdit(mapOf(TagField.Title to FieldChange.Set("Spike")))

    @Test fun wavTitleRoundTrip() {
        val song = wavFile("song.wav", infoTitle = "Original")
        val before = song.copyTo(File(temp.root, "before.wav"))
        val beforeSnapshot = engine.snapshot(before)
        val beforeTags = engine.read(before)
        assertEquals("Original", beforeTags.values[TagField.Title])

        engine.write(song, titleEdit)

        val afterTags = engine.read(song)
        assertEquals("Spike", afterTags.values[TagField.Title])
        val problems = verifyEdit(
            before = beforeSnapshot,
            after = engine.snapshot(song),
            beforeTags = beforeTags,
            afterTags = afterTags,
            edit = titleEdit,
            editedRawIds = engine.editedRawIds(before, song, titleEdit),
        )
        assertEquals(emptyList<Any>(), problems)
    }

    @Test fun wavWithoutId3ChunkGainsNone() {
        val song = wavFile("song.wav", infoTitle = "Original")
        val formatBefore = engine.snapshot(song).format
        assertEquals("wav:info", formatBefore)

        engine.write(song, titleEdit)

        assertEquals(formatBefore, engine.snapshot(song).format)
        assertFalse(String(song.readBytes(), Charsets.ISO_8859_1).contains("id3 ", ignoreCase = true))
    }

    @Test fun wavWithoutAnyTagIsRefused() {
        val song = wavFile("bare.wav", infoTitle = null)
        val bytesBefore = song.readBytes()

        val error = runCatching { engine.write(song, titleEdit) }.exceptionOrNull()

        assertTrue(error is TagEngineException)
        assertEquals("no editable tag", error!!.message)
        assertTrue(bytesBefore.contentEquals(song.readBytes()))
    }

    @Test fun unsupportedExtensionIsFalse() {
        assertFalse(engine.supports(File("x.opus")))
    }

    @Test fun supportedExtensionIsTrue() {
        assertTrue(engine.supports(wavFile("song.wav", infoTitle = "Original")))
    }

    @Test fun missingFileThrowsTagEngineException() {
        val missing = File(temp.root, "missing.mp3")
        val error = runCatching { engine.read(missing) }.exceptionOrNull()
        assertTrue("got $error", error is TagEngineException)
    }

    @Test fun sha256OfFileMatchesSha256OfBytes() {
        val song = wavFile("song.wav", infoTitle = "Original")
        val bytes = song.readBytes()
        assertEquals(bytes.sha256Hex(), sha256(song))
        assertEquals(bytes.sha256Hex(), sha256(bytes))
    }

    /** 8 kHz mono 16-bit PCM, 1 s of silence, plus a LIST/INFO chunk with INAM when [infoTitle] is set. */
    private fun wavFile(name: String, infoTitle: String?): File {
        val sampleRate = 8000
        val data = ByteArray(sampleRate * 2)
        val chunks = ByteArrayOutputStream()
        chunks.write("WAVE".toByteArray(Charsets.US_ASCII))
        chunks.write(fmtChunk(sampleRate))
        chunks.write(chunk("data", data))
        if (infoTitle != null) {
            val inam = chunk("INAM", (infoTitle + "\u0000").toByteArray(Charsets.US_ASCII))
            chunks.write(chunk("LIST", "INFO".toByteArray(Charsets.US_ASCII) + inam))
        }
        val body = chunks.toByteArray()
        val file = File(temp.root, name)
        file.writeBytes("RIFF".toByteArray(Charsets.US_ASCII) + le(body.size, 4) + body)
        return file
    }

    private fun fmtChunk(sampleRate: Int): ByteArray =
        chunk(
            "fmt ",
            le(1, 2) + le(1, 2) + le(sampleRate, 4) + le(sampleRate * 2, 4) + le(2, 2) + le(16, 2),
        )

    private fun chunk(id: String, content: ByteArray): ByteArray {
        val padded = if (content.size % 2 == 1) content + 0 else content
        return id.toByteArray(Charsets.US_ASCII) + le(content.size, 4) + padded
    }

    private fun le(value: Int, bytes: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array().copyOf(bytes)
}
