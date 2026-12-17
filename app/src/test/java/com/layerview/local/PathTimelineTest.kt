// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.Assume.assumeTrue

class PathTimelineTest {
    private val model = readTrace("""
        M83
        G0 X0 Y0 Z.2
        ;TYPE:Outer wall
        G1 X10 E1
        G0 Y8
        G1 X5 E1
        ;LAYER_CHANGE
        G0 Z.4
        G0 Y4
        G0 X1
        ;TYPE:Internal infill
        G1 Y7 E1
    """.trimIndent().byteInputStream())

    @Test fun travelHasQuarterWeightWithoutReorderingMoves() {
        val timeline=model.timeline
        assertEquals(22.0,timeline.length,1e-9)
        assertEquals(Cursor(0,0,0,0,.5,5.0,0.0,.2f.toDouble()),timeline.locate(model,5.0))
        assertEquals(Cursor(0,1,0,6,.5,10.0,4.0,.2f.toDouble()),timeline.locate(model,11.0))
        assertEquals(Cursor(0,1,1,0,.6,7.0,8.0,.2f.toDouble()),timeline.locate(model,15.0))
        assertEquals(Cursor(1,2,2,6,.5,3.0,4.0,.4f.toDouble()),timeline.locate(model,18.5))
        assertEquals(Cursor(1,2,3,3,1.0,1.0,7.0,.4f.toDouble()),timeline.locate(model,22.0))
    }

    @Test fun exactBoundariesAndRewind() {
        val timeline=model.timeline
        val boundary=timeline.start(model,1)
        assertEquals(17.0,boundary,0.0)
        assertEquals(0,timeline.locate(model,Math.nextDown(boundary)).layer)
        val first=timeline.locate(model,boundary)
        assertEquals(1,first.layer)
        assertEquals(0.0,first.fraction,0.0)
        assertEquals(2,first.paths)
        assertEquals(1,first.hops)
        assertEquals(0,timeline.locate(model,0.0).paths)
        assertEquals(0,timeline.locate(model,0.0).hops)
    }

    @Test fun rangeDoesNotChangeSlicerTimeAndHandlesLostFrames() {
        val all=PlaybackRange(model,null)
        val last=PlaybackRange(model,1)
        assertEquals(17.0,last.seek(0.0),0.0)
        assertEquals(22.0,last.seek(1.0),0.0)
        assertEquals(0.5,last.progress(19.5),1e-9)
        assertEquals(22.0,last.advance(last.start,last.durationMs,5f),0.0)
        assertEquals(11.0,all.advance(0.0,all.durationMs/4,2f),1e-9)
        assertEquals(0.0,all.advance(0.0,-100.0,1f),0.0)
    }

    @Test fun independentScopeVisibilityAndManualLayerSelection() {
        val player=PathPlayer(model)
        assertEquals(1,player.layer)
        assertNull(player.cursor)
        player.playPause()
        assertEquals(0,player.layer)
        player.seek(.5f)
        assertFalse(player.playing)
        assertEquals(6,player.cursor!!.role)
        val paused=player.cursor
        player.playPause()
        player.speed=5f
        player.pause()
        assertEquals(paused,player.cursor)
        player.switchRange()
        assertTrue(player.layerOnly)
        assertTrue(player.single)
        player.seek(.5f)
        val midway=player.cursor
        player.single=false
        assertEquals(midway,player.cursor)
        player.seek(1f)
        assertTrue(player.finished)
        assertEquals(0,player.layer)
        assertNull(player.cursor)
        player.playPause()
        assertEquals(0.0,player.progress,0.0)
        player.selectLayer(1)
        player.playPause()
        assertEquals(1,player.cursor!!.layer)
        assertEquals(0.0,player.cursor!!.fraction,0.0)
        player.switchRange()
        assertFalse(player.playing)
        assertEquals(0,player.layer)
    }

    @Test fun visibleLayerUsesLastFrameOnlyDuringPlayback() {
        val player=PathPlayer(model)
        val first=model.timeline.locate(model,0.0)
        player.selectLayer(1)
        player.playPause()
        player.displayed=first
        assertEquals(0,player.visibleLayer)
        assertEquals(1,player.layer)
        player.pause()
        assertEquals(1,player.visibleLayer)
        player.playPause()
        assertEquals(1,player.visibleLayer)
    }

    @Test fun singleLayerPlaybackUsesTheVisibleFrameWhenRenderingTrailsTheClock() {
        val player=PathPlayer(model)
        player.selectLayer(1)
        player.playPause()
        player.displayed=model.timeline.locate(model,0.0)
        player.switchRange()
        assertTrue(player.layerOnly)
        assertEquals(0,player.layer)
        assertFalse(player.playing)
    }

    @Test fun smallLayerDragsPauseWithoutDiscardingThePosition() {
        for(animation in listOf(true,false)) {
            val player=PathPlayer(model,animation=animation)
            player.seek(.2f)
            player.playPause()
            val before=player.cursor
            player.scrubLayer(player.layer)
            assertFalse(player.playing)
            assertEquals(before,player.cursor)
            player.playPause()
            player.scrub(true)
            assertFalse(player.playing)
            assertTrue(player.scrubbing)
            player.scrubLayer(1)
            player.scrub(false)
            assertEquals(1,player.layer)
            assertFalse(player.scrubbing)
            assertFalse(player.playing)
        }
    }

    @Test fun firstMoveCanBeTravelAndSingleLayerCanPlay() {
        val t=readTrace("M83\nG0 X0 Y0 Z0.2\nG0 X4\nG1 X8 E1".byteInputStream())
        val p=PathPlayer(t)
        p.playPause()
        assertEquals(6,p.cursor!!.role)
        p.seek(.6f)
        assertEquals(6.0,p.cursor!!.x,1e-5)
        assertEquals(1,p.cursor!!.hops)
        assertEquals(0,p.cursor!!.paths)
    }

    private fun checkLayers(t: Trace) {
        for (index in t.heights.indices) {
            val start=t.timeline.start(t,index)
            val end=t.timeline.end(t,index)
            val first=t.timeline.locate(t,start)
            assertEquals(index,first.layer)
            assertEquals(t.layerStart(index),first.paths)
            assertEquals(t.travelStart(index),first.hops)
            assertEquals(index,t.timeline.locate(t,Math.nextDown(end)).layer)
        }
        println("Playback: ${t.count} paths + ${t.travelCount} travels, ${PlaybackRange(t,null).durationMs/1000} s")
    }

    @Test fun sampleTimeline() {
        checkLayers(File("src/main/assets/3dbenchy-preview.gcode").inputStream().use(::readTrace))
    }

    @Test fun largeFileTimeline() {
        val dir=System.getenv("LAYERTRACE_SAMPLES").orEmpty()
        assumeTrue(dir.isNotBlank())
        checkLayers(File(dir).listFiles()!!.first { "Top_plate" in it.name }.inputStream().use(::readTrace))
    }
}
