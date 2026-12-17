// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class BenchSurfaceTest {
    @Test fun indexedModelSupportsInspectionAndThumbnails() {
        val model=File("src/main/assets/$BENCH_ASSET").inputStream().use(::detailedBenchy)
        assertEquals(ModelSource.Detailed,model.source)
        val mesh=model.mesh
        assertEquals(313326,mesh.faces)
        assertEquals(0,mesh.glb.position())
        assertTrue(mesh.glb.remaining()<11_000_000)
        assertEquals(0,mesh.pick(floatArrayOf(0f,100f,0f),floatArrayOf(0f,-1f,0f)))
        assertEquals(-1,mesh.pick(floatArrayOf(40f,100f,0f),floatArrayOf(0f,-1f,0f)))
        assertTrue(mesh.thumbnailPixels().count { it!=0 }>5000)
        assertEquals(0,mesh.glb.position())
    }

    @Test fun matchesOnlyTheBundledSlice() {
        val trace=File("src/main/assets/3dbenchy-preview.gcode").inputStream().use(::readTrace)
        assertTrue(trace.matchesBenchSurface())
        assertFalse(Document("3DBenchy",trace).builtIn)
        assertTrue(Document("3DBenchy",trace,builtIn=true).builtIn)
    }

    @Test fun packedShellKeepsPrintCoordinatesNormalsAndIndices() {
        val data=ByteBuffer.wrap(File("src/main/assets/3dbenchy-surface.bin").readBytes())
            .order(ByteOrder.LITTLE_ENDIAN)
        fun unsignedShort()=data.short.toInt() and 65535
        assertEquals(4578912,data.remaining())
        assertEquals("LTS1",String(ByteArray(4).also { data.get(it) },Charsets.US_ASCII))
        var faces=0
        var vertices=0
        val low=IntArray(3) { Int.MAX_VALUE }
        val high=IntArray(3)
        repeat(40) {
            val points=data.int
            val count=data.int
            assertTrue(points in 1..65535 && count>0 && count%3==0)
            vertices+=points
            faces+=count/3
            repeat(points) {
                repeat(3) { axis ->
                    val v=unsignedShort()
                    low[axis]=minOf(low[axis],v)
                    high[axis]=maxOf(high[axis],v)
                }
                var lengthSquared=0.0
                repeat(3) {
                    val n=data.short/32767.0
                    lengthSquared+=n*n
                }
                assertEquals(1.0,lengthSquared,.0001)
            }
            repeat(count) { assertTrue(unsignedShort()<points) }
        }
        assertFalse(data.hasRemaining())
        assertEquals(224886,vertices)
        assertEquals(313326,faces)
        assertArrayEquals(intArrayOf(2000,2498,0),low)
        assertArrayEquals(intArrayOf(62000,33502,48000),high)
    }
}
