// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import org.junit.Assert.*
import org.junit.Test
import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PreviewTest {
    private fun sample(name: String, plate: Int = 0): Document {
        val file = File("src/test/resources", name)
        return readDocument(file,name,plate)
    }
    private fun report(file: File): Preview {
        val start = System.nanoTime()
        val p = readDocument(file,file.name).preview
        val ms = (System.nanoTime()-start)/1000000
        when(p) {
            is Trace -> println("${file.name} ${p.heights.size} layers ${p.count} segments ${p.heights.take(3)}..${p.heights.last()} in $ms ms")
            is Mesh -> println("${file.name} ${p.parts} parts ${p.faces} faces ${(0..2).map { p.bounds.span(it) }} in $ms ms")
        }
        return p
    }
    @Test fun benchy() {
        val t = report(File("src/main/assets/3dbenchy-preview.gcode")) as Trace
        assertEquals(172,t.heights.size)
        assertEquals(172,t.printLayerCount)
        assertEquals(.2f,t.heights.first(),.001f)
        assertTrue(t.count>30000)
        assertTrue(t.bytes.isDirect)
        assertEquals(t.count*24,t.bytes.remaining())
    }
    @Test fun sliced() {
        val d = sample("two-plates.gcode.3mf")
        assertEquals(2,d.plates.size)
        val t = sample(d.name,1).preview as Trace
        assertEquals(listOf(.2f,.4f),t.heights)
        assertEquals(7,t.count)
        assertEquals("MK4S",t.info["printer_model"])
        assertEquals(3,(sample("classified-paths.gcode").preview as Trace).heights.size)
    }
    @Test fun platePlaybackRestoresPausedOnFreshGeometry() {
        val name="two-plates.gcode.3mf"
        for(animation in listOf(false,true)) {
            val original=sample(name,1).preview as Trace
            val player=PathPlayer(original,animation=animation)
            if(!animation) player.switchRange()
            player.speed=2f
            player.seek(.43f)
            player.playPause()
            assertNotNull(player.cursor)
            val data=with(PathPlayer.saver(original,animation)) {
                with(androidx.compose.runtime.saveable.SaverScope { true }) { requireNotNull(save(player)) }
            }
            val fresh=sample(name,1).preview as Trace
            val restored=requireNotNull(PathPlayer.saver(fresh,animation).restore(data))
            assertSame(fresh,restored.trace)
            assertEquals(player.cursor,restored.cursor)
            assertEquals(player.layerOnly,restored.layerOnly)
            assertEquals(player.single,restored.single)
            assertEquals(player.speed,restored.speed,0f)
            assertFalse(restored.playing)
        }
    }
    @Test fun pathCountsAndLayerBoundaries() {
        val t = sample("classified-paths.gcode").preview as Trace
        assertEquals(t.count,t.pathCounts.sum())
        assertEquals(8,t.pathCounts[0])
        assertEquals(0,t.layerStart(0))
        assertEquals(12,t.layerSize(0))
        assertEquals(12,t.layerStart(1))
        assertEquals(t.count,t.heights.indices.sumOf { t.layerSize(it) })
        assertFalse(t.canHide(t.present))
        assertTrue(t.canHide(t.present xor 1))
        val wall = readTrace("M83\nG0 X1 Y1 Z0.2\n;TYPE:Overhang wall\nG1 X2 E1".byteInputStream())
        assertEquals(1,wall.pathCounts[0])
        assertFalse(wall.canHide(1))
    }
    @Test fun relativeAndReset() {
        val t = readTrace("G90\nM82\nG0 X1 Y1 Z.2\nG1 X3 E1\nG92 E0\nG1 E-1\nG1 X9 E0\nG91\nG1 Y4 E1".byteInputStream())
        assertEquals(2,t.count)
        assertEquals(5f,t.bytes.getFloat(36),.001f)
    }
    @Test fun purgeLineDoesNotCreateAnExtraLayer() {
        val t = readTrace("""G90
            M83
            ;LAYER_CHANGE
            ; PURGE LINE
            G0 X0 Y255 Z.25
            G1 X50 E3
            ; AFTER_LAYER_CHANGE 0
            G0 X10 Y10 Z.20
            G1 X25 E1
        """.byteInputStream())
        assertEquals(listOf(.2f),t.heights)
        assertEquals(1,t.count)
        assertEquals(10f,t.bounds.high[1],.001f)
    }
    @Test fun models() {
        val a = sample("unsliced-model.3mf").preview as Mesh
        assertEquals(2,a.parts)
        assertEquals(5f,a.bounds.low[0],.001f)
        assertEquals(7f,a.bounds.low[1],.001f)
        assertEquals(40f,a.bounds.span(0),.001f)
        val b = sample("colored-instances.3mf").preview as Mesh
        assertTrue(b.parts>=2)
        assertEquals(0x46546c67,b.glb.order(ByteOrder.LITTLE_ENDIAN).getInt(0))
        assertEquals(2432,(sample("twisted-vase.stl").preview as Mesh).faces)
    }
    @Test fun invalidInputs() {
        assertThrows(IllegalArgumentException::class.java) { readTrace("G0 X2".byteInputStream()) }
        assertThrows(IllegalArgumentException::class.java) { ByteArray(9).inputStream().copyBounded(java.io.ByteArrayOutputStream(),8) }
        val tmp = File.createTempFile("cycle",".3mf")
        try {
            ZipOutputStream(tmp.outputStream()).use {
                it.putNextEntry(ZipEntry("3D/3dmodel.model"))
                it.write("""<model><object id="1"><component objectid="1"/></object><item objectid="1"/></model>""".toByteArray())
            }
            assertThrows(IllegalArgumentException::class.java) { readDocument(tmp,tmp.name) }
        } finally { tmp.delete() }
    }
    @Test fun localLargeSamples() {
        val dir = System.getenv("LAYERTRACE_SAMPLES").orEmpty()
        assumeTrue(dir.isNotBlank())
        val t = report(File(dir).listFiles()!!.first { "Top_plate" in it.name }) as Trace
        assertEquals(661,t.heights.size)
        assertEquals(457244,t.count)
        assertEquals(.2f,t.heights.first(),.001f)
        val m = report(File(dir,"Organizer_drawers.3mf")) as Mesh
        assertEquals(4,m.parts)
        assertTrue(m.faces>5000)
    }
}
