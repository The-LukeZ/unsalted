package com.thelukez.unsalted.domain.tags

enum class NumberError { NotANumber, OutOfRange }

/** Blank is fine. Track and Disc must be 1 to 999, Year 1 to 9999; other fields have no number rule. */
fun validateNumber(field: TagField, text: String): NumberError? {
    val max = when (field) {
        TagField.Track, TagField.Disc -> 999
        TagField.Year -> 9999
        else -> return null
    }
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    if (!trimmed.all { it in '0'..'9' }) return NumberError.NotANumber
    val value = trimmed.toLongOrNull() ?: return NumberError.OutOfRange
    return if (value in 1..max) null else NumberError.OutOfRange
}

enum class FileNameError { Blank, InvalidCharacter, Reserved, TooLong, Exists }

const val FILE_BASE_NAME_MAX_CHARS = 200
const val FILE_NAME_MAX_BYTES = 255

/**
 * Checks a new file base name (without extension). The caller passes the trimmed name and the names
 * (with extension) of the other files in the folder, not the song's own current name.
 */
fun validateFileBaseName(name: String, otherNamesInFolder: Collection<String>, extension: String): FileNameError? {
    if (name.isBlank()) return FileNameError.Blank
    if (name.any { it == '/' || it < ' ' }) return FileNameError.InvalidCharacter
    if (name == "." || name == "..") return FileNameError.Reserved
    val fullName = "$name.$extension"
    if (name.length > FILE_BASE_NAME_MAX_CHARS || fullName.toByteArray(Charsets.UTF_8).size > FILE_NAME_MAX_BYTES) {
        return FileNameError.TooLong
    }
    if (otherNamesInFolder.any { it.equals(fullName, ignoreCase = true) }) return FileNameError.Exists
    return null
}
