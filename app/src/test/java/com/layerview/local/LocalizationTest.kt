// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocalizationTest {
    private val res = File("src/main/res")
    private val placeholders = Regex("""%\d+[$][a-zA-Z]""")
    private fun parse(file: File) =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)

    private fun resources(folder: String): Map<String, List<String>> {
        val result = mutableMapOf<String,List<String>>()
        val elements = parse(File(res, "$folder/strings.xml")).documentElement.childNodes
        for (i in 0 until elements.length) {
            val el = elements.item(i) as? Element ?: continue
            val key = el.tagName + "/" + el.getAttribute("name")
            val items = el.getElementsByTagName("item")
            val texts = if (el.tagName == "plurals") {
                val forms = (0 until items.length).map { items.item(it) as Element }
                assertTrue("$folder: $key has no other form", forms.any { it.getAttribute("quantity")=="other" })
                forms.map { it.textContent }
            } else listOf(el.textContent)
            assertTrue("$folder: $key has an empty translation", texts.all { it.isNotBlank() })
            val formats = texts.map { text -> placeholders.findAll(text).map { it.value }.sorted().toList() }
            assertEquals("$folder: $key has inconsistent arguments",1,formats.distinct().size)
            assertNull("$folder: duplicate $key",result.put(key,formats.first()))
        }
        return result
    }

    @Test fun translationsMatchEnglish() {
        val english = resources("values")
        val tags = parse(File(res,"xml/locales_config.xml")).getElementsByTagName("locale")
        val languages = (0 until tags.length).map { (tags.item(it) as Element).getAttribute("android:name") }
        assertTrue(languages.containsAll(listOf("en","zh-Hans","zh-Hant")))
        for (tag in languages.filterNot { it=="en" }) {
            val dir = "values-b+" + tag.replace('-', '+')
            assertEquals("Missing key or incompatible format in $tag",english,resources(dir))
        }
    }

    @Test fun contactLinksUseTheLocalizedAuthorSectionWithoutTrackingParameters() {
        for((folder,prefix) in listOf("values" to "/en","values-b+zh+Hans" to "","values-b+zh+Hant" to "/zh-tw")) {
            val nodes=parse(File(res,"$folder/strings.xml")).getElementsByTagName("string")
            val contact=(0 until nodes.length).map { nodes.item(it) as Element }
                .single { it.getAttribute("name")=="author_page" }
            assertEquals("https://fujiezi.com$prefix/about#contact",contact.textContent)
        }
    }

    @Test fun importErrorsHaveStableIds() {
        val empty = assertThrows(PreviewException::class.java) { readTrace("G0 X2".byteInputStream()) }
        assertEquals(R.string.err_empty,empty.reason)
        val unsupported = assertThrows(PreviewException::class.java) {
            readDocument(File("src/test/resources/classified-paths.gcode"),"example.abc")
        }
        assertEquals(R.string.err_format,unsupported.reason)
    }
}
