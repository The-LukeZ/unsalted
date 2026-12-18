package com.thelukez.unsalted.domain.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryTest {
    @Test fun wordsAreNormalized() = assertEquals(listOf("beyonce", "halo"), searchWords("  Beyoncé   HALO "))

    @Test fun blankQueryHasNoWords() = assertEquals(emptyList<String>(), searchWords("   "))

    @Test fun wordsMayMatchDifferentFields() =
        assertTrue(matchesAllWords("bohemian rhapsody queen a night at the opera", listOf("queen", "bohemian")))

    @Test fun everyWordMustMatch() =
        assertFalse(matchesAllWords("bohemian rhapsody queen", listOf("queen", "zeppelin")))

    @Test fun wordsMatchInsideOtherWords() = assertTrue(matchesAllWords("heartbeat", listOf("beat")))

    @Test fun rankPrefixBeforeWordBeforeInside() {
        assertEquals(0, matchRank("beat it", "beat"))
        assertEquals(1, matchRank("the beatles", "beat"))
        assertEquals(2, matchRank("heartbeat", "beat"))
    }

    @Test fun rankUsesTheWholeQuery() {
        assertEquals(0, matchRank("the beatles", "the bea"))
        assertEquals(2, matchRank("the beatles", "bea the"))
    }

    @Test fun sortedByRankRanksEachItemOnce() {
        var calls = 0
        val items = listOf("b2", "a1", "c0", "a0", "b1")
        val sorted = items.sortedByRank({ calls++; it.last().digitToInt() }, compareBy { it })
        assertEquals(listOf("a0", "c0", "a1", "b1", "b2"), sorted)
        assertEquals(items.size, calls)
    }
}
