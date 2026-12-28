package com.unshoo.pixelmusic.architecture

import com.unshoo.pixelmusic.data.preferences.AppLanguage
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class LocaleResourcesTest {
    private val res = sequenceOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private val parser = DocumentBuilderFactory.newInstance().apply {
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder()
    private val argument = Regex("""%(?:\d+\$)?[+0-9.]*[sdf]""")

    private fun resources(directory: String): Map<String, Element> = buildMap {
        File(res, directory).listFiles().orEmpty().filter { it.extension == "xml" }.forEach { file ->
            val children = parser.parse(file).documentElement.childNodes
            for (i in 0 until children.length) {
                val el = children.item(i) as? Element ?: continue
                val name = el.getAttribute("name")
                if (el.tagName !in setOf("string", "plurals", "string-array")) continue
                if (el.getAttribute("translatable") == "false" || file.name == "font_certs.xml") continue
                put(name, el)
            }
        }
    }

    @Test
    fun languagePickerAndAndroidHaveCompleteMatchingResources() {
        val config = parser.parse(File(res, "xml/locales_config.xml")).getElementsByTagName("locale")
        val tags = (0 until config.length).map { (config.item(it) as Element).getAttribute("android:name") }
        assertEquals(AppLanguage.supportedLanguageTags - "", tags.toSet())
        val base = resources("values")
        for (tag in tags - "en") {
            val localized = resources("values-" + tag.replace("-", "-r"))
            val missing = base.keys - localized.keys
            assertTrue("$tag missing $missing", missing.isEmpty())
            for ((key, source) in base) {
                val target = localized.getValue(key)
                assertEquals("$tag $key", source.tagName, target.tagName)
                if (source.tagName == "string") {
                    fun args(el: Element) = argument.findAll(el.textContent).map { it.value }.sorted().toList()
                    assertEquals("$tag $key", args(source), args(target))
                }
            }
        }
    }
}
