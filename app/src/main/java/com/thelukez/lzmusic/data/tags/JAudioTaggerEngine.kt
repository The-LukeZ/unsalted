package com.thelukez.lzmusic.data.tags

import com.thelukez.lzmusic.domain.tags.ArtworkChange
import com.thelukez.lzmusic.domain.tags.AudioTags
import com.thelukez.lzmusic.domain.tags.FieldChange
import com.thelukez.lzmusic.domain.tags.PICTURE_TYPE_FRONT_COVER
import com.thelukez.lzmusic.domain.tags.Picture
import com.thelukez.lzmusic.domain.tags.TagEdit
import com.thelukez.lzmusic.domain.tags.TagField
import com.thelukez.lzmusic.domain.tags.TagSnapshot
import org.jaudiotagger.audio.AudioFile
import org.jaudiotagger.audio.AudioFileIO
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
import org.jaudiotagger.tag.vorbiscomment.VorbisCommentTag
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

    override fun supports(file: File): Boolean {
        val extension = file.extension.lowercase()
        if (extension !in SUPPORTED_EXTENSIONS) return false
        if (extension != "ogg") return true
        // JAudioTagger reads only Vorbis in OGG; Opus-in-OGG fails to open.
        return runCatching { AudioFileIO.read(file).tag is VorbisCommentTag }.getOrDefault(false)
    }

    override fun read(file: File): AudioTags = guard(file) {
        val tag = AudioFileIO.read(file).tag ?: return@guard AudioTags(emptyMap(), null, null)
        val values = mutableMapOf<TagField, String>()
        for ((field, key) in FIELD_KEYS) {
            val value = tag.firstOrNull(key) ?: continue
            values[field] = if (field == TagField.Track || field == TagField.Disc) {
                value.substringBefore('/').trim()
            } else {
                value
            }
        }
        AudioTags(
            values = values.filterValues { it.isNotEmpty() },
            trackTotal = total(tag, FieldKey.TRACK, FieldKey.TRACK_TOTAL),
            discTotal = total(tag, FieldKey.DISC_NO, FieldKey.DISC_TOTAL),
        )
    }

    override fun snapshot(file: File): TagSnapshot = guard(file) {
        val audioFile = AudioFileIO.read(file)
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
        TagSnapshot(format = formatOf(audioFile, file), rawFields = rawFields, pictures = pictures, audioSha256 = "")
    }

    override fun editedRawIds(before: File, after: File, edit: TagEdit): Set<String> = guard(before) {
        val keys = edit.changedFields.map { FIELD_KEYS.getValue(it) }.toMutableList()
        if (edit.artwork != ArtworkChange.Keep) keys += FieldKey.COVER_ART
        val ids = mutableSetOf<String>()
        for (file in listOf(before, after)) {
            for ((label, tag) in containers(AudioFileIO.read(file))) {
                for (key in keys) {
                    for (field in tag.fieldsOrEmpty(key)) ids += "$label:${field.id}"
                }
            }
        }
        ids
    }

    override fun write(file: File, edit: TagEdit) = guard(file) {
        val audioFile = AudioFileIO.read(file)
        val tag = editableTag(audioFile) ?: throw TagEngineException("no editable tag")
        for ((field, change) in edit.fields) {
            val key = FIELD_KEYS.getValue(field)
            when (change) {
                FieldChange.Keep -> Unit
                is FieldChange.Set -> tag.setField(key, change.value)
                FieldChange.Clear -> tag.deleteField(key)
            }
        }
        when (val artwork = edit.artwork) {
            ArtworkChange.Keep -> Unit
            ArtworkChange.Remove -> tag.deleteArtworkField()
            is ArtworkChange.Replace -> {
                val others = tag.artworkListOrEmpty().filter { pictureType(tag, it) != PICTURE_TYPE_FRONT_COVER }
                tag.deleteArtworkField()
                tag.addField(frontCover(artwork.jpeg))
                for (other in others) tag.addField(other)
            }
        }
        audioFile.commit()
    }

    /** The tag [write] edits, or null when the file has none of its default type. */
    private fun editableTag(audioFile: AudioFile): Tag? = when (audioFile) {
        is MP3File -> audioFile.iD3v2Tag
        else -> when (val tag = audioFile.tag) {
            is WavTag -> tag.takeIf { it.isExistingInfoTag || it.isExistingId3Tag }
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
            is FlacTag -> "flac:vorbis"
            is Mp4Tag -> "mp4"
            is VorbisCommentTag -> "ogg:vorbis"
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
        val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "m4a", "wav", "ogg")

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
