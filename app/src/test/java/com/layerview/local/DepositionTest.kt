// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.Assume.assumeTrue

class DepositionTest {
    private fun trace()=readTrace("""
        M83
        ;nozzle_diameter = 0.4
        ;first_layer_line_width = 150%
        ;line_width = 0.45
        ;outer_wall_line_width = 0.42
        G0 X0 Y0 Z.2
        G1 X10 E1
        G0 Z1.2
        G0 Y8
        G0 Z.2
        G1 X5 E1
        ;LAYER_CHANGE
        G0 Z.5
        ;TYPE:Outer wall
        G1 X15 E1
        G0 Z5
    """.trimIndent().byteInputStream())

    @Test fun verticalHopsMoveTheTipWithoutDepositingPlastic() {
        val t=trace()
        val timeline=t.timeline
        assertEquals(27.0,timeline.length,1e-8)
        assertEquals(27.575,timeline.animationLength,1e-6)
        val up=timeline.animationCursor(t,10.125)
        assertEquals(1,up.paths)
        assertTrue(up.lifting)
        assertEquals(.7,up.z,1e-6)
        assertEquals(10.0,up.x,1e-6)
        assertEquals(6,up.role)
        val move=timeline.animationCursor(t,11.25)
        assertFalse(move.lifting)
        assertEquals(6,move.role)
        assertEquals(4.0,move.y,1e-6)
        val down=timeline.animationCursor(t,12.375)
        assertTrue(down.lifting)
        assertEquals(.7,down.z,1e-6)
        assertEquals(1,down.paths)
        assertEquals(1,timeline.animationCursor(t,16.5).paths)
        assertEquals(1,timeline.animationCursor(t,17.55).layer)
        assertFalse(timeline.animationCursor(t,timeline.animationLength).lifting)
    }

    @Test fun consecutiveLiftsAndExactLayerStart() {
        val t=readTrace("M83\nG0 X0 Y0 Z.2\nG0 Z1.2\nG0 Z.2\nG1 X1 E1".byteInputStream())
        assertEquals(1.5,t.timeline.animationLength,1e-6)
        assertEquals(0,t.timeline.animationCursor(t,.375).paths)
        assertEquals(.7,t.timeline.animationCursor(t,.375).z,1e-6)
        assertEquals(.5,t.timeline.animationCursor(t,1.0).x,1e-6)
        val b=trace()
        val p=PathPlayer(b,animation=true)
        p.selectLayer(1)
        assertEquals(1,p.layer)
        assertTrue(p.cursor!!.lifting)
        assertEquals(2,p.cursor!!.paths)
    }

    @Test fun animationAndPathsHaveIndependentPlayback() {
        val t=trace()
        val paths=PathPlayer(t)
        val model=PathPlayer(t,animation=true)
        assertEquals(0,model.cursor!!.paths)
        assertNull(paths.cursor)
        paths.seek(.75f)
        paths.speed=5f
        model.speed=.5f
        model.seek(.25f)
        assertEquals(.75,paths.progress,.00001)
        assertEquals(5f,paths.speed,0f)
        model.seek(1f)
        assertTrue(model.finished)
        assertNull(model.cursor)
        model.playPause()
        assertEquals(0.0,model.progress,0.0)
        assertEquals(160000.0,PlaybackRange(t,null,true).durationMs,0.0)
    }

    @Test fun layerHeightAndLineWidthFollowSlicerMetadata() {
        val profile=BeadProfile(trace())
        assertArrayEquals(floatArrayOf(.2f,.6f,.6f,.3f,.42f,.45f),profile.sizes,.0001f)
        assertArrayEquals(intArrayOf(2,3),profile.ends)
        assertEquals(0.0,profile.floor,.0001)
    }

    private fun checkFile(file:File) {
        val t=file.inputStream().use(::readTrace)
        val profile=BeadProfile(t)
        var previous=0
        for (i in 0..2000) {
            val tip=t.timeline.animationCursor(t,t.timeline.animationLength*i/2000)
            assertTrue(tip.paths>=previous)
            assertTrue(tip.paths in t.layerStart(tip.layer)..t.ends[tip.layer])
            assertTrue(tip.x.isFinite() && tip.y.isFinite() && tip.z.isFinite())
            previous=tip.paths
        }
        for (layer in t.heights.indices) {
            val start=t.timeline.animationStart(t,layer)
            val tip=t.timeline.animationCursor(t,start)
            assertEquals("Layer $layer",layer,tip.layer)
            assertEquals(t.layerStart(layer),tip.paths)
        }
        for (angle in listOf(4f,32f,89f)) {
            val params=PrintCamera(1080,640,-24f,angle,1f,0f,0f).parameters(t,profile.floor)
            assertTrue(params.all { it.isFinite() })
            assertTrue(params[3]>0 && params[13]>0)
        }
    }

    @Test fun demoPlaybackBoundaries()=checkFile(File("src/main/assets/3dbenchy-preview.gcode"))

    @Test fun largeSlicePlaybackBoundaries() {
        val dir=System.getenv("LAYERTRACE_SAMPLES").orEmpty()
        assumeTrue(dir.isNotBlank())
        checkFile(File(dir).listFiles()!!.first { "Top_plate" in it.name })
    }
}
