// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException

class GitHubPrintTest {
    @Test fun bothLinkFormatsUseOneHttpsOrigin() {
        val file="A%20B+C%23d.3MF"
        val url="https://raw.githubusercontent.com/user/parts/main/测试/$file"
        for(s in listOf(url,"https://github.com/user/parts/blob/main/测试/$file?raw=true",
            "https://github.com/user/parts/raw/main/测试/$file")) {
            val link=requireNotNull(GitHubPrint.parse(s))
            assertEquals("A B+C#d.3MF",link.name)
            assertEquals("user/parts",link.project)
            assertEquals("https://raw.githubusercontent.com/user/parts/main/%E6%B5%8B%E8%AF%95/$file",link.endpoint)
            assertEquals(link.endpoint,GitHubPrint.parse(link.source)?.endpoint)
        }
    }

    @Test fun rejectCredentialsNonFilePagesAndAmbiguousPaths() {
        val path="user/repo/blob/main/t.stl"
        for(input in listOf("http://github.com/$path","https://github.com.example.org/$path",
                "https://token@github.com/$path","https://github.com:8080/$path","file:///t.stl",
                "https://github.com/$path?token=secret","https://github.com/$path#anchor",
                "https://github.com/user/repo/tree/main/t.stl","https://raw.githubusercontent.com/user/repo/t.stl",
                "https://github.com/user/repo/blob/main/%2e%2e/t.stl","https://github.com/$path%2Fabc.stl",
                "https://github.com/$path%0a.stl","https://github.com/$path.exe","https://github.com/$path%")) {
            assertNull(input,GitHubPrint.parse(input))
        }
    }

    @Test fun featuredEntriesArePinnedAndHaveLocalArt() {
        assertEquals(5,featuredModels.size)
        assertEquals(featuredModels.size,featuredModels.distinctBy { it.hash }.size)
        for(model in featuredModels) {
            assertTrue(model.source.startsWith("https://science.nasa.gov/3d-resources/"))
            assertEquals("nasa/NASA-3D-Resources",model.link.project)
            assertTrue(model.api.startsWith("https://api.github.com/repos/nasa/NASA-3D-Resources/git/blobs/"))
            assertTrue(model.api.substringAfterLast('/').matches(Regex("[a-f0-9]{40}")))
            assertTrue(model.bytes in 1..MAX_FILE.toLong())
            assertTrue(model.hash.matches(Regex("[a-f0-9]{64}")))
            assertTrue(model.link.path.split('/')[2].matches(Regex("[a-f0-9]{40}")))
            assertEquals(model.link.endpoint,GitHubPrint.parse(model.link.source)?.endpoint)
        }
    }

    @Test fun boundBothDeclaredAndStreamedSizesAndRejectShortReads() {
        for(length in listOf(8L,-1L)) {
            val bytes=ByteArray(8) { it.toByte() }
            val output=ByteArrayOutputStream()
            copyDownload(bytes.inputStream(),output,length,8,SliceReadProgress("ok",true))
            assertArrayEquals(bytes,output.toByteArray())
        }
        for((length,n) in listOf(9L to 1,8L to 7,5L to 8,-1L to 9,-1L to 0)) {
            val output=ByteArrayOutputStream()
            assertThrows(PreviewException::class.java) {
                copyDownload(ByteArray(n).inputStream(),output,length,8,SliceReadProgress("test",true))
            }
            assertTrue(output.size()<=8)
        }
    }

    @Test fun cancellationStopsTheNextChunkBeforePublication() {
        val read=SliceReadProgress("stop",true)
        val out=object:ByteArrayOutputStream() {
            override fun write(b:ByteArray,off:Int,len:Int) {
                super.write(b,off,len)
                read.cancel()
            }
        }
        assertThrows(CancellationException::class.java) {
            copyDownload(ByteArray(100000).inputStream(),out,-1,100000,read)
        }
        assertTrue(out.size() in 1..99999)
    }

    @Test fun cancellingDuringAReadDoesNotWriteTheReturnedChunk() {
        var closed=0
        val progress=SliceReadProgress("waiting.stl",true)
        progress.attachRequest { closed++ }
        val input=object:ByteArrayInputStream(ByteArray(16)) {
            override fun read(b:ByteArray,off:Int,len:Int):Int {
                progress.cancel()
                return super.read(b,off,len)
            }
        }
        val output=ByteArrayOutputStream()
        assertThrows(CancellationException::class.java) { copyDownload(input,output,16,16,progress) }
        progress.cancel()
        assertEquals(0,output.size())
        assertEquals(1,closed)
        assertFalse(progress.detachRequest())
        assertThrows(CancellationException::class.java) { progress.attachRequest { closed++ } }
    }

    @Test fun completedRequestsReleaseOnlyTheirOwnConnection() {
        val progress=SliceReadProgress("complete.stl",true)
        progress.attachRequest { fail("completed request was disconnected twice") }
        progress.update(100)
        assertTrue(progress.detachRequest())
        progress.cancel()
        assertFalse(progress.cancelled)
    }

    @Test fun streamedHashMatchesLocalFilesWithAndWithoutContentLength() {
        val file=File("src/test/resources/twisted-vase.stl")
        val expected=identify(file,file.name)
        assertTrue(file.length()>65536)
        for(size in listOf(-1L,file.length())) {
            val progress=SliceReadProgress(file.name,true)
            val actual=file.inputStream().use { input ->
                copyDownload(input,ByteArrayOutputStream(),size,MAX_FILE,progress)
            }
            assertEquals(expected,actual)
            assertEquals(size<0,progress.unknownSize)
            assertEquals(if(size<0) 0 else 99,progress.percent)
        }
    }

    @Test fun aLocalWriteFailureIsNotAConnectionProblem() {
        val output=object:ByteArrayOutputStream() {
            override fun write(b:ByteArray,off:Int,len:Int) { throw IOException("disk full") }
        }
        val error=assertThrows(PreviewException::class.java) {
            copyDownload(ByteArray(1).inputStream(),output,1,1,SliceReadProgress("full",true))
        }
        assertEquals(R.string.err_storage,error.reason)
    }
}
