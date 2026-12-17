// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import kotlin.random.Random
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class GcodeDecimalTest {
    @Test fun progressMeasuresUncompressedBytesAndFinishesAtEof() {
        val bytes=("; Sample\n".repeat(70000)+"G90\nM83\nG0 X0 Y0 Z0.2\nG1 X10 E1\n").toByteArray()
        val file=File.createTempFile("progress-",".tmp")
        try {
            fun read(name:String):List<Int> {
                val updates=mutableListOf<Int>()
                val t=readDocument(file,name) { updates+=it }.preview as Trace
                assertEquals(1,t.count)
                assertEquals(100,updates.last())
                assertTrue(updates.size in 3..101)
                assertTrue(updates.zipWithNext().all { (a,b) -> a<b })
                return updates
            }
            file.writeBytes(bytes)
            val plain=read("test.gcode")
            ZipOutputStream(file.outputStream()).use {
                it.putNextEntry(ZipEntry("Metadata/plate_1.gcode"))
                it.write(bytes)
                it.closeEntry()
            }
            assertEquals(plain,read("test.3mf"))
        } finally { file.delete() }
    }

    private fun checkNumber(text:String) {
        val line="G1 X"+text+"Y2"
        val expected=text.toDoubleOrNull() ?: Double.NaN
        assertEquals(text,expected.toBits(),gcodeDecimal(line,4,4+text.length).toBits())
    }

    @Test fun signsDelimitersAndLongNumbers() {
        for(s in listOf("","+",".","-.","+..1","1..2","-0","-0.0","0.","+.42","-1.2500",
            "999999999999999","-.000000000000001","0.1000000000000000000000001",
            "9007199254740993","9".repeat(320))) checkNumber(s)
    }

    @Test fun decimalValuesAgreeWithPlatformRounding() {
        val random=Random(148)
        repeat(12000) {
            val digits=buildString { repeat(random.nextInt(1,20)) { append(random.nextInt(10)) } }
            val i=random.nextInt(digits.length+1)
            val sign=when(random.nextInt(3)) {0 -> "-"; 1 -> "+"; else -> ""}
            checkNumber(sign+digits.take(i)+"."+digits.drop(i))
        }
    }

    @Test fun packedFieldsAndMalformedParametersStayIndependent() {
        val trace=readTrace("""
            G90
            M83
            G0X0Y0Z.2
            G1X+10.25Y-.5E.2F2400
            G1X1..5Y2E+0.2
        """.trimIndent().byteInputStream())
        assertEquals(2,trace.count)
        assertEquals(10.25f,trace.bytes.getFloat(32),0f)
        assertEquals(2f,trace.bytes.getFloat(36),0f)
        assertEquals(.2f,trace.heights.single(),0f)
    }
}
