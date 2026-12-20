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

    @Test fun unsupportedLanguageIsSystem() = assertEquals(AppLanguage.System, AppLanguage.fromTag("sv-SE"))

    @Test fun portugueseIsAlwaysBrazilian() {
        assertEquals(AppLanguage.PortugueseBrazil, AppLanguage.fromTag("pt-BR"))
        assertEquals(AppLanguage.PortugueseBrazil, AppLanguage.fromTag("pt-PT"))
    }

    @Test fun legacyIndonesianCodeMatches() {
        assertEquals(AppLanguage.Indonesian, AppLanguage.fromTag("in"))
        assertEquals(AppLanguage.Indonesian, AppLanguage.fromTag("id-ID"))
    }

    @Test fun simplifiedChineseOnly() {
        assertEquals(AppLanguage.ChineseSimplified, AppLanguage.fromTag("zh"))
        assertEquals(AppLanguage.ChineseSimplified, AppLanguage.fromTag("zh-CN"))
        assertEquals(AppLanguage.ChineseSimplified, AppLanguage.fromTag("zh-Hans-CN"))
        assertEquals(AppLanguage.System, AppLanguage.fromTag("zh-TW"))
        assertEquals(AppLanguage.System, AppLanguage.fromTag("zh-Hant"))
        assertEquals(AppLanguage.System, AppLanguage.fromTag("zh-HK"))
    }

    @Test fun everyListedTagMapsBack() {
        for (language in AppLanguage.entries.filter { it.tag != null }) {
            assertEquals(language, AppLanguage.fromTag(language.tag))
        }
    }

    @Test fun systemHasNoTag() = assertNull(AppLanguage.System.tag)
}
