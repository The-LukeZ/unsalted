package com.thelukez.unsalted.domain.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SortKeyTest {
    @Test fun stripsAccentsAndCase() = assertEquals("angstrom", normalizeKey("  Ångström "))

    @Test fun collapsesWhitespace() = assertEquals("a b", normalizeKey("A \t  B"))

    @Test fun parsesTagNumbers() {
        assertEquals(3, parseTagNumber("3/12"))
        assertEquals(3, parseTagNumber("03"))
        assertEquals(7, parseTagNumber(" 7 "))
        assertNull(parseTagNumber("0"))
        assertNull(parseTagNumber("A1"))
        assertNull(parseTagNumber(""))
        assertNull(parseTagNumber(null))
    }
}
