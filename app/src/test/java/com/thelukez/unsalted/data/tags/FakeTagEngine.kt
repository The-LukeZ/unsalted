package com.thelukez.unsalted.data.tags

import com.thelukez.unsalted.domain.tags.ArtworkChange
import com.thelukez.unsalted.domain.tags.AudioTags
import com.thelukez.unsalted.domain.tags.FieldChange
import com.thelukez.unsalted.domain.tags.PICTURE_TYPE_FRONT_COVER
import com.thelukez.unsalted.domain.tags.Picture
import com.thelukez.unsalted.domain.tags.TagEdit
import com.thelukez.unsalted.domain.tags.TagField
import com.thelukez.unsalted.domain.tags.TagSnapshot
import com.thelukez.unsalted.domain.tags.sha256Hex
import java.io.File

/**
 * [TagEngine] over a fake file format: a first line `TAGS Title=a|Artist=b` followed by the audio body.
 * Values must not contain `|`, `=` or a line break. A `COVER=<sha256>` entry stands for an embedded front cover.
 */
class FakeTagEngine : TagEngine {
    var throwOnWrite = false

    /** When set, [write] also changes this field, which the edit did not ask for. */
    var corruptField: TagField? = null

    /** When true, [write] also changes the audio body. */
    var corruptAudio = false

    /** What [supportsCover] reports. */
    var coverSupported = true

    /** Files with these names cannot store a cover, whatever [coverSupported] says. */
    val coverUnsupportedNames = mutableSetOf<String>()

    /** Names of every file passed to any method, in call order. */
    val touchedFiles = mutableListOf<String>()

    /** Names of the files passed to [inspect], in call order. */
    val inspectedFiles = mutableListOf<String>()

    /** How many times [read] or [snapshot] parsed a file on its own. */
    var separateReads = 0
        private set

    override fun supports(file: File): Boolean {
        touchedFiles += file.name
        return file.extension.lowercase() in setOf("mp3", "flac")
    }

    override fun supportsCover(file: File): Boolean {
        touchedFiles += file.name
        return coverSupported && file.name !in coverUnsupportedNames
    }

    override fun read(file: File): AudioTags {
        touchedFiles += file.name
        separateReads++
        return tagsOf(file)
    }

    override fun snapshot(file: File): TagSnapshot {
        touchedFiles += file.name
        separateReads++
        return snapshotOf(file)
    }

    private fun tagsOf(file: File) = AudioTags(parse(file).first, trackTotal = null, discTotal = null)

    private fun snapshotOf(file: File): TagSnapshot {
        val values = parse(file).first
        return TagSnapshot(
            format = "fake",
            rawFields = values.map { (field, value) -> field.name to listOf(sha256(value.toByteArray())) }.toMap(),
            pictures = cover(file.readBytes())?.let { listOf(Picture(PICTURE_TYPE_FRONT_COVER, it)) }.orEmpty(),
            audioSha256 = "",
        )
    }

    override fun editedRawIds(before: File, after: File, edit: TagEdit): Set<String> =
        edit.changedFields.map { it.name }.toSet()

    override fun inspect(file: File, edit: TagEdit): TagReading {
        touchedFiles += file.name
        inspectedFiles += file.name
        return TagReading(tagsOf(file), snapshotOf(file), editedRawIds(file, file, edit))
    }

    override fun write(file: File, edit: TagEdit) {
        touchedFiles += file.name
        if (throwOnWrite) throw TagEngineException("${file.name}: injected write failure")
        val bytes = file.readBytes()
        val (values, body) = parse(bytes)
        val updated = values.toMutableMap()
        val cover = when (val artwork = edit.artwork) {
            ArtworkChange.Keep -> cover(bytes)
            ArtworkChange.Remove -> null
            is ArtworkChange.Replace -> artwork.jpeg.sha256Hex()
        }
        for ((field, change) in edit.fields) {
            when (change) {
                FieldChange.Keep -> Unit
                is FieldChange.Set -> updated[field] = change.value
                FieldChange.Clear -> updated.remove(field)
            }
        }
        corruptField?.let { updated[it] = "corrupted" }
        file.writeBytes(encode(updated, if (corruptAudio) body + "x".toByteArray() else body, cover))
    }

    companion object {
        private const val COVER = "COVER"

        fun encode(values: Map<TagField, String>, body: ByteArray, coverSha256: String? = null): ByteArray {
            val entries = values.entries.map { "${it.key.name}=${it.value}" } + listOfNotNull(coverSha256?.let { "$COVER=$it" })
            val header = "TAGS " + entries.joinToString("|") + "\n"
            return header.toByteArray() + body
        }

        fun cover(bytes: ByteArray): String? = entries(bytes)[COVER]

        fun parse(file: File): Pair<Map<TagField, String>, ByteArray> = parse(file.readBytes())

        fun parse(bytes: ByteArray): Pair<Map<TagField, String>, ByteArray> {
            val values = entries(bytes).filterKeys { it != COVER }.mapKeys { TagField.valueOf(it.key) }
            return values to bytes.copyOfRange(headerEnd(bytes) + 1, bytes.size)
        }

        private fun headerEnd(bytes: ByteArray): Int {
            val end = bytes.indexOf('\n'.code.toByte())
            if (end < 0 || !String(bytes, 0, end).startsWith("TAGS ")) throw TagEngineException("no tag header")
            return end
        }

        private fun entries(bytes: ByteArray): Map<String, String> =
            String(bytes, 0, headerEnd(bytes)).removePrefix("TAGS ").split('|').filter { it.isNotEmpty() }.associate {
                val (key, value) = it.split('=', limit = 2)
                key to value
            }
    }
}
