// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import org.junit.Assert.*
import org.junit.Test

class ImportFilterTest {
    @Test fun eachEntryPointRestrictsItsList() {
        for((kind,names) in mapOf(
            Import.Any to listOf("gcode","gco","3mf","stl"),
            Import.Model to listOf("3mf","stl"),
            Import.Favorite to listOf("3mf","stl"),
            Import.Code to listOf("gcode","gco"),
            Import.Compare to listOf("gcode","gco","3mf")
        )) {
            assertEquals(names.toSet(),kind.extensions)
            names.forEach { assertTrue(kind.accepts("模型.03."+it.uppercase())) }
            listOf("archive.3mf.zip","model.stl.bak","a.pdf","movie.mp4","gcode","empty.","other.bin","profile.xml")
                .forEach { assertFalse(kind.accepts(it)) }
            val types=kind.mimeTypes().toSet()
            assertTrue(types.isNotEmpty())
            assertTrue(types.none { '*' in it || it=="text/plain" || it=="application/zip" })
            assertTrue("application/octet-stream" in types)
            assertFalse(kind.accepts("firmware.bin"))
            assertEquals("stl" in names,"application/vnd.ms-pki.stl" in types)
            for ((mime,extension) in printTypes) assertEquals(extension in names,mime in types)
        }
    }

    @Test fun pickerUsesOnlyTheSystemMappingsForRequestedExtensions() {
        val aliases=mapOf("gcode" to "text/plain","3mf" to "application/zip","gco" to "*/*","stl" to "model/custom")
        val code=Import.Code.mimeTypes(aliases::get).toSet()
        assertTrue("text/plain" in code)
        assertFalse("application/zip" in code)
        assertFalse("model/custom" in code)
        assertFalse("*/*" in code)
        val model=Import.Model.mimeTypes(aliases::get).toSet()
        assertTrue("application/zip" in model)
        assertTrue("model/custom" in model)
        assertFalse("text/plain" in model)
        assertTrue(Import.Compare.mimeTypes(aliases::get).toSet().containsAll(listOf("text/plain","application/zip")))
        assertFalse(Import.Any.accepts("notes.txt"))
        assertFalse(Import.Model.accepts("unrelated.zip"))
    }

    @Test fun honorFallbacksStayScopedAndDoNotMakeGenericFilesValid() {
        val mapped=mapOf("stl" to "model/stl","3mf" to "model/3mf","gcode" to "text/x-gcode","gco" to "text/x-gco")
        assertFalse("application/octet-stream" in Import.Model.mimeTypes(mapped::get))
        val codes=Import.Code.mimeTypes(mapped::get,honor=true)
        assertTrue("application/octet-stream" in codes && "text/plain" in codes)
        assertFalse("application/zip" in codes)
        val models=Import.Model.mimeTypes(mapped::get,honor=true)
        assertTrue("application/octet-stream" in models && "application/zip" in models)
        assertFalse("text/plain" in models)
        assertFalse(Import.Model.accepts("backup.zip"))
        assertFalse(Import.Code.accepts("notes.txt"))
    }

    @Test fun comparisonAndFilePickerUseTheSameExtensions() {
        for (name in listOf("A.GCO","test.3MF","p.gcode","model.stl","a.pdf"))
            assertEquals(isSliceName(name),Import.Compare.accepts(name))
    }

    @Test fun toolpathZoomPanAndUndersideKeepTheSameCameraInComparison() {
        val pose=PathPose(false)
        val size=androidx.compose.ui.unit.IntSize(1000,500)
        pose.transform(0f,-200f,1f,false,size)
        assertTrue(pose.pitch<0)
        val pitch=pose.pitch
        pose.transform(150f,50f,1f,true,size)
        assertEquals(.15f,pose.panX,.0001f)
        assertEquals(.1f,pose.panY,.0001f)
        assertEquals(pitch,pose.pitch,0.0)
        pose.scaleBy(50f)
        assertEquals(24f,pose.zoom,0f)
        pose.scaleBy(.0001f)
        assertEquals(.35f,pose.zoom,0f)
        pose.changeView(0)
        pose.transform(0f,100f,1f,false,size)
        assertEquals(.2f,pose.panY,.0001f)
        assertEquals(Math.PI/2,pose.pitch,0.0)
    }

    @Test fun panAndPinchDoNotRotateTheModel() {
        val pose=ModelPose()
        pose.transform(.15f,.20f,1f,true)
        assertEquals(-24f,pose.yaw,0f)
        assertEquals(32f,pose.pitch,0f)
        assertEquals(.15f,pose.panX,0f)
        assertEquals(.20f,pose.panY,0f)
        pose.transform(0f,0f,2f,true)
        assertEquals(2f,pose.zoom,0f)
        pose.transform(.1f,.1f,1f,false)
        assertNotEquals(-24f,pose.yaw)
        assertEquals(.30f,pose.panX,.0001f)
        pose.reset()
        assertEquals(0f,pose.panX,0f)
    }
}
