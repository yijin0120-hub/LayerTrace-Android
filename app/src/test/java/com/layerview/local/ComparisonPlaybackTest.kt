// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.*
import org.junit.Test

class ComparisonPlaybackTest {
    private fun slice(vararg heights:Float):Trace {
        val text=buildString {
            append("M83\nG0 X0 Y0\n")
            heights.forEachIndexed { index,z -> append("G0 Z$z\nG1 X${index+1} E1\n") }
        }
        return readTrace(text.byteInputStream())
    }

    private val fine=slice(.2f,.3f,.4f,.6f)
    private val coarse=slice(.2f,.4f,.6f)
    private val scale=ComparisonScale(fine,coarse)
    private val last=scale.heights.lastIndex

    @Test fun replacingPlatePreservesNearestPhysicalHeight() {
        val replacement=ComparisonScale(coarse,slice(.2f,.6f))
        assertEquals(0,replacement.closest(Float.NaN))
        assertEquals(0,replacement.closest(.1f))
        assertEquals(0,replacement.closest(.3f))
        assertEquals(1,replacement.closest(.31f))
        assertEquals(1,replacement.closest(scale.heights[2]))
        assertEquals(2,replacement.closest(10f))
    }

    @Test fun playIncludesSelectedHeightAndRewindOnlyAtEnd() {
        val p=ComparisonPlayback(1)
        p.toggle(last)
        assertTrue(p.playing)
        assertEquals(1,p.index)
        assertFalse(p.hold(scale.right,scale,0,true))
        p.advance(450.0,1f,scale,1,false)
        assertEquals(.25,p.progress,1e-9)
        p.toggle(last)
        p.advance(1200.0,2f,scale,1,false)
        assertEquals(.25,p.progress,1e-9)
        p.toggle(last)
        p.advance(450.0,2f,scale,1,false)
        assertEquals(.75,p.progress,1e-9)
        p.seek(last)
        assertFalse(p.playing)
        p.toggle(last)
        assertEquals(0,p.index)
        assertEquals(0.0,p.progress,0.0)
    }

    @Test fun slowRendererNeverSkipsASharedHeight() {
        val p=ComparisonPlayback(0)
        p.toggle(last)
        for(i in 0..last) {
            assertEquals(i,p.index)
            p.advance(9000.0,5f,scale,i-1,true)
            p.advance(9000.0,5f,scale,i,true)
            assertEquals(0.0,p.progress,0.0)
            p.advance(9000.0,5f,scale,i,false)
            assertEquals(1.0,p.progress,0.0)
            p.advance(9000.0,5f,scale,i,false)
            assertEquals(i,p.index)
            p.advance(16.0,5f,scale,i,true)
        }
        assertFalse(p.playing)
        assertEquals(last,p.index)
    }

    @Test fun repeatedMatchesHoldOnlyDuringContinuousPlayback() {
        val p=ComparisonPlayback(0)
        p.toggle(last)
        p.advance(1800.0,1f,scale,0,false)
        p.advance(16.0,1f,scale,0,true)
        assertEquals(1,p.index)
        assertTrue(p.hold(scale.right,scale,0,true))
        assertTrue(p.hold(scale.right,scale,0,false))
        assertFalse(p.hold(scale.left,scale,1,true))
        p.advance(900.0,1f,scale,1,false)
        val saver=ComparisonPlayback.saver
        val data=with(saver) { with(SaverScope { true }) { save(p) } }
        val restored=requireNotNull(saver.restore(requireNotNull(data)))
        assertFalse(restored.playing)
        assertEquals(1,restored.index)
        assertEquals(.5,restored.progress,0.0)
        val swapped=ComparisonScale(coarse,fine)
        assertTrue(restored.hold(swapped.left,swapped,0,true))
        restored.seek(1)
        restored.toggle(last)
        assertFalse(restored.hold(swapped.left,swapped,0,true))
    }

    @Test fun oneLayerReplaysAndFinishesWithoutAnExtraStep() {
        val only=slice(.2f)
        val pair=ComparisonScale(only,only)
        val p=ComparisonPlayback(0)
        p.toggle(0)
        p.advance(1800.0,1f,pair,0,false)
        p.advance(16.0,1f,pair,0,true)
        assertFalse(p.playing)
        assertEquals(0,p.index)
        assertEquals(1.0,p.progress,0.0)
    }
}
