package com.thelukez.unsalted.data.tags

import com.thelukez.unsalted.domain.tags.ArtworkChange
import com.thelukez.unsalted.domain.tags.AudioTags
import com.thelukez.unsalted.domain.tags.FieldChange
import com.thelukez.unsalted.domain.tags.PICTURE_TYPE_FRONT_COVER
import com.thelukez.unsalted.domain.tags.Picture
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.domain.tags.TagField
import com.thelukez.unsalted.domain.tags.TagSnapshot
import org.jaudiotagger.audio.AudioFile
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.audio.flac.metadatablock.MetadataBlockDataPicture
import org.jaudiotagger.audio.mp3.MP3File
import org.jaudiotagger.audio.wav.WavOptions
import org.jaudiotagger.audio.wav.WavSaveOptions
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.KeyNotFoundException
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.flac.FlacTag
import org.jaudiotagger.tag.id3.ID3v11Tag
import org.jaudiotagger.tag.images.AndroidArtwork
import org.jaudiotagger.tag.images.Artwork
import org.jaudiotagger.tag.mp4.Mp4Tag
import org.jaudiotagger.tag.wav.WavTag
import java.io.File
import java.io.RandomAccessFile
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject

/**
 * [TagEngine] backed by JAudioTagger. Edits only the tag a file already has: it never adds an ID3v1,
 * Lyrics3 or WAV container, and never converts a tag to another version.
 */
class JAudioTaggerEngine @Inject constructor() : TagEngine {
    init {
        configureJAudioTagger()
    }

    override fun supports(file: File): Boolean = file.extension.lowercase() in SUPPORTED_EXTENSIONS

    /** WAV INFO has no picture field, so only a WAV with an ID3 chunk can hold a cover. */
    override fun supportsCover(file: File): Boolean = guard(file) {
        when (val tag = editableTag(AudioFileIO.read(file))) {
            null -> false
            is WavTag -> tag.isExistingId3Tag
            else -> true
        }
    }

    override fun read(file: File): AudioTags = guard(file) { tagsOf(AudioFileIO.read(file)) }

    override fun snapshot(file: File): TagSnapshot = guard(file) { snapshotOf(AudioFileIO.read(file), file) }

    override fun editedRawIds(before: File, after: File, edit: TagEdit): Set<String> = guard(before) {
        rawIdsOf(AudioFileIO.read(before), edit) + rawIdsOf(AudioFileIO.read(after), edit)
    }

    /** One parse for what [read], [snapshot] and [editedRawIds] would each parse the file for. */
    override fun inspect(file: File, edit: TagEdit): TagReading = guard(file) {
        val audioFile = AudioFileIO.read(file)
        TagReading(tagsOf(audioFile), snapshotOf(audioFile, file), rawIdsOf(audioFile, edit))
    }

    private fun tagsOf(audioFile: AudioFile): AudioTags {
        val tag = audioFile.tag ?: return AudioTags(emptyMap(), null, null)
        val values = mutableMapOf<TagField, String>()
        for ((field, key) in FIELD_KEYS) {
            val value = tag.firstOrNull(key) ?: continue
            values[field] = if (field == TagField.Track || field == TagField.Disc) {
                value.substringBefore('/').trim()
            } else {
                value
            }
        }
        return AudioTags(
            values = values.filterValues { it.isNotEmpty() },
            trackTotal = total(tag, FieldKey.TRACK, FieldKey.TRACK_TOTAL),
            discTotal = total(tag, FieldKey.DISC_NO, FieldKey.DISC_TOTAL),
        )
    }

    private fun snapshotOf(audioFile: AudioFile, file: File): TagSnapshot {
        val rawFields = linkedMapOf<String, MutableList<String>>()
        for ((label, tag) in containers(audioFile)) {
            for (field in tag.fields) rawFields.getOrPut("$label:${field.id}") { mutableListOf() } += sha256(field.rawContent)
            if (tag is FlacTag) {
                for (image in tag.images) rawFields.getOrPut("$label:${image.id}") { mutableListOf() } += sha256(image.rawContent)
            }
        }
        if (audioFile is MP3File && audioFile.hasID3v1Tag()) {
            rawFields["id3v1"] = mutableListOf(sha256(tail(file, ID3V1_SIZE, 0)))
        }
        val pictures = audioFile.tag?.let { tag ->
            tag.artworkListOrEmpty().map { Picture(pictureType(tag, it), sha256(it.binaryData)) }
        }.orEmpty()
        return TagSnapshot(format = formatOf(audioFile, file), rawFields = rawFields, pictures = pictures, audioSha256 = "")
    }

    /** Raw field IDs in [audioFile] that [edit] may change. */
    private fun rawIdsOf(audioFile: AudioFile, edit: TagEdit): Set<String> {
        val keys = edit.changedFields.map { FIELD_KEYS.getValue(it) }.toMutableList()
        if (edit.artwork != ArtworkChange.Keep) keys += FieldKey.COVER_ART
        val ids = mutableSetOf<String>()
        for ((label, tag) in containers(audioFile)) {
            for (key in keys) {
                for (field in tag.fieldsOrEmpty(key)) ids += "$label:${field.id}"
            }
        }
        return ids
    }

    override fun write(file: File, edit: TagEdit) = guard(file) {
        val audioFile = AudioFileIO.read(file)
        val tag = editableTag(audioFile) ?: throw TagEngineException("no editable tag")
        // A WAV with both an INFO chunk and an ID3 chunk shows the INFO fields in players that ignore ID3: the
        // fields go to both. An INFO-only or ID3-only WAV has just the one tag, which is edited above.
        val infoTag = (audioFile.tag as? WavTag)?.takeIf { it.isExistingInfoTag && it.isExistingId3Tag }?.infoTag
        for ((field, change) in edit.fields) {
            val key = FIELD_KEYS.getValue(field)
            applyField(tag, key, change)
            if (infoTag != null) applyFieldIfSupported(infoTag, key, change)
        }
        when (val artwork = edit.artwork) {
            ArtworkChange.Keep -> Unit
            ArtworkChange.Remove -> tag.deleteArtworkField()
            is ArtworkChange.Replace -> if (tag is FlacTag) {
                replaceFlacFrontCover(tag, artwork.jpeg)
            } else {
                val others = tag.artworkListOrEmpty().filter { pictureType(tag, it) != PICTURE_TYPE_FRONT_COVER }
                tag.deleteArtworkField()
                tag.addField(frontCover(artwork.jpeg))
                for (other in others) tag.addField(other)
            }
        }
        audioFile.commit()
        if (infoTag != null) verifyInfoTag(file, edit)
    }

    private fun applyField(tag: Tag, key: FieldKey, change: FieldChange) {
        when (change) {
            FieldChange.Keep -> Unit
            is FieldChange.Set -> tag.setField(key, change.value)
            FieldChange.Clear -> tag.deleteField(key)
        }
    }

    /** WAV INFO stores fewer fields than ID3 (no disc number, for one): those are left to the ID3 tag. */
    private fun applyFieldIfSupported(tag: Tag, key: FieldKey, change: FieldChange) {
        try {
            applyField(tag, key, change)
        } catch (_: KeyNotFoundException) {
        } catch (_: UnsupportedOperationException) {
        }
    }

    /** Reads the written WAV again: the INFO tag must hold what the edit set, as the ID3 tag is verified by the caller. */
    private fun verifyInfoTag(file: File, edit: TagEdit) {
        val info = (AudioFileIO.read(file).tag as? WavTag)?.takeIf { it.isExistingInfoTag }?.infoTag
            ?: throw TagEngineException("${file.name}: INFO chunk missing after the write")
        for ((field, change) in edit.fields) {
            val key = FIELD_KEYS.getValue(field)
            if (key !in INFO_FIELD_KEYS) continue
            val actual = info.firstOrNull(key)?.takeIf { it.isNotEmpty() }
            val expected = when (change) {
                FieldChange.Keep -> continue
                is FieldChange.Set -> change.value
                FieldChange.Clear -> null
            }
            if (!sameInfoValue(field, expected, actual)) {
                throw TagEngineException("${file.name}: INFO ${field.name} reads \"$actual\" after the write, expected \"$expected\"")
            }
        }
    }

    private fun sameInfoValue(field: TagField, expected: String?, actual: String?): Boolean {
        if (expected == actual) return true
        if (expected == null || actual == null) return false
        if (field != TagField.Track && field != TagField.Year) return false
        val a = expected.substringBefore('/').trim().toIntOrNull()
        return a != null && a == actual.substringBefore('/').trim().toIntOrNull()
    }

    /** The tag [write] edits, or null when the file has none of its default type. */
    private fun editableTag(audioFile: AudioFile): Tag? = when (audioFile) {
        is MP3File -> audioFile.iD3v2Tag
        else -> when (val tag = audioFile.tag) {
            is WavTag -> tag.takeIf { it.isExistingInfoTag || it.isExistingId3Tag }
            is FlacTag -> tag.takeIf { flacHasVorbisComment(audioFile.file) }
            is Mp4Tag -> tag.takeIf { mp4HasIlst(audioFile.file) }
            else -> tag
        }
    }

    /** Every tag container present, labelled so raw IDs from different containers never collide. */
    private fun containers(audioFile: AudioFile): List<Pair<String, Tag>> = when (audioFile) {
        is MP3File -> listOfNotNull(audioFile.iD3v2Tag?.let { "id3v2" to it })
        else -> when (val tag = audioFile.tag) {
            null -> emptyList()
            is WavTag -> listOfNotNull(
                tag.infoTag?.takeIf { tag.isExistingInfoTag }?.let { "info" to it },
                tag.iD3Tag?.takeIf { tag.isExistingId3Tag }?.let { "id3v2" to it },
            )
            is FlacTag -> listOf("flac" to tag)
            is Mp4Tag -> listOf("mp4" to tag)
            else -> listOf("vorbis" to tag)
        }
    }

    private fun formatOf(audioFile: AudioFile, file: File): String = when (audioFile) {
        is MP3File -> listOfNotNull(
            audioFile.iD3v2Tag?.let { "id3v2.${it.majorVersion}" },
            audioFile.iD3v1Tag?.let { if (it is ID3v11Tag) "id3v1.1" else "id3v1" },
            "lyrics3".takeIf { hasLyrics3(file, audioFile.hasID3v1Tag()) },
        ).joinToString("+").ifEmpty { "none" }
        else -> when (val tag = audioFile.tag) {
            is WavTag -> "wav:" + listOfNotNull(
                "info".takeIf { tag.isExistingInfoTag },
                tag.iD3Tag?.takeIf { tag.isExistingId3Tag }?.let { "id3v2.${it.majorVersion}" },
            ).joinToString("+").ifEmpty { "none" }
            is FlacTag -> if (flacHasVorbisComment(file)) "flac:vorbis" else "flac:none"
            is Mp4Tag -> if (mp4HasIlst(file)) "mp4:ilst" else "mp4:none"
            null -> "none"
            else -> tag.javaClass.simpleName
        }
    }

    /** JAudioTagger does not read Lyrics3, so look for its end marker before the ID3v1 tag (or file end). */
    private fun hasLyrics3(file: File, hasId3v1: Boolean): Boolean {
        val marker = tail(file, LYRICS3_MARKER_SIZE, if (hasId3v1) ID3V1_SIZE else 0)
        val text = String(marker, Charsets.ISO_8859_1)
        return text == "LYRICS200" || text == "LYRICSEND"
    }

    /** [size] bytes that end [skipFromEnd] bytes before the end of [file]; empty if the file is too short. */
    private fun tail(file: File, size: Int, skipFromEnd: Int): ByteArray =
        RandomAccessFile(file, "r").use { raf ->
            val start = raf.length() - skipFromEnd - size
            if (start < 0) return ByteArray(0)
            ByteArray(size).also {
                raf.seek(start)
                raf.readFully(it)
            }
        }

    private fun total(tag: Tag, numberKey: FieldKey, totalKey: FieldKey): String? {
        tag.firstOrNull(totalKey)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        // Some Vorbis comments keep "3/12" in the number field.
        return tag.firstOrNull(numberKey)?.substringAfter('/', "")?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * FLAC picture blocks are edited directly: FlacTag turns an [Artwork] into a picture block through
     * Artwork.setImageFromData, which AndroidArtwork does not implement (it throws
     * UnsupportedOperationException), so the generic path fails for every FLAC cover on Android.
     */
    private fun replaceFlacFrontCover(tag: FlacTag, jpeg: ByteArray) {
        val (width, height) = jpegSize(jpeg) ?: (0 to 0)
        val images = tag.images
        images.removeAll { it.pictureType == PICTURE_TYPE_FRONT_COVER }
        images.add(0, MetadataBlockDataPicture(jpeg, PICTURE_TYPE_FRONT_COVER, "image/jpeg", "", width, height, 24, 0))
    }

    private fun frontCover(jpeg: ByteArray): Artwork = AndroidArtwork().apply {
        binaryData = jpeg
        mimeType = "image/jpeg"
        pictureType = PICTURE_TYPE_FRONT_COVER
        description = ""
    }

    /** MP4 cover art has no picture type; every MP4 cover counts as the front cover. */
    private fun pictureType(tag: Tag, artwork: Artwork): Int =
        if (tag is Mp4Tag) PICTURE_TYPE_FRONT_COVER else artwork.pictureType

    /** WAV INFO values keep their NUL terminator when read (and lose it when written), so strip it. */
    private fun Tag.firstOrNull(key: FieldKey): String? =
        try {
            getFirst(key)?.trimEnd('\u0000')
        } catch (_: KeyNotFoundException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        }

    private fun Tag.fieldsOrEmpty(key: FieldKey): List<org.jaudiotagger.tag.TagField> =
        try {
            getFields(key)
        } catch (_: KeyNotFoundException) {
            emptyList()
        } catch (_: UnsupportedOperationException) {
            emptyList()
        }

    private fun Tag.artworkListOrEmpty(): List<Artwork> =
        try {
            artworkList
        } catch (_: UnsupportedOperationException) {
            emptyList()
        }

    private inline fun <T> guard(file: File, block: () -> T): T =
        try {
            block()
        } catch (e: TagEngineException) {
            throw e
        } catch (e: Exception) {
            throw TagEngineException("${file.name}: ${e.message ?: e.javaClass.simpleName}", e)
        }

    private companion object {
        // OGG is excluded on purpose: edits threw UnsupportedOperationException on the device spike.
        val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "m4a", "wav")

        val FIELD_KEYS = mapOf(
            TagField.Title to FieldKey.TITLE,
            TagField.Artist to FieldKey.ARTIST,
            TagField.Album to FieldKey.ALBUM,
            TagField.AlbumArtist to FieldKey.ALBUM_ARTIST,
            TagField.Track to FieldKey.TRACK,
            TagField.Disc to FieldKey.DISC_NO,
            TagField.Year to FieldKey.YEAR,
            TagField.Genre to FieldKey.GENRE,
        )

        /** The fields a WAV INFO tag can store. */
        val INFO_FIELD_KEYS = FIELD_KEYS.values.filter { it != FieldKey.DISC_NO }.toSet()

        const val ID3V1_SIZE = 128
        const val LYRICS3_MARKER_SIZE = 9

        /** Held so the logger (and its level) is not garbage collected. */
        val jaudiotaggerLogger: Logger = Logger.getLogger("org.jaudiotagger")

        @Volatile
        private var configured = false

        @Synchronized
        fun configureJAudioTagger() {
            if (configured) return
            TagOptionSingleton.getInstance().apply {
                isAndroid = true
                // Leave ID3v1 and Lyrics3 bytes untouched: never add, rewrite or remove them.
                isId3v1Save = false
                isLyrics3Save = false
                // An INFO-only WAV edits INFO; a WAV with an ID3 chunk edits that.
                wavOptions = WavOptions.READ_ID3_UNLESS_ONLY_INFO
                wavSaveOptions = WavSaveOptions.SAVE_EXISTING_AND_ACTIVE
            }
            jaudiotaggerLogger.level = Level.WARNING
            configured = true
        }
    }
}

/**
 * True when [file] has a FLAC VORBIS_COMMENT metadata block (type 4). JAudioTagger creates an empty
 * Vorbis comment on read when there is none, so presence is read from the block headers. A leading
 * ID3v2 tag is skipped.
 */
internal fun flacHasVorbisComment(file: File): Boolean {
    RandomAccessFile(file, "r").use { raf ->
        val magic = ByteArray(4)
        raf.readFully(magic)
        if (String(magic, Charsets.ISO_8859_1).startsWith("ID3")) {
            raf.seek(6)
            val size = (0 until 4).fold(0) { acc, _ -> (acc shl 7) or (raf.readUnsignedByte() and 0x7f) }
            raf.seek(10L + size)
            raf.readFully(magic)
        }
        if (String(magic, Charsets.ISO_8859_1) != "fLaC") return false
        while (true) {
            val header = raf.readUnsignedByte()
            val length = (raf.readUnsignedByte() shl 16) or (raf.readUnsignedByte() shl 8) or raf.readUnsignedByte()
            if (header and 0x7f == FLAC_BLOCK_VORBIS_COMMENT) return true
            if (header and 0x80 != 0) return false
            raf.seek(raf.filePointer + length)
        }
    }
}

/**
 * True when [file] has an MP4 `ilst` atom under `moov/udta/meta` (or `moov/meta`). JAudioTagger creates
 * an empty tag on read when there is none, so presence is read from the atom tree.
 */
internal fun mp4HasIlst(file: File): Boolean =
    RandomAccessFile(file, "r").use { raf ->
        val moov = raf.findAtom(0, raf.length(), "moov") ?: return false
        val parents = listOfNotNull(raf.findAtom(moov.start, moov.end, "udta"), moov)
        parents.any { parent ->
            val meta = raf.findAtom(parent.start, parent.end, "meta") ?: return@any false
            // iTunes `meta` is a full box (4 bytes version and flags); QuickTime `meta` is not.
            raf.findAtom(meta.start + 4, meta.end, "ilst") != null || raf.findAtom(meta.start, meta.end, "ilst") != null
        }
    }

/** Byte offsets of an atom's content: from [start] (inclusive) to [end] (exclusive). */
private class AtomContent(val start: Long, val end: Long)

/** Content of the first [type] atom found among the atoms laid out from [start] to [end]. */
private fun RandomAccessFile.findAtom(start: Long, end: Long, type: String): AtomContent? {
    var position = start
    while (position + 8 <= end) {
        seek(position)
        var size = readInt().toLong() and 0xffffffffL
        val atomType = ByteArray(4).also { readFully(it) }
        var headerSize = 8L
        if (size == 1L) {
            size = readLong()
            headerSize = 16L
        } else if (size == 0L) {
            size = end - position
        }
        if (size < headerSize) return null
        if (String(atomType, Charsets.ISO_8859_1) == type) return AtomContent(position + headerSize, minOf(position + size, end))
        position += size
    }
    return null
}

private const val FLAC_BLOCK_VORBIS_COMMENT = 4

/**
 * Width and height of a JPEG from its first start-of-frame segment, or null when there is none. The FLAC picture
 * block stores both; reading them from the header avoids decoding the image.
 */
internal fun jpegSize(jpeg: ByteArray): Pair<Int, Int>? {
    fun u8(i: Int) = jpeg[i].toInt() and 0xff
    fun u16(i: Int) = (u8(i) shl 8) or u8(i + 1)
    if (jpeg.size < 4 || u8(0) != 0xff || u8(1) != 0xd8) return null
    var i = 2
    while (i + 4 <= jpeg.size) {
        if (u8(i) != 0xff) return null
        val marker = u8(i + 1)
        if (marker == 0xff) {
            i++
            continue
        }
        if (marker == 0xd9 || marker == 0xda) return null
        val length = u16(i + 2)
        // SOF0 to SOF15, except DHT (C4), JPG (C8) and DAC (CC).
        if (marker in 0xc0..0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc) {
            if (i + 9 > jpeg.size) return null
            return u16(i + 7) to u16(i + 5)
        }
        i += 2 + length
    }
    return null
}
