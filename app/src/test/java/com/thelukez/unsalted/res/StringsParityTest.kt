package com.thelukez.unsalted.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Every translation keeps the default file's keys, format placeholders and plural forms. */
class StringsParityTest {
    private class Entry(val items: Map<String, String>, val plural: Boolean)

    private fun load(dir: String): Map<String, Entry> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$dir/strings.xml"))
        val out = mutableMapOf<String, Entry>()
        val nodes = doc.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as? Element ?: continue
            if (e.getAttribute("translatable") == "false") continue
            val name = e.getAttribute("name")
            when (e.tagName) {
                "string" -> out[name] = Entry(mapOf("" to e.textContent), plural = false)
                "plurals" -> {
                    val items = e.getElementsByTagName("item")
                    out[name] = Entry((0 until items.length).associate { (items.item(it) as Element).getAttribute("quantity") to items.item(it).textContent }, plural = true)
                }
            }
        }
        return out
    }

    private val placeholder = Regex("%(\\d+\\$)?[ds]")

    private fun placeholders(text: String) = placeholder.findAll(text).map { it.value }.sorted().toList()

    private val default = load("values")

    private fun checkPlaceholders(dir: String, locale: Map<String, Entry>) {
        for ((key, entry) in locale) {
            val reference = default.getValue(key).items.let { it["other"] ?: it.getValue("") }
            for ((quantity, text) in entry.items) {
                assertEquals("$dir $key[$quantity] placeholders", placeholders(reference), placeholders(text))
            }
        }
    }

    private fun checkTranslation(dir: String, pluralForms: Set<String>) {
        val locale = load(dir)
        assertEquals("$dir missing or extra keys", default.keys, locale.keys)
        for ((key, entry) in locale) {
            assertEquals("$dir $key kind", default.getValue(key).plural, entry.plural)
            if (entry.plural) assertEquals("$dir $key plural forms", pluralForms, entry.items.keys)
        }
        checkPlaceholders(dir, locale)
    }

    @Test fun german() = checkTranslation("values-de", setOf("one", "other"))

    @Test fun french() = checkTranslation("values-fr", setOf("one", "many", "other"))

    @Test fun spanish() = checkTranslation("values-es", setOf("one", "many", "other"))

    @Test fun italian() = checkTranslation("values-it", setOf("one", "many", "other"))

    @Test fun portugueseBrazil() = checkTranslation("values-pt-rBR", setOf("one", "many", "other"))

    @Test fun russian() = checkTranslation("values-ru", setOf("one", "few", "many", "other"))

    @Test fun polish() = checkTranslation("values-pl", setOf("one", "few", "many", "other"))

    @Test fun turkish() = checkTranslation("values-tr", setOf("one", "other"))

    @Test fun hindi() = checkTranslation("values-hi", setOf("one", "other"))

    @Test fun indonesian() = checkTranslation("values-in", setOf("other"))

    @Test fun chineseSimplified() = checkTranslation("values-zh-rCN", setOf("other"))

    @Test fun japanese() = checkTranslation("values-ja", setOf("other"))

    @Test fun britishEnglishOnlyOverridesExistingKeys() {
        val locale = load("values-en-rGB")
        assertTrue("values-en-rGB has unknown keys: ${locale.keys - default.keys}", default.keys.containsAll(locale.keys))
        checkPlaceholders("values-en-rGB", locale)
    }
}
