package com.thelukez.lzmusic.data.tags

import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thelukez.lzmusic.domain.tags.ArtworkChange
import com.thelukez.lzmusic.domain.tags.AudioTags
import com.thelukez.lzmusic.domain.tags.FieldChange
import com.thelukez.lzmusic.domain.tags.TagEdit
import com.thelukez.lzmusic.domain.tags.TagField
import com.thelukez.lzmusic.domain.tags.TagSnapshot
import com.thelukez.lzmusic.domain.tags.verifyEdit
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs

/**
 * Runs [JAudioTaggerEngine] against real music files on the phone and logs one line per file with tag
 * [LOG_TAG]. Originals are only read: every edit happens on a copy in the app's cache directory.
 * Optional instrumentation argument `ids` (comma-separated MediaStore IDs) picks exact files.
 */
@RunWith(AndroidJUnit4::class)
class TagEngineSpike {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val engine = JAudioTaggerEngine()

    private class Candidate(
        val id: Long,
        val name: String,
        val extension: String,
        val dataPath: String,
        val size: Long,
    ) {
        val uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    }

    private class RetrieverValues(
        val mime: String?,
        val durationMs: Long?,
        val hasImage: String?,
        val hasEmbeddedPicture: Boolean,
        val title: String?,
        val albumArtist: String?,
        val genre: String?,
        val date: String?,
        val track: String?,
        val disc: String?,
    )

    @Test
    fun spikeEachFormat() {
        val workDir = File(context.cacheDir, "spike").apply {
            deleteRecursively()
            mkdirs()
        }
        val failures = mutableListOf<String>()
        var checked = 0
        try {
            val jpeg = makeJpeg()
            for (candidate in chooseFiles()) {
                val result = runCatching { spikeOne(candidate, workDir, jpeg) }
                    .getOrElse { Result("FAIL", "exception: ${it.message ?: it.javaClass.simpleName}", "?", "?", "?") }
                checked++
                val line = listOf(
                    candidate.extension, candidate.name, result.status, result.problems,
                    result.durationDelta, result.formats, result.totals,
                ).joinToString(" | ")
                Log.i(LOG_TAG, line)
                if (result.status == "FAIL") failures += line
            }
        } finally {
            workDir.deleteRecursively()
        }
        Log.i(LOG_TAG, "done: $checked files, ${failures.size} failed")
        assertTrue("no music files to check", checked > 0)
        assertTrue("${failures.size} of $checked files failed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private class Result(
        val status: String,
        val problems: String,
        val durationDelta: String,
        val formats: String,
        val totals: String,
    )

    private fun spikeOne(candidate: Candidate, workDir: File, jpeg: ByteArray): Result {
        val problems = mutableListOf<String>()
        val backup = File(workDir, "${candidate.id}-backup.${candidate.extension}")
        val edited = File(workDir, "${candidate.id}-edit.${candidate.extension}")

        context.contentResolver.openInputStream(candidate.uri)?.use { input ->
            backup.outputStream().use { input.copyTo(it) }
        } ?: return Result("FAIL", "cannot open content uri", "?", "?", "?")
        backup.copyTo(edited, overwrite = true)

        if (!engine.supports(backup)) {
            return Result("SKIP", "engine does not support this file", "-", "-", "-")
        }

        val beforeTags = engine.read(backup)
        val beforeSnapshot = engine.snapshot(backup).withAudioHash(backup)

        // Read-only check of the original path: Task 12 reads tags straight from it.
        try {
            val direct = engine.read(File(candidate.dataPath))
            if (direct != beforeTags) problems += "direct read differs from copy read"
        } catch (e: Exception) {
            problems += "direct path read failed: ${e.message}"
        }

        val oldTitle = beforeTags.values[TagField.Title].orEmpty()
        val edit = TagEdit(
            fields = mapOf(
                TagField.Title to FieldChange.Set("$oldTitle spike"),
                TagField.Track to FieldChange.Set("7"),
                TagField.Genre to FieldChange.Clear,
            ),
            artwork = ArtworkChange.Replace(jpeg),
        )
        val retrieverBefore = retrieve(backup)

        engine.write(edited, edit)

        val afterTags = engine.read(edited)
        val afterSnapshot = engine.snapshot(edited).withAudioHash(edited)
        val editedRawIds = engine.editedRawIds(backup, edited, edit)
        for (problem in verifyEdit(beforeSnapshot, afterSnapshot, beforeTags, afterTags, edit, editedRawIds)) {
            problems += "verify: $problem"
        }

        val retrieverAfter = retrieve(edited)
        val delta = durationDelta(retrieverBefore, retrieverAfter)
        problems += compareRetriever(retrieverBefore, retrieverAfter, oldTitle, delta)

        return Result(
            status = if (problems.isEmpty()) "PASS" else "FAIL",
            problems = if (problems.isEmpty()) "none" else problems.joinToString("; "),
            durationDelta = delta?.toString() ?: "?",
            formats = "${beforeSnapshot.format} -> ${afterSnapshot.format}",
            totals = "${totals(beforeTags)} -> ${totals(afterTags)}",
        )
    }

    private fun TagSnapshot.withAudioHash(file: File): TagSnapshot = copy(audioSha256 = audioSampleSha256(file))

    private fun totals(tags: AudioTags): String = "${tags.trackTotal ?: "-"}/${tags.discTotal ?: "-"}"

    private fun durationDelta(before: RetrieverValues, after: RetrieverValues): Long? {
        val a = before.durationMs ?: return null
        val b = after.durationMs ?: return null
        return abs(a - b)
    }

    private fun compareRetriever(
        before: RetrieverValues,
        after: RetrieverValues,
        oldTitle: String,
        durationDelta: Long?,
    ): List<String> {
        val problems = mutableListOf<String>()
        if (before.mime != after.mime) problems += "mime ${before.mime} -> ${after.mime}"
        if (durationDelta == null) {
            problems += "duration unavailable (${before.durationMs} -> ${after.durationMs})"
        } else if (durationDelta > DURATION_TOLERANCE_MS) {
            problems += "duration delta ${durationDelta}ms over $DURATION_TOLERANCE_MS"
        }
        if (after.title?.trim() != "$oldTitle spike".trim()) problems += "retriever title '${after.title}'"
        if (after.track == null || !TRACK_SEVEN.matches(after.track.trim())) problems += "retriever track '${after.track}'"
        if (!after.genre.isNullOrEmpty()) problems += "retriever genre '${after.genre}'"
        if (after.hasImage != "yes") {
            problems += "has_image '${after.hasImage}' (embeddedPicture=${after.hasEmbeddedPicture})"
        }
        if (before.albumArtist != after.albumArtist) problems += "album artist '${before.albumArtist}' -> '${after.albumArtist}'"
        if (before.date != after.date) problems += "date '${before.date}' -> '${after.date}'"
        if (before.disc != after.disc) problems += "disc '${before.disc}' -> '${after.disc}'"
        return problems
    }

    private fun retrieve(file: File): RetrieverValues {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            fun meta(key: Int) = retriever.extractMetadata(key)
            return RetrieverValues(
                mime = meta(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                durationMs = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
                hasImage = meta(MediaMetadataRetriever.METADATA_KEY_HAS_IMAGE),
                hasEmbeddedPicture = retriever.embeddedPicture != null,
                title = meta(MediaMetadataRetriever.METADATA_KEY_TITLE),
                albumArtist = meta(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                genre = meta(MediaMetadataRetriever.METADATA_KEY_GENRE),
                date = meta(MediaMetadataRetriever.METADATA_KEY_DATE),
                track = meta(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER),
                disc = meta(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER),
            )
        } finally {
            retriever.release()
        }
    }

    private fun makeJpeg(): ByteArray {
        val bitmap = Bitmap.createBitmap(COVER_SIZE, COVER_SIZE, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.rgb(200, 60, 40))
        val out = ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) { "jpeg compress failed" }
        bitmap.recycle()
        return out.toByteArray()
    }

    /** The files named by the `ids` argument, or per extension up to [PER_EXTENSION] diverse files. */
    private fun chooseFiles(): List<Candidate> {
        val ids = InstrumentationRegistry.getArguments().getString("ids")
            ?.split(',')?.mapNotNull { it.trim().toLongOrNull() }?.toSet()
        if (ids != null) {
            val wanted = queryCandidates(requireMusic = false).filter { it.id in ids }
            val missing = ids - wanted.map { it.id }.toSet()
            if (missing.isNotEmpty()) Log.w(LOG_TAG, "ids not found in MediaStore: $missing")
            return wanted
        }
        return queryCandidates(requireMusic = true)
            .groupBy { it.extension }
            .toSortedMap()
            .flatMap { (_, group) -> pickDiverse(group) }
    }

    private fun queryCandidates(requireMusic: Boolean): List<Candidate> {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
        )
        val selection = if (requireMusic) "${MediaStore.Audio.Media.IS_MUSIC} != 0" else null
        val result = mutableListOf<Candidate>()
        context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null, null)
            ?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(1) ?: continue
                    val data = cursor.getString(2) ?: continue
                    val extension = name.substringAfterLast('.', "").lowercase()
                    if (extension.isEmpty()) continue
                    result += Candidate(cursor.getLong(0), name, extension, data, cursor.getLong(3))
                }
            }
        return result
    }

    /**
     * Reads the tags of the [PRE_READ_LIMIT] largest files (read only, by original path), scores them for
     * diversity and returns the best [PER_EXTENSION]. A group with no supported file yields one file, which
     * the spike then logs as SKIP.
     */
    private fun pickDiverse(group: List<Candidate>): List<Candidate> {
        val largest = group.sortedByDescending { it.size }.take(PRE_READ_LIMIT)
        val scored = largest.mapNotNull { candidate ->
            val file = File(candidate.dataPath)
            val supported = runCatching { engine.supports(file) }.getOrDefault(false)
            if (!supported) return@mapNotNull null
            candidate to runCatching { diversityScore(file) }.getOrDefault(0)
        }
        if (scored.isEmpty()) return largest.take(1)
        return scored.sortedWith(compareByDescending<Pair<Candidate, Int>> { it.second }.thenByDescending { it.first.size })
            .take(PER_EXTENSION)
            .map { it.first }
    }

    /** One point each for ID3v2.3 with ID3v1, several pictures, a track total, and TXXX/USLT/COMM frames. */
    private fun diversityScore(file: File): Int {
        val tags = engine.read(file)
        val snapshot = engine.snapshot(file)
        var score = 0
        if (snapshot.format.startsWith("id3v2.3") && snapshot.format.contains("id3v1")) score++
        if (snapshot.pictures.size > 1) score++
        if (tags.trackTotal != null) score++
        if (snapshot.rawFields.keys.any { id -> EXTRA_FRAMES.any { id.endsWith(":$it") } }) score++
        return score
    }

    private companion object {
        const val LOG_TAG = "TagSpike"
        const val PER_EXTENSION = 5
        const val PRE_READ_LIMIT = 40
        const val COVER_SIZE = 600
        const val DURATION_TOLERANCE_MS = 250L
        val EXTRA_FRAMES = listOf("TXXX", "USLT", "COMM")

        /** The retriever may return the track as "7" or "7/12". */
        val TRACK_SEVEN = Regex("7(/\\d*)?")
    }
}
