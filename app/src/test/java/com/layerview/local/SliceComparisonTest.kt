// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import java.util.Locale
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class SliceComparisonTest {
    private val sample=File("src/test/resources/two-plates.gcode.3mf")
    private fun plate(i:Int)=readDocument(sample,sample.name,i,sliceOnly=true).preview as Trace

    @Test fun matchByZAndKeepFirstOccurrence() {
        val index=HeightIndex(listOf(.4f,.2f,.4f,.6f))
        assertEquals(listOf(.2f,.4f,.6f),index.values)
        assertNull(index.layer(.1f,false))
        assertNull(index.layer(.1f,true))
        assertEquals(1,index.layer(.3f,false))
        assertEquals(0,index.layer(.31f,false))
        assertEquals(1,index.layer(.31f,true))
        assertEquals(0,index.layer(.4f,true))
        assertEquals(0,index.layer(.5f,false))
        assertNull(index.layer(.7f,false))
        assertEquals(3,index.layer(.7f,true))
        assertNull(index.layer(Float.NaN,true))
    }

    @Test fun durationFormats() {
        assertEquals(93784.5,parseSliceSeconds("1d 2h 3m 4.5s")!!,0.0)
        assertEquals(90100.0,parseSliceSeconds("25:01:40")!!,0.0)
        assertEquals(210.0,parseSliceSeconds("3m30s")!!,0.0)
        listOf(null,"","1:60:00","unknown","? 2m","-3s","4 mins").forEach {assertNull(parseSliceSeconds(it))}
    }

    @Test fun signedValuesAndMissingMetadata() {
        val a=plate(0)
        val b=plate(1)
        val diff=compareSlices(a,b,Locale.US).associateBy { it.label }
        assertEquals("−0:00:30",diff.getValue(R.string.estimate).delta)
        assertEquals("−0.075 m",diff.getValue(R.string.length).delta)
        assertEquals("−1",diff.getValue(R.string.comparison_layers).delta)
        assertNull(diff.getValue(R.string.path_time).delta)
        assertTrue(diff.getValue(R.string.slicer).changed)
        val swapped=compareSlices(b,a,Locale.GERMANY).associateBy { it.label }
        assertEquals("+0,075 m",swapped.getValue(R.string.length).delta)
        assertEquals("+0:00:30",swapped.getValue(R.string.estimate).delta)
        assertTrue(compareSlices(a,a,Locale.US).none { it.changed || it.delta!=null })
    }

    @Test fun sharedBoundsAndFinishedShorterPlate() {
        val a=plate(0)
        val b=plate(1)
        val scale=ComparisonScale(a,b)
        assertEquals(listOf(.2f,.4f,.6f),scale.heights)
        assertEquals(1,scale.right.layer(scale.heights.last(),true))
        assertNull(scale.right.layer(scale.heights.last(),false))
        for(i in 0..2) {
            assertEquals(minOf(a.bounds.low[i],b.bounds.low[i]),scale.bounds.low[i],0f)
            assertEquals(maxOf(a.bounds.high[i],b.bounds.high[i]),scale.bounds.high[i],0f)
        }
    }

    @Test fun rejectModelsAndStalePlateNumbers() {
        for(name in listOf("unsliced-model.3mf","twisted-vase.stl")) {
            val e=assertThrows(PreviewException::class.java) {
                readDocument(File("src/test/resources",name),name,sliceOnly=true)
            }
            assertEquals(R.string.compare_format,e.reason)
        }
        assertEquals(R.string.err_changed,assertThrows(PreviewException::class.java) {plate(2)}.reason)
        assertTrue(readDocument(File("src/test/resources/unsliced-model.3mf"),"model.3mf").preview is Mesh)
    }

    private fun checkCursors(trace:Trace) {
        for(i in trace.heights.indices) {
            for(p in listOf(0.0,.5,.9999999999999999)) {
                val c=layerCursor(trace,i,p)!!
                assertEquals(i,c.layer)
                assertTrue(c.paths in trace.layerStart(i)..trace.ends[i])
                assertTrue(c.hops in trace.travelStart(i)..trace.travelEnds[i])
            }
            assertNull(layerCursor(trace,i,1.0))
        }
    }

    @Test fun benchyPlayback() {
        checkCursors(File("src/main/assets/3dbenchy-preview.gcode").inputStream().use(::readTrace))
    }

    @Test fun largeSlicePlayback() {
        val dir=System.getenv("LAYERTRACE_SAMPLES").orEmpty()
        assumeTrue(dir.isNotBlank())
        val t=File(dir).listFiles()!!.first { "Top_plate" in it.name }.inputStream().use(::readTrace)
        val scale=ComparisonScale(t,plate(1))
        assertEquals(661,t.heights.size)
        assertEquals(260,scale.msPerHeight)
        checkCursors(t)
    }
}
