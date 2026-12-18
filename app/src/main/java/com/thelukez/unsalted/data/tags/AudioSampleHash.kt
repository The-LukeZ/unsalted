package com.thelukez.unsalted.data.tags

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Lowercase hex SHA-256 over every compressed sample of the first audio track of [file], in order.
 * Tags, padding and container framing are not samples, so a pure tag edit leaves this hash unchanged.
 * Throws [IllegalStateException] when the file has no audio track.
 */
fun audioSampleSha256(file: File): String {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(file.absolutePath)
        val track = (0 until extractor.trackCount).firstOrNull { index ->
            extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: throw IllegalStateException("${file.name}: no audio track")
        extractor.selectTrack(track)

        val digest = MessageDigest.getInstance("SHA-256")
        var buffer = ByteBuffer.allocate(INITIAL_SAMPLE_BUFFER)
        while (true) {
            val size = extractor.sampleSize
            if (size < 0) break
            if (size > buffer.capacity()) buffer = ByteBuffer.allocate(size.toInt())
            buffer.clear()
            val read = extractor.readSampleData(buffer, 0)
            if (read < 0) break
            digest.update(buffer.array(), buffer.arrayOffset(), read)
            extractor.advance()
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    } finally {
        extractor.release()
    }
}

private const val INITIAL_SAMPLE_BUFFER = 256 * 1024
