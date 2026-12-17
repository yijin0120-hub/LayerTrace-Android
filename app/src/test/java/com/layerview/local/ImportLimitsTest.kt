// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class ImportLimitsTest {
    private fun rejects(reason:Int, block:()->Unit) {
        assertEquals(reason,assertThrows(PreviewException::class.java) { block() }.reason)
    }

    @Test fun fileAndCodeBudgetsMatch() {
        assertEquals(32*1024*1024,MAX_FILE)
        assertEquals(MAX_FILE,MAX_CODE)
        val file=File.createTempFile("large",".stl")
        try {
            RandomAccessFile(file,"rw").use { it.setLength(MAX_FILE+1L) }
            rejects(R.string.err_file) { readDocument(file,file.name) }
        } finally { file.delete() }
        for(name in listOf("part.3mf","part.gcode")) {
            rejects(if(name.endsWith(".3mf")) R.string.err_file else R.string.err_code) {
                copyDownload(byteArrayOf().inputStream(),java.io.ByteArrayOutputStream(),
                    MAX_FILE+1L,MAX_FILE,SliceReadProgress(name,true))
            }
        }
    }

    @Test fun acceptsSixThousandLayersAndRejectsTheNext() {
        val text=buildString {
            append("M83\nG0 X0 Y0\n")
            repeat(6000) { append("G1 X${1+it%2} Z${it+1} E1\n") }
        }
        assertEquals(6000,readTrace(text.byteInputStream()).heights.size)
        rejects(R.string.err_layers) { readTrace((text+"G1 X1 Z6001 E1").byteInputStream()) }
    }

    private fun archive(write:ZipOutputStream.()->Unit):Mesh {
        val file=File.createTempFile("models",".3mf")
        try {
            ZipOutputStream(file.outputStream()).use(write)
            return readDocument(file,file.name).preview as Mesh
        } finally { file.delete() }
    }

    private val model="""<model><object id="1"><vertex x="0" y="0" z="0"/>
        <vertex x="1" y="0" z="0"/><vertex x="0" y="1" z="0"/>
        <triangle v1="0" v2="1" v3="2"/></object><item objectid="1"/></model>"""

    @Test fun modelCountAndTotalAreCheckedBeforeInflating() {
        assertEquals(1_250_000,MAX_FACES)
        assertEquals(100*1024*1024,MAX_MODEL_XML)
        fun parts(count:Int)=archive {
            putNextEntry(ZipEntry("3D/3dmodel.model"))
            write(model.toByteArray())
            for(i in 1 until count) {
                putNextEntry(ZipEntry("3D/$i.model"))
                write("<model/>".toByteArray())
            }
        }
        assertEquals(1,parts(100).faces)
        rejects(R.string.err_models) { parts(101) }
        val block=ByteArray(1024*1024) { 32 }
        fun padded(extra:Int)=archive {
            putNextEntry(ZipEntry("3D/3dmodel.model"))
            repeat(99) { write(block) }
            write(block,0,block.size-model.length+extra)
            write(model.toByteArray())
        }
        assertEquals(1,padded(0).faces)
        rejects(R.string.err_model_xml) { padded(1) }
    }

    @Test fun streamedModelRejectsDeclarationsAcrossReadBoundaries() {
        rejects(R.string.err_external) {
            archive {
                putNextEntry(ZipEntry("3D/3dmodel.model"))
                write((" ".repeat(8190)+"<!DOCTYPE model>"+model).toByteArray())
            }
        }
    }

    @Test fun expandedInstancesCannotBypassTheTriangleBudget() {
        // Degenerate triangles exercise the input limit without allocating
        // a 120 MB GLB. Keep a single real face per instance for verification.
        fun repeated(extra:Boolean)=archive {
            putNextEntry(ZipEntry("3D/3dmodel.model"))
            val triangle="""<triangle v1="0" v2="0" v3="0"/>"""
            val item="""<item objectid="1"/>"""
            val xml=model.replace("</object>",triangle.repeat(1249)+"</object>")
                .replace(item,item.repeat(if(extra) 1001 else 1000))
            write(xml.toByteArray())
        }
        assertEquals(1000,repeated(false).faces)
        rejects(R.string.err_faces) { repeated(true) }
    }

    @Test fun largeLocalAssembly() {
        val file=File(System.getenv("LAYERTRACE_SAMPLES").orEmpty(),"印章.3mf")
        assumeTrue(file.isFile)
        val mesh=readDocument(file,file.name).preview as Mesh
        println("Large 3MF: ${mesh.faces} faces in ${mesh.parts} instances")
        assertTrue(mesh.faces in 250001..MAX_FACES)
    }
}
