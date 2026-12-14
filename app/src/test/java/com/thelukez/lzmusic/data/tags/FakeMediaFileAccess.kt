package com.thelukez.lzmusic.data.tags

import java.io.File
import java.io.IOException

/** In-memory [MediaFileAccess]: each song is a byte array. Any operation can be made to fail once or always. */
class FakeMediaFileAccess : MediaFileAccess {
    enum class Op { CopyTo, WriteBack, Sha256Of, Rename }

    val songs = mutableMapOf<Long, ByteArray>()
    val displayNames = mutableMapOf<Long, String>()

    /** Per operation: how many calls still succeed before the one that fails once. */
    private val failOnce = mutableMapOf<Op, Int>()
    private val failAlways = mutableSetOf<Op>()

    /** When true, the next [copyTo] writes only the first half of the song. */
    var truncateNextCopy = false

    /** When set, the next [writeBack] stores these bytes instead of the source's. */
    var corruptNextWriteBack: ByteArray? = null

    /** When set, [rename] stores and reports this name instead of the requested one. */
    var adjustedName: String? = null

    /** How many times [copyTo] was called: a skipped song must not be copied. */
    var copyCount = 0
        private set

    /**
     * When set, [absolutePath] writes the song's current bytes to a file of its display name in this directory
     * and returns that path, so code that reads the original in place finds a real file.
     */
    var directory: File? = null

    /** Called at the start of every [writeBack], before anything is written. */
    var onWriteBack: (source: File, songId: Long) -> Unit = { _, _ -> }

    /** Fails the call to [op] that follows [skip] successful ones, then succeeds again. */
    fun failOnce(op: Op, skip: Int = 0) {
        failOnce[op] = skip
    }

    fun failAlways(op: Op) {
        failAlways += op
    }

    private fun check(op: Op) {
        if (op in failAlways) throw IOException("injected $op failure")
        val skip = failOnce[op] ?: return
        if (skip > 0) {
            failOnce[op] = skip - 1
        } else {
            failOnce.remove(op)
            throw IOException("injected $op failure")
        }
    }

    private fun bytes(songId: Long): ByteArray = songs[songId] ?: throw IOException("no song $songId")

    override fun copyTo(songId: Long, target: File) {
        copyCount++
        check(Op.CopyTo)
        val bytes = bytes(songId)
        target.writeBytes(if (truncateNextCopy) bytes.copyOf(bytes.size / 2) else bytes)
        truncateNextCopy = false
    }

    override fun writeBack(source: File, songId: Long) {
        onWriteBack(source, songId)
        check(Op.WriteBack)
        bytes(songId)
        songs[songId] = corruptNextWriteBack?.also { corruptNextWriteBack = null } ?: source.readBytes()
    }

    override fun sha256Of(songId: Long): String {
        check(Op.Sha256Of)
        return sha256(bytes(songId))
    }

    override fun rename(songId: Long, newDisplayName: String): String {
        check(Op.Rename)
        val name = adjustedName ?: newDisplayName
        displayNames[songId] = name
        return name
    }

    override fun absolutePath(songId: Long): String? {
        val name = displayNames[songId] ?: return null
        val dir = directory ?: return "/storage/emulated/0/Music/$name"
        return File(dir, name).also { it.writeBytes(bytes(songId)) }.path
    }
}
