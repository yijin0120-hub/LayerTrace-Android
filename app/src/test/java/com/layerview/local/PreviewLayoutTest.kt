// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.*
import org.junit.Test

class PreviewLayoutTest {
    @Test fun revisitingAPlateProtectsItsControlsFromEviction() {
        val evicted=mutableListOf<Int>()
        var history=emptyList<Int>()
        for(plate in (0..7).toList()+listOf(0,0,8,9)) {
            history=visitPlate(history,plate) { evicted.add(it) }
        }
        assertEquals(listOf(1,2),evicted)
        assertEquals(listOf(9,8,0,7,6,5,4,3),history)
    }

    @Test fun fullScreenPhoneLandscapeReservesRoomForBothColumns() {
        for (width in listOf(552,640,832,1280)) {
            val panel=focusPanelWidth(width.dp,360.dp)
            assertTrue(panel in 272.dp..388.dp)
            assertTrue(width.dp-panel-10.dp>=270.dp)
        }
        assertEquals(0.dp,focusPanelWidth(400.dp,850.dp))
        assertEquals(0.dp,focusPanelWidth(500.dp,320.dp))
        assertEquals(0.dp,focusPanelWidth(1024.dp,720.dp))
    }

    @Test fun changingPresetResetsPanAndOnlyEnlargesTheDemoOrbit() {
        for (demo in listOf(true,false)) {
            val pose=PathPose(demo)
            pose.shell=true
            for (index in listOf(0,2,3,1)) {
                pose.panX=.4f
                pose.panY=-.2f
                pose.zoom=4f
                pose.changeView(index)
                assertEquals(0f,pose.panX,0f)
                assertEquals(0f,pose.panY,0f)
                assertEquals(if(demo && index==1) 1.22f else 1f,pose.zoom,0f)
                assertTrue(pose.shell)
                assertEquals(index,pose.view)
            }
        }
    }

    @Test fun rotationRestoresDraggedCameraAndShellSelection() {
        val pose=PathPose(true).apply {
            zoom=1.9f
            yaw=-.92
            pitch=.68
            panX=.2f
            panY=-.1f
            shell=true
        }
        val saver=PathPose.saver(true)
        val scope=androidx.compose.runtime.saveable.SaverScope { true }
        val values=with(saver) { with(scope) { save(pose) } }
        val restored=requireNotNull(saver.restore(requireNotNull(values)))
        assertEquals(pose.view,restored.view)
        assertEquals(pose.yaw,restored.yaw,0.0)
        assertEquals(pose.pitch,restored.pitch,0.0)
        assertEquals(pose.zoom,restored.zoom,0f)
        assertEquals(pose.panX,restored.panX,0f)
        assertEquals(pose.panY,restored.panY,0f)
        assertTrue(restored.shell)
    }

    @Test fun animationOpensFirstAndAllThreeViewsAreAvailable() {
        assertEquals(listOf(PreviewMode.Animation,PreviewMode.Finished,PreviewMode.Paths),PreviewMode.entries)
    }

    @Test fun portraitFrameLeavesPlaybackAboveTheDock() {
        for(mode in listOf(PreviewMode.Animation,PreviewMode.Paths)) {
            for (header in listOf(118.dp,132.dp,180.dp)) {
                val frame=previewFrameHeight(680.dp,mode,header,74.dp,true)
                assertTrue(frame>=284.dp)
                assertTrue(frame+header+74.dp+65.dp<=680.dp)
                if(header<=132.dp) assertTrue(frame+header+74.dp+118.dp<=680.dp)
            }
        }
        assertEquals(448.dp,previewFrameHeight(640.dp,PreviewMode.Finished,118.dp,74.dp,false))
    }

    @Test fun landscapePanelUsesWholeColumnsAndPreservesTheCanvas() {
        assertTrue(usePreviewSidebar(558.dp,296.dp))
        assertFalse(usePreviewSidebar(519.dp,296.dp))
        assertFalse(usePreviewSidebar(600.dp,800.dp))
        assertEquals(255.dp,previewSidebarWidth(526.dp))
        assertEquals(292.dp,previewSidebarWidth(600.dp))
        assertEquals(297.33f,previewSidebarWidth(736.dp).value,.01f)
        assertEquals(308.dp,previewSidebarWidth(1280.dp))
    }

    @Test fun shorterScreensKeepWholeRowsAboveNavigation() {
        for (room in 350..600) {
            val height=room.dp+120.dp+74.dp
            val frame=previewFrameHeight(height,PreviewMode.Paths,120.dp,74.dp,true)
            val visible=room.dp-frame
            assertTrue(visible>=66.dp)
            if(room>=402) assertTrue(visible>=118.dp)
            if(room>=433) assertTrue(visible>=149.dp)
        }
    }

    @Test fun shortPhonesKeepTheSeekBarAndMotionTextClearOfNavigation() {
        // A 320 x 640 dp phone leaves about 361 dp with the taller Chinese title.
        for(room in 306..480) {
            val height=room.dp+120.dp+74.dp
            for(mode in listOf(PreviewMode.Animation,PreviewMode.Paths)) {
                val frame=previewFrameHeight(height,mode,120.dp,74.dp,true)
                assertTrue(frame>=240.dp)
                val visible=room.dp-frame
                assertTrue(visible>=66.dp)
                if(room>=358) assertTrue(visible>=118.dp)
                if(mode==PreviewMode.Paths && !inlineMotion(room.dp)) assertTrue(visible>=149.dp)
            }
        }
        assertTrue(inlineMotion(380.dp))
        assertFalse(inlineMotion(440.dp))
    }

    @Test fun scrubHintsStayInsideTheWindowAtBothEndsAndNearTheTop() {
        val provider=ScrubPosition(20)
        fun position(x:Int,y:Int,w:Int=150)=provider.calculatePosition(IntRect(x,y,x+16,y+16),
            IntSize(320,640),LayoutDirection.Ltr,IntSize(w,40))
        assertEquals(IntOffset(0,240),position(0,300))
        assertEquals(IntOffset(170,240),position(304,300))
        assertEquals(IntOffset(85,42),position(152,6))
        assertEquals(IntOffset(0,240),position(150,300,400))
    }

    @Test fun unusuallyShortWindowsScrollAndTabletsCapViewportHeight() {
        for(mode in PreviewMode.entries) {
            assertEquals(284.dp,previewFrameHeight(100.dp,mode,120.dp,74.dp,true))
            assertTrue(previewFrameHeight(1400.dp,mode,120.dp,74.dp,true)<=510.dp)
        }
    }
}
