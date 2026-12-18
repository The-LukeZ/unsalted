package com.thelukez.unsalted.res

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The tag-edit journal, its backups and the Room database must stay out of Auto Backup and device transfer
 * (see the XML comments): they name MediaStore ids and paths of one device.
 */
class BackupRulesTest {
    private val expected = setOf(
        "file:tag-journal", "file:tag-backups",
        "database:unsalted.db", "database:unsalted.db-wal", "database:unsalted.db-shm",
    )

    private fun excludes(file: String, section: String?): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/xml/$file"))
        val root = if (section == null) doc.documentElement else doc.getElementsByTagName(section).item(0) as Element
        val nodes = root.getElementsByTagName("exclude")
        return (0 until nodes.length).map { (nodes.item(it) as Element).let { e -> "${e.getAttribute("domain")}:${e.getAttribute("path")}" } }.toSet()
    }

    @Test fun cloudBackupExcludesJournalAndBackups() = assertEquals(expected, excludes("data_extraction_rules.xml", "cloud-backup"))

    @Test fun deviceTransferExcludesJournalAndBackups() = assertEquals(expected, excludes("data_extraction_rules.xml", "device-transfer"))

    @Test fun legacyFullBackupExcludesJournalAndBackups() = assertEquals(expected, excludes("backup_rules.xml", null))

    @Test fun bothFilesExcludeTheSamePaths() =
        assertEquals(excludes("backup_rules.xml", null), excludes("data_extraction_rules.xml", "cloud-backup"))
}
