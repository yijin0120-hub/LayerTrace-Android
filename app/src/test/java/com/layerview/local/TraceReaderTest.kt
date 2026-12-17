// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Test

class TraceReaderTest {
    private fun parse(code:String)=readTrace(code.trimIndent().byteInputStream())

    @Test fun packedAndPaddedCommandsProduceTheSameSegments() {
        val compact=parse("""
            G90
            M83
            G0X0Y0Z.2
            ;TYPE:Outer wall
            G1X10E1F600
            G0X20
            G1Y5E.5
        """)
        val padded=parse("""
            g90
            m83
              G00 X0 Y0 Z0.2
              ;TYPE:Outer wall
            G10 X200 Y300 E30
            g01 x10 e1 f600 ; Y500
            G000 X20 * Y30
            G01 Y5 E+0.5 ( X400 )
        """)
        assertEquals(2,compact.count)
        assertEquals(1,compact.travelCount)
        assertEquals(2,padded.pathCounts[0])
        assertEquals(compact.bytes,padded.bytes)
        assertEquals(compact.travel,padded.travel)
        assertEquals(compact.heights,padded.heights)
        assertEquals(compact.timeline.length,padded.timeline.length,0.0)
        assertEquals(1.5,padded.usage[0].seconds,1e-9)
    }

    @Test fun stateSurvivesModeSwitchesResetsAndPlateaus() {
        val t=parse("""
            G21
            G90
            M82
            G0 X2 Y1 Z0.2
            G1 X4 E1
            G92 E0
            G91
            G1 X1 E-0.4
            G1 X1 E0.4
            G1 Z0.2
            ;LAYER_CHANGE
            G1 Y2 E0.25
            G90
            G92 E0
            G1 X1 E1.25
        """)
        assertEquals(listOf(.2f,.4f),t.heights)
        assertEquals(listOf(1,3),t.ends)
        assertEquals(2,t.travelCount)
        assertEquals(2.5,t.usage[5].filament,1e-9)
        assertEquals(6f,t.bounds.high[0],0f)
        assertEquals(3f,t.bounds.high[1],0f)
        assertTrue(t.timeline.animationLength>t.timeline.length)
    }

    @Test fun extentRejectsNonFiniteValuesAndKeepsLimitInclusive() {
        val e=Extent()
        e.add(-100000f,100000f,0f)
        for(value in listOf(Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY,100001f,-100001f)) {
            assertEquals(R.string.err_coordinate,assertThrows(PreviewException::class.java) {
                e.add(0f,value,0f)
            }.reason)
        }
        assertEquals(-100000f,e.low[0],0f)
    }

    @Test fun cancelledReadDoesNotPublishAPreviewAndCanBeRetried() {
        val file=File("src/main/assets/3dbenchy-preview.gcode")
        val read=SliceReadProgress(file.name)
        assertThrows(CancellationException::class.java) {
            readDocument(file,file.name) {
                read.update(it)
                if(it>=10) read.cancel()
            }
        }
        assertTrue(read.percent in 10..99)
        val retry=SliceReadProgress(file.name)
        val doc=readDocument(file,file.name,progress=retry::update)
        assertEquals(172,(doc.preview as Trace).heights.size)
        assertEquals(100,retry.percent)
        retry.cancel()
        retry.update(100)
    }
}
