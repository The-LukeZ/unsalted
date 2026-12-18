package com.thelukez.unsalted.data.tags

import android.media.MediaMetadataRetriever
import java.io.File

/** What the platform reads from an audio file. [sampleSha256] hashes the compressed samples. */
data class AudioProbeResult(val mimeType: String?, val durationMs: Long, val sampleSha256: String)

/** Reads [AudioProbeResult] from a file; null when the platform cannot read it as audio. */
fun interface AudioProbe {
    fun probe(file: File): AudioProbeResult?
}

/**
 * [AudioProbe] over [MediaMetadataRetriever] and [audioSampleSha256]. Tag edits never change compressed
 * samples, so a different sample hash catches truncated bodies and broken M4A offsets.
 */
class RetrieverAudioProbe : AudioProbe {
    override fun probe(file: File): AudioProbeResult? =
        try {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(file.absolutePath)
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: return null
                AudioProbeResult(
                    mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                    durationMs = duration,
                    sampleSha256 = audioSampleSha256(file),
                )
            }
        } catch (_: Exception) {
            null
        }
}
