package com.thelukez.unsalted.ui.licenses

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LicenseTextsTest {
    private val texts = LicenseTexts(ApplicationProvider.getApplicationContext<Context>())

    @Test fun lgplAssetIsTheFullLicenseText() {
        val lgpl = texts.lgpl()
        assertTrue(lgpl.length > 20_000)
        assertTrue(lgpl.trimStart().startsWith("GNU LESSER GENERAL PUBLIC LICENSE"))
        assertTrue(lgpl.contains("Version 2.1, February 1999"))
        assertTrue(lgpl.contains("END OF TERMS AND CONDITIONS"))
    }

    @Test fun noticeNamesTheLibraryItsLicenseAndWhereToGetTheSource() {
        val notice = texts.notice()
        assertTrue(notice.contains("JAudioTagger 3.0.1"))
        assertTrue(notice.contains("GNU Lesser General Public License, version 2.1"))
        assertTrue(notice.contains("https://bitbucket.org/ijabz/jaudiotagger"))
        assertTrue(notice.contains("https://github.com/The-LukeZ/unsalted"))
        assertTrue(notice.contains("replace it"))
    }

    @Test fun noticeVersionMatchesTheDeclaredDependency() {
        val catalog = java.io.File("../gradle/libs.versions.toml").readText()
        val declared = Regex("""(?m)^jaudiotagger\s*=\s*"([^"]+)"""").find(catalog)!!.groupValues[1]
        assertTrue(texts.notice().contains("JAudioTagger $declared"))
    }

    @Test fun paragraphsReflowHardWrappedLinesAndDropBlankOnes() {
        val text = "TITLE\n  Version 2\n\n\n first line\n second line\n\n  \nthird\n"
        assertEquals(listOf("TITLE Version 2", "first line second line", "third"), licenseParagraphs(text))
    }

    @Test fun paragraphsOfTheRealLicenseKeepTheTermsSection() {
        val paragraphs = licenseParagraphs(texts.lgpl())
        assertTrue(paragraphs.size > 50)
        assertTrue(paragraphs.any { it.startsWith("0. This License Agreement applies to any software library") })
    }
}
