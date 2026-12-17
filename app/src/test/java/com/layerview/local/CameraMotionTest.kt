// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI

class CameraMotionTest {
    @Test fun offCenterPinchTracksBothFingersOnAPannedCanvas() {
        val size=IntSize(800,400)
        val anchor=Offset(600f,80f).cameraAnchor(size.width,size.height)
        val model=ModelPose()
        val paths=PathPose(false)
        model.transform(.10f,-.05f,1f,true)
        paths.transform(80f,-20f,1f,true,size)
        model.transform(.05f,.10f,2f,true,anchor)
        paths.transform(40f,40f,2f,true,size,anchor)
        // The same model point now projects to (640,120).
        assertEquals(.30f,model.panX+(.25f-.10f)*model.zoom,.0001f)
        assertEquals(-.20f,model.panY+(-.30f+.05f)*model.zoom,.0001f)
        assertEquals(model.panX,paths.panX,.0001f)
        assertEquals(model.panY,paths.panY,.0001f)
    }

    @Test fun pinchStopsMovingAtClampedScaleButPanningStillWorks() {
        val pose=ModelPose()
        val anchor=Offset(.24f,-.12f)
        pose.transform(0f,0f,25f,true,anchor)
        assertEquals(12f,pose.zoom,0f)
        assertEquals(.24f,pose.panX+.24f*pose.zoom,.0001f)
        val before=pose.panX
        pose.transform(.03f,0f,1.3f,true,anchor)
        assertEquals(before+.03f,pose.panX,.0001f)
    }

    private class Clock:MonotonicFrameClock {
        private val frames=Channel<Long>()
        override suspend fun <R> withFrameNanos(onFrame:(Long)->R)=onFrame(frames.receive())
        suspend fun step(ms:Long) {
            frames.send(ms*1_000_000)
            yield()
        }
    }

    @Test fun orbitUsesShortArcAndReturnsExactPreset() {
        val a=CameraPosition(PI-.1,.35,1f,.1f,-.2f)
        val b=CameraPosition(-PI+.1,.15,2f,0f,0f)
        val mid=a.towards(b,.5f)
        assertEquals(PI,mid.yaw,1e-6)
        assertEquals(.25,mid.pitch,1e-6)
        assertEquals(1.5f,mid.zoom,0f)
        assertEquals(.05f,mid.x,1e-6f)
        assertEquals(-.1f,mid.y,1e-6f)
        assertEquals(a,a.towards(b,0f))
        assertEquals(b,a.towards(b,1f))
    }

    @Test(timeout=5000) fun rapidZoomAccumulatesAndDragInterruptsAtVisibleFrame() {
        val clock=Clock()
        runBlocking(clock) {
            val pose=PathPose(false)
            pose.zoomBy(this,1.3f)
            clock.step(1)
            clock.step(80)
            val halfway=pose.camera
            assertTrue(halfway.zoom>1f && halfway.zoom<1.3f)
            pose.zoomBy(this,1.3f)
            assertEquals(halfway,pose.camera)
            assertEquals(1.69f,pose.zoom,.0001f)
            clock.step(90)
            clock.step(125)
            val visible=pose.camera
            pose.takeOver()
            pose.transform(20f,0f,1f,false,IntSize(300,240))
            yield()
            assertFalse(pose.animating)
            assertEquals(visible.zoom,pose.zoom,0f)
            assertEquals(visible.yaw+.14,pose.yaw,.0001)
        }
    }

    @Test(timeout=5000) fun completedResetRestoresHomeZoomAndClearsMotion() {
        val clock=Clock()
        runBlocking(clock) {
            val pose=ModelPose(homeZoom=1.25f)
            pose.transform(.2f,.15f,2f,true)
            pose.animateControl(this)
            clock.step(1)
            clock.step(130)
            assertTrue(pose.camera.zoom>1.25f && pose.camera.zoom<2.5f)
            clock.step(310)
            assertFalse(pose.animating)
            assertEquals(1.25f,pose.camera.zoom,0f)
            assertEquals(0f,pose.camera.x,0f)
        }
    }
}
