// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class MeshInspectorTest {
    private fun repeated(): Mesh {
        val file = File.createTempFile("instances", ".3mf")
        try {
            ZipOutputStream(file.outputStream()).use {
                it.putNextEntry(ZipEntry("3D/3dmodel.model"))
                it.write("""<model unit="centimeter">
                    <object id="1" name="Panel"><mesh><vertices>
                     <vertex x="0" y="0" z="0"/><vertex x="2" y="0" z="0"/><vertex x="0" y="1" z="0"/>
                    </vertices><triangles>
                     <triangle v1="0" v2="0" v3="0"/><triangle v1="0" v2="1" v3="2"/>
                    </triangles></mesh></object>
                    <object id="2"><components>
                     <component objectid="1" transform="0 1 0 -1 0 0 0 0 1 1 0 0"/>
                    </components></object>
                    <build><item objectid="2"/><item objectid="2" transform="1 0 0 0 1 0 0 0 1 0 0 4"/></build>
                    </model>""".toByteArray())
            }
            return readDocument(file,file.name).preview as Mesh
        } finally { file.delete() }
    }

    @Test fun repeatedObjectsKeepSeparateTransformedBounds() {
        val model = repeated()
        assertEquals(2,model.parts)
        assertEquals(listOf(0,1),model.instances.map { it.firstFace })
        assertEquals(2,model.faces)
        val upper = model.instances[1]
        assertEquals("1",upper.objectId)
        assertEquals("Panel",upper.name)
        assertEquals(1,upper.faces)
        assertArrayEquals(floatArrayOf(0f,0f,40f),upper.bounds.low,.001f)
        assertArrayEquals(floatArrayOf(10f,20f,40f),upper.bounds.high,.001f)
        assertEquals(5.0,upper.bounds.center(0),.001)
        assertEquals(0.0,model.instances.first().bounds.center(2),.001)
    }

    @Test fun referencePlaneDoesNotChangeDimensionsOrInterceptPicks() {
        val mesh=repeated()
        assertArrayEquals(floatArrayOf(0f,0f,0f),mesh.bounds.low,.001f)
        assertArrayEquals(floatArrayOf(10f,20f,40f),mesh.bounds.high,.001f)
        val data=mesh.glb.duplicate().order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val binaryStart=28+data.getInt(12)
        assertTrue(data.limit()-binaryStart>mesh.faces*3*(28+4))
        // Through the center grid line, beyond the object's X bounds.
        assertEquals(-1,mesh.pick(floatArrayOf(13f,50f,-10f),floatArrayOf(0f,-1f,0f)))
    }

    @Test fun nearestVisibleTriangleWinsFromEitherSide() {
        val mesh = repeated()
        fun hit(y: Float, dy: Float) = mesh.pick(floatArrayOf(8f,y,-2f),floatArrayOf(0f,dy,0f))
        assertEquals(1,hit(50f,-1f))
        assertEquals(0,hit(-10f,1f))
        assertEquals(0,hit(20f,-1f))
        assertEquals(-1,hit(50f,1f))
        assertEquals(-1,mesh.pick(floatArrayOf(1f,50f,-15f),floatArrayOf(0f,-1f,0f)))
        assertEquals(-1,mesh.pick(floatArrayOf(8f,50f,-2f),floatArrayOf(1f,0f,0f)))
        assertEquals(0,mesh.glb.position())
    }

    @Test fun namesColorsAndFaceRangesMatchAssembly() {
        val name = "colored-instances.3mf"
        val mesh = readDocument(File("src/test/resources",name),name).preview as Mesh
        assertEquals("红色外壳",mesh.instances.first().name)
        assertEquals(0xEE483D,mesh.instances.first().color)
        assertNull(mesh.instances.last().color)
        assertEquals(mesh.faces,mesh.instances.sumOf { it.faces })
        mesh.instances.zipWithNext().forEach { (a,b) -> assertEquals(a.firstFace+a.faces,b.firstFace) }
    }

    @Test fun stlRetainsWholeMeshMeasurements() {
        val name = "twisted-vase.stl"
        val mesh = readDocument(File("src/test/resources",name),name).preview as Mesh
        val only = mesh.instances.single()
        assertTrue(only.objectId.isEmpty())
        assertEquals(mesh.faces,only.faces)
        assertArrayEquals(mesh.bounds.high,only.bounds.high,0f)
    }
}
