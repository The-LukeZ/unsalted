package com.thelukez.lzmusic.data.tags

import com.thelukez.lzmusic.domain.tags.ArtworkChange
import com.thelukez.lzmusic.domain.tags.AudioTags
import com.thelukez.lzmusic.domain.tags.FieldChange
import com.thelukez.lzmusic.domain.tags.TagEdit
import com.thelukez.lzmusic.domain.tags.TagField
import com.thelukez.lzmusic.domain.tags.TagSnapshot
import java.io.File

/**
 * [TagEngine] over a fake file format: a first line `TAGS Title=a|Artist=b` followed by the audio body.
 * Values must not contain `|`, `=` or a line break.
 */
class FakeTagEngine : TagEngine {
    var throwOnWrite = false

    /** When set, [write] also changes this field, which the edit did not ask for. */
    var corruptField: TagField? = null

    /** When true, [write] also changes the audio body. */
    var corruptAudio = false

    /** Names of every file passed to any method, in call order. */
    val touchedFiles = mutableListOf<String>()

    override fun supports(file: File): Boolean {
        touchedFiles += file.name
        return file.extension.lowercase() in setOf("mp3", "flac")
    }

    override fun read(file: File): AudioTags {
        touchedFiles += file.name
        return AudioTags(parse(file).first, trackTotal = null, discTotal = null)
    }

    override fun snapshot(file: File): TagSnapshot {
        touchedFiles += file.name
        val values = parse(file).first
        return TagSnapshot(
            format = "fake",
            rawFields = values.map { (field, value) -> field.name to listOf(sha256(value.toByteArray())) }.toMap(),
            pictures = emptyList(),
            audioSha256 = "",
        )
    }

    override fun editedRawIds(before: File, after: File, edit: TagEdit): Set<String> =
        edit.changedFields.map { it.name }.toSet()

    override fun write(file: File, edit: TagEdit) {
        touchedFiles += file.name
        if (throwOnWrite) throw TagEngineException("${file.name}: injected write failure")
        require(edit.artwork == ArtworkChange.Keep) { "fake engine has no artwork" }
        val (values, body) = parse(file)
        val updated = values.toMutableMap()
        for ((field, change) in edit.fields) {
            when (change) {
                FieldChange.Keep -> Unit
                is FieldChange.Set -> updated[field] = change.value
                FieldChange.Clear -> updated.remove(field)
            }
        }
        corruptField?.let { updated[it] = "corrupted" }
        file.writeBytes(encode(updated, if (corruptAudio) body + "x".toByteArray() else body))
    }

    companion object {
        fun encode(values: Map<TagField, String>, body: ByteArray): ByteArray {
            val header = "TAGS " + values.entries.joinToString("|") { "${it.key.name}=${it.value}" } + "\n"
            return header.toByteArray() + body
        }

        fun parse(file: File): Pair<Map<TagField, String>, ByteArray> = parse(file.readBytes())

        fun parse(bytes: ByteArray): Pair<Map<TagField, String>, ByteArray> {
            val end = bytes.indexOf('\n'.code.toByte())
            if (end < 0) throw TagEngineException("no tag header")
            val header = String(bytes, 0, end)
            if (!header.startsWith("TAGS ")) throw TagEngineException("no tag header")
            val values = header.removePrefix("TAGS ").split('|').filter { it.isNotEmpty() }.associate {
                val (key, value) = it.split('=', limit = 2)
                TagField.valueOf(key) to value
            }
            return values to bytes.copyOfRange(end + 1, bytes.size)
        }
    }
}
