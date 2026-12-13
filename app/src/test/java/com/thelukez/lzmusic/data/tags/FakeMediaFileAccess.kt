package com.thelukez.lzmusic.data.tags

import java.io.File
import java.io.IOException

/** In-memory [MediaFileAccess]: each song is a byte array. Any operation can be made to fail once or always. */
class FakeMediaFileAccess : MediaFileAccess {
    enum class Op { CopyTo, WriteBack, Sha256Of, Rename }

    val songs = mutableMapOf<Long, ByteArray>()
    val displayNames = mutableMapOf<Long, String>()

    private val failOnce = mutableSetOf<Op>()
    private val failAlways = mutableSetOf<Op>()

    /** When set, the next [writeBack] stores these bytes instead of the source's. */
    var corruptNextWriteBack: ByteArray? = null

    /** When set, [rename] stores and reports this name instead of the requested one. */
    var adjustedName: String? = null

    /** Called at the start of every [writeBack], before anything is written. */
    var onWriteBack: (source: File, songId: Long) -> Unit = { _, _ -> }

    fun failOnce(op: Op) {
        failOnce += op
    }

    fun failAlways(op: Op) {
        failAlways += op
    }

    private fun check(op: Op) {
        if (op in failAlways || failOnce.remove(op)) throw IOException("injected $op failure")
    }

    private fun bytes(songId: Long): ByteArray = songs[songId] ?: throw IOException("no song $songId")

    override fun copyTo(songId: Long, target: File) {
        check(Op.CopyTo)
        target.writeBytes(bytes(songId))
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

    override fun absolutePath(songId: Long): String? = displayNames[songId]?.let { "/storage/emulated/0/Music/$it" }
}
