package com.thelukez.unsalted.data.tags

import com.thelukez.unsalted.domain.tags.sha256Hex
import java.io.File
import java.security.MessageDigest

/** Lowercase hex SHA-256 of [bytes]. */
fun sha256(bytes: ByteArray): String = bytes.sha256Hex()

/** Lowercase hex SHA-256 of [file], read in chunks so large files never sit in memory whole. */
fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
