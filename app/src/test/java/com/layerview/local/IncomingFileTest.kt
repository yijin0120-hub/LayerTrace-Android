// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

class IncomingFileTest {
    @Test fun nameTakesPriorityOverMime() {
        for(ext in listOf("STL","Gcode","GCO","3mF")) {
            val name="件.1.$ext"
            assertEquals(name,printFileName(name,"42","application/octet-stream"))
            assertEquals(name,printFileName(name,"other.gco","model/stl"))
            assertEquals(name,printFileName(null,"primary:Download/$name",null))
        }
    }

    @Test fun missingExtensionRequiresSpecificType() {
        for((type,ext) in printTypes) {
            assertEquals("零件.$ext",printFileName("零件","12",type))
        }
        assertEquals("LayerTrace.stl",printFileName(null,null,"MODEL/STL"))
        assertEquals("part.gcode",printFileName("part","12","text/x-gcode; charset=utf-8"))
        assertEquals(R.string.err_name,assertThrows(PreviewException::class.java) {
            printFileName(null,null,"application/octet-stream")
        }.reason)
    }

    @Test fun genericFileManagersCanHideAnExtensionButCannotChangeAnExplicitOne() {
        assertEquals("case.v2.3MF",printFileName("case","primary:Download/case.v2.3MF","application/zip"))
        assertEquals("part.gcode",printFileName("part","folder/part.gcode","text/plain"))
        assertThrows(PreviewException::class.java) { printFileName("part.txt","folder/part.gcode","text/plain") }
        assertThrows(PreviewException::class.java) { printFileName("unknown","43","application/octet-stream") }
    }

    @Test fun unrelatedNamesAreRejectedBeforeReadingContents() {
        for(name in listOf("part.stl.zip","share.pdf","path.gco.txt","part.3mf.exe","part.")) {
            assertEquals(R.string.err_format,assertThrows(PreviewException::class.java) {
                printFileName(name,"x.gco","model/stl")
            }.reason)
        }
        assertThrows(PreviewException::class.java) { printFileName("unknown","482",null) }
    }

    @Test fun displayNamesAreBoundedAndHaveNoPathOrDirectionalControls() {
        assertEquals("box.stl",printFileName("..\\folder/bo\nx\u202e.stl",null,null))
        assertEquals("p.gco",printFileName("  ","folder/p.gco",null))
        val name=printFileName("a".repeat(80000)+".3mf",null,null)
        assertTrue(name.endsWith(".3mf"))
        assertTrue(name.length<=512)
    }

    @Test fun acceptOnlyOneUnambiguousDocument() {
        assertEquals("a",singleDocument("a",null,null,0))
        assertEquals("b",singleDocument(null,"b","b",1))
        assertEquals("c",singleDocument(null,null,"c",1))
        assertEquals("d",singleDocument("d","d","d",1))
        assertNull(singleDocument("a","b",null,0))
        assertNull(singleDocument("a",null,"b",1))
        assertNull(singleDocument(null,"b","b",2))
        assertNull(singleDocument("d",null,null,1))
        assertNull(singleDocument<String>(null,null,null,0))
    }

    @Test fun filtersAgreeWithParserAndDoNotAcceptWebOrTextShares() {
        val manifest=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val groups=manifest.getElementsByTagName("intent-filter")
        val filters=(0 until groups.length).map { groups.item(it) as Element }.groupBy { filter ->
            (filter.getElementsByTagName("action").item(0) as Element).getAttribute("android:name")
        }
        fun Element.values(name:String):Set<String> {
            val data=getElementsByTagName("data")
            return (0 until data.length).map { (data.item(it) as Element)
                .getAttribute("android:$name") }.filter { it.isNotBlank() }.toSet()
        }
        for(action in listOf("VIEW","SEND")) {
            val filter=filters.getValue("android.intent.action.$action").single { it.values("host").isEmpty() }
            assertEquals(printTypes.keys+setOf("application/octet-stream","application/vnd.ms-pki.stl"),filter.values("mimeType"))
            assertEquals(if(action=="VIEW") setOf("content") else emptySet<String>(),filter.values("scheme"))
        }
        val named=filters.getValue("android.intent.action.VIEW").filter { it.values("host").isNotEmpty() }
        assertEquals(setOf(emptySet(),setOf("*/*")),named.map { it.values("mimeType") }.toSet())
        for(filter in named) {
            assertEquals(setOf("content"),filter.values("scheme"))
            val suffixes=filter.values("pathSuffix")
            assertEquals(Import.Any.extensions,suffixes.map { it.removePrefix(".").lowercase() }.toSet())
            assertTrue(suffixes.all { it.startsWith('.') })
            assertEquals(suffixes.map { ".*\\\\"+it }.toSet(),filter.values("pathPattern"))
        }
        assertFalse(filters.containsKey("android.intent.action.SEND_MULTIPLE"))
    }

    @Test fun androidFilesStlMappingNeedsAnActualFileName() {
        val type="application/vnd.ms-pki.stl"
        assertEquals("vase.stl",printFileName("vase.stl","12",type))
        assertThrows(PreviewException::class.java) { printFileName(null,"12",type) }
    }
}
