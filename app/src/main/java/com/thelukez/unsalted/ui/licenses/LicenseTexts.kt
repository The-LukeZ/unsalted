package com.thelukez.unsalted.ui.licenses

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import javax.inject.Inject

/** Reads the license files shipped in `assets/licenses/`. Both reads are blocking; call them off the main thread. */
class LicenseTexts(private val open: (String) -> InputStream) {
    @Inject constructor(@ApplicationContext context: Context) : this({ path -> context.assets.open(path) })

    /** The notice for the bundled libraries (JAudioTagger). */
    fun notice(): String = read(NOTICE_ASSET)

    /** The unmodified GNU LGPL, version 2.1. */
    fun lgpl(): String = read(LGPL_ASSET)

    private fun read(path: String): String = open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    companion object {
        const val NOTICE_ASSET = "licenses/jaudiotagger-notice.txt"
        const val LGPL_ASSET = "licenses/lgpl-2.1.txt"
    }
}

/**
 * Splits [text] at blank lines and joins the hard-wrapped lines of each part with one space, so a paragraph wraps to
 * the screen width. Only the on-screen view is reflowed; the asset keeps the original text.
 */
fun licenseParagraphs(text: String): List<String> =
    text.split(Regex("""\r?\n[ \t]*\r?\n"""))
        .map { block -> block.lines().joinToString(" ") { it.trim() }.replace(Regex("""\s+"""), " ").trim() }
        .filter { it.isNotEmpty() }
