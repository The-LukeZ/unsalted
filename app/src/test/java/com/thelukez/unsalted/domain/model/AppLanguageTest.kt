package com.thelukez.unsalted.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLanguageTest {
    @Test fun nullAndBlankAreSystem() {
        assertEquals(AppLanguage.System, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.System, AppLanguage.fromTag(""))
    }

    @Test fun exactTagMatches() = assertEquals(AppLanguage.German, AppLanguage.fromTag("de"))

    @Test fun britishEnglishKeepsRegion() = assertEquals(AppLanguage.EnglishUk, AppLanguage.fromTag("en-GB"))

    @Test fun otherEnglishIsUs() {
        assertEquals(AppLanguage.EnglishUs, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.EnglishUs, AppLanguage.fromTag("en-US"))
    }

    @Test fun regionIsIgnored() = assertEquals(AppLanguage.German, AppLanguage.fromTag("de-AT"))

    @Test fun unsupportedLanguageIsSystem() = assertEquals(AppLanguage.System, AppLanguage.fromTag("pt-BR"))

    @Test fun systemHasNoTag() = assertNull(AppLanguage.System.tag)
}
