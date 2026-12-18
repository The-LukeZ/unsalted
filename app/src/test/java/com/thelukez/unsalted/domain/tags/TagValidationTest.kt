package com.thelukez.unsalted.domain.tags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagValidationTest {
    private fun name(n: String, others: Collection<String> = emptyList()) =
        validateFileBaseName(n, others, "mp3")

    @Test fun yearOutOfRange() {
        assertEquals(NumberError.OutOfRange, validateNumber(TagField.Year, "10000"))
        assertEquals(NumberError.OutOfRange, validateNumber(TagField.Year, "0"))
        assertNull(validateNumber(TagField.Year, "9999"))
        assertNull(validateNumber(TagField.Year, "1"))
    }

    @Test fun trackAndDiscRange() {
        assertEquals(NumberError.OutOfRange, validateNumber(TagField.Track, "1000"))
        assertNull(validateNumber(TagField.Track, "999"))
        assertEquals(NumberError.OutOfRange, validateNumber(TagField.Disc, "0"))
    }

    @Test fun trackNotANumber() {
        assertEquals(NumberError.NotANumber, validateNumber(TagField.Track, "3/12"))
        assertEquals(NumberError.NotANumber, validateNumber(TagField.Disc, "x"))
        assertEquals(NumberError.NotANumber, validateNumber(TagField.Year, "-5"))
    }

    @Test fun hugeNumberIsOutOfRangeNotCrash() {
        assertEquals(NumberError.OutOfRange, validateNumber(TagField.Year, "99999999999999999999"))
    }

    @Test fun blankNumberIsFine() {
        assertNull(validateNumber(TagField.Track, ""))
        assertNull(validateNumber(TagField.Year, "   "))
    }

    @Test fun textFieldsHaveNoNumberRule() {
        assertNull(validateNumber(TagField.Title, "abc"))
        assertNull(validateNumber(TagField.Genre, "99999"))
    }

    @Test fun validNameIsAccepted() = assertNull(name("My Song"))

    @Test fun blankNameRejected() = assertEquals(FileNameError.Blank, name("   "))

    @Test fun slashIsInvalid() = assertEquals(FileNameError.InvalidCharacter, name("a/b"))

    @Test fun controlCharacterIsInvalid() = assertEquals(FileNameError.InvalidCharacter, name("a\u0001b"))

    @Test fun dotAndDotDotAreReserved() {
        assertEquals(FileNameError.Reserved, name("."))
        assertEquals(FileNameError.Reserved, name(".."))
    }

    @Test fun twoHundredCharsOkTwoHundredOneTooLong() {
        assertNull(name("a".repeat(200)))
        assertEquals(FileNameError.TooLong, name("a".repeat(201)))
    }

    @Test fun over255Utf8BytesWithExtensionTooLong() {
        // 3 bytes per CJK char: 90 chars = 270 bytes, under 200 characters.
        assertEquals(FileNameError.TooLong, name("\u6F22".repeat(90)))
        // 84 chars = 252 bytes + ".mp3" = 256 bytes.
        assertEquals(FileNameError.TooLong, name("\u6F22".repeat(84)))
        // 83 chars = 249 bytes + 4 = 253.
        assertNull(name("\u6F22".repeat(83)))
    }

    @Test fun existingNameIgnoringCaseIsRejected() =
        assertEquals(FileNameError.Exists, name("my song", listOf("Other.mp3", "My Song.MP3")))

    @Test fun otherExtensionDoesNotCollide() =
        assertNull(name("My Song", listOf("My Song.flac")))

    @Test fun ownCurrentNameIsNotInOthers() =
        assertNull(name("Current", listOf("Other.mp3", "Another.mp3")))
}
