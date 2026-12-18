package com.thelukez.unsalted.domain.sort

import org.junit.Assert.assertEquals
import org.junit.Test

class AlphabetIndexTest {
    @Test fun lettersAndHash() {
        assertEquals('B', sectionLetter("beatles"))
        assertEquals('#', sectionLetter("2pac"))
        assertEquals('#', sectionLetter(""))
    }

    @Test fun firstIndexPerLetter() =
        assertEquals(
            listOf('#' to 0, 'A' to 1, 'B' to 3),
            alphabetSections(listOf("1999", "abba", "air", "blur", "")),
        )

    @Test fun descendingListKeepsListOrder() =
        assertEquals(listOf('Z' to 0, 'A' to 1), alphabetSections(listOf("zz top", "abba")))
}
