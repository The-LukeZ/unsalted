package com.thelukez.lzmusic.data.tags

import com.thelukez.lzmusic.domain.tags.ArtworkChange
import com.thelukez.lzmusic.domain.tags.FieldChange
import com.thelukez.lzmusic.domain.tags.Picture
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

    @Test fun oggIsNotSupported() {
        assertFalse(engine.supports(File("x.ogg")))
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

    @Test fun flacTitleRoundTrip() {
        val song = flacFile("song.flac", vorbisTitle = "Original")
        val before = song.copyTo(File(temp.root, "before.flac"))
        val beforeSnapshot = engine.snapshot(before)
        val beforeTags = engine.read(before)
        assertEquals("flac:vorbis", beforeSnapshot.format)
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

    /** Phone bug: AndroidArtwork.setImageFromData threw UnsupportedOperationException for every FLAC cover. */
    @Test fun flacCoverReplaceKeepsOtherPictures() {
        val front = tinyJpeg(width = 10, height = 20, fill = 1)
        val back = tinyJpeg(width = 30, height = 40, fill = 2)
        val song = flacFile("song.flac", vorbisTitle = "Original", pictures = listOf(3 to front, 4 to back))
        val newCover = tinyJpeg(width = 600, height = 500, fill = 3)
        val edit = TagEdit(
            fields = mapOf(TagField.Title to FieldChange.Set("Spike")),
            artwork = ArtworkChange.Replace(newCover),
        )

        assertEquals(emptyList<Any>(), assertEditVerifies(song, edit))

        val pictures = engine.snapshot(song).pictures
        assertEquals(listOf(Picture(3, newCover.sha256Hex()), Picture(4, back.sha256Hex())), pictures)
        assertEquals("Spike", engine.read(song).values[TagField.Title])
    }

    @Test fun jpegSizeReadsTheFrameHeader() {
        assertEquals(600 to 500, jpegSize(tinyJpeg(width = 600, height = 500, fill = 0)))
        assertEquals(null, jpegSize(byteArrayOf(1, 2, 3, 4)))
    }

    @Test fun flacCoverAddedWhenThereIsNone() {
        val song = flacFile("song.flac", vorbisTitle = "Original")
        val newCover = tinyJpeg(width = 8, height = 8, fill = 4)
        val edit = TagEdit(fields = emptyMap(), artwork = ArtworkChange.Replace(newCover))

        assertEquals(emptyList<Any>(), assertEditVerifies(song, edit))
        assertEquals(listOf(Picture(3, newCover.sha256Hex())), engine.snapshot(song).pictures)
    }

    @Test fun flacCoverRemove() {
        val song = flacFile("song.flac", vorbisTitle = "Original", pictures = listOf(3 to tinyJpeg(4, 4, 1)))
        val edit = TagEdit(fields = emptyMap(), artwork = ArtworkChange.Remove)

        assertEquals(emptyList<Any>(), assertEditVerifies(song, edit))
        assertEquals(emptyList<Picture>(), engine.snapshot(song).pictures)
    }

    /** Writes [edit] to [song] and returns what [verifyEdit] finds wrong. */
    private fun assertEditVerifies(song: File, edit: TagEdit): List<Any> {
        val before = song.copyTo(File(temp.root, "before-${song.name}"), overwrite = true)
        val beforeSnapshot = engine.snapshot(before)
        val beforeTags = engine.read(before)
        engine.write(song, edit)
        return verifyEdit(
            before = beforeSnapshot,
            after = engine.snapshot(song),
            beforeTags = beforeTags,
            afterTags = engine.read(song),
            edit = edit,
            editedRawIds = engine.editedRawIds(before, song, edit),
        )
    }

    @Test fun flacWithoutVorbisCommentIsRefused() {
        val song = flacFile("bare.flac", vorbisTitle = null)
        val bytesBefore = song.readBytes()
        assertEquals("flac:none", engine.snapshot(song).format)

        val error = runCatching { engine.write(song, titleEdit) }.exceptionOrNull()

        assertTrue("got $error", error is TagEngineException)
        assertEquals("no editable tag", error!!.message)
        assertTrue(bytesBefore.contentEquals(song.readBytes()))
    }

    @Test fun mp4IlstIsFoundUnderUdtaMeta() {
        val ilst = atom("ilst", atom("\u00a9nam", ByteArray(4)))
        val meta = atom("meta", ByteArray(4) + atom("hdlr", ByteArray(25)) + ilst)
        val file = mp4File("tagged.m4a", atom("moov", atom("mvhd", ByteArray(100)) + atom("udta", meta)))
        assertTrue(mp4HasIlst(file))
    }

    @Test fun mp4WithoutIlstHasNone() {
        val meta = atom("meta", ByteArray(4) + atom("hdlr", ByteArray(25)))
        val file = mp4File("bare.m4a", atom("moov", atom("mvhd", ByteArray(100)) + atom("udta", meta)))
        assertFalse(mp4HasIlst(file))
        assertFalse(mp4HasIlst(mp4File("nomoov.m4a", atom("free", ByteArray(8)))))
    }

    private fun mp4File(name: String, moov: ByteArray): File =
        File(temp.root, name).apply {
            writeBytes(atom("ftyp", "M4A ".toByteArray(Charsets.US_ASCII) + ByteArray(4)) + moov + atom("mdat", ByteArray(16)))
        }

    private fun atom(type: String, content: ByteArray): ByteArray =
        ByteBuffer.allocate(4).putInt(8 + content.size).array() + type.toByteArray(Charsets.ISO_8859_1) + content

    /**
     * fLaC + STREAMINFO (44.1 kHz stereo 16-bit) + an optional VORBIS_COMMENT with TITLE,
     * then a few zero bytes standing in for audio frames.
     */
    private fun flacFile(name: String, vorbisTitle: String?, pictures: List<Pair<Int, ByteArray>> = emptyList()): File {
        val streamInfo = ByteBuffer.allocate(34)
            .putShort(4096).putShort(4096)
            .put(ByteArray(6))
            .putLong((44100L shl 44) or (1L shl 41) or (15L shl 36) or 44100L)
            .put(ByteArray(16))
            .array()
        val blocks = mutableListOf(0 to streamInfo)
        if (vorbisTitle != null) {
            val vendor = "test".toByteArray(Charsets.UTF_8)
            val comment = "TITLE=$vorbisTitle".toByteArray(Charsets.UTF_8)
            blocks += 4 to (le(vendor.size, 4) + vendor + le(1, 4) + le(comment.size, 4) + comment)
        }
        for ((type, jpeg) in pictures) {
            val mime = "image/jpeg".toByteArray(Charsets.US_ASCII)
            blocks += 6 to ByteBuffer.allocate(32 + mime.size + jpeg.size)
                .putInt(type).putInt(mime.size).put(mime).putInt(0)
                .putInt(0).putInt(0).putInt(24).putInt(0)
                .putInt(jpeg.size).put(jpeg)
                .array()
        }
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(Charsets.US_ASCII))
        blocks.forEachIndexed { index, (type, content) ->
            val last = if (index == blocks.lastIndex) 0x80 else 0
            out.write(type or last)
            out.write(ByteBuffer.allocate(4).putInt(content.size).array().copyOfRange(1, 4))
            out.write(content)
        }
        out.write(ByteArray(64))
        return File(temp.root, name).apply { writeBytes(out.toByteArray()) }
    }

    /** A JPEG header with an SOF0 frame of [width] x [height]; [fill] makes the bytes unique. Not decodable. */
    private fun tinyJpeg(width: Int, height: Int, fill: Int): ByteArray =
        byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
            byteArrayOf(0xFF.toByte(), 0xE0.toByte(), 0, 4, fill.toByte(), fill.toByte()) +
            byteArrayOf(0xFF.toByte(), 0xC0.toByte(), 0, 11, 8) +
            ByteBuffer.allocate(4).putShort(height.toShort()).putShort(width.toShort()).array() +
            byteArrayOf(1, 1, 0x11, 0) +
            byteArrayOf(0xFF.toByte(), 0xD9.toByte())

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
