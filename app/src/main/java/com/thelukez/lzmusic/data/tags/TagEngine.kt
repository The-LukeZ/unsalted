package com.thelukez.lzmusic.data.tags

import com.thelukez.lzmusic.domain.tags.AudioTags
import com.thelukez.lzmusic.domain.tags.TagEdit
import com.thelukez.lzmusic.domain.tags.TagSnapshot
import java.io.File

class TagEngineException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Reads and writes the tags of one audio file. Every method throws [TagEngineException] on failure.
 * The engine picks its reader by file extension, so every file handed to it keeps the original's extension.
 */
interface TagEngine {
    /** True when the file's format can be edited. */
    fun supports(file: File): Boolean

    /** True when [write] can store cover art in the file as it is (some formats, such as WAV INFO, cannot). */
    fun supportsCover(file: File): Boolean

    fun read(file: File): AudioTags

    /** Every tag container present in [file], reduced to hashes for [com.thelukez.lzmusic.domain.tags.verifyEdit]. */
    fun snapshot(file: File): TagSnapshot

    /** Raw field IDs that [edit] may change, taken from both [before] and [after]. */
    fun editedRawIds(before: File, after: File, edit: TagEdit): Set<String>

    /** Applies [edit] to the existing tag of [file] in place. */
    fun write(file: File, edit: TagEdit)
}
