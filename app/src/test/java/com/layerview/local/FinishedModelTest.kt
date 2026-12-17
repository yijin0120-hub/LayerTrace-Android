// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class FinishedModelTest {
    @Test fun modelControlsKeepPanAndOrbitIndependent() {
        val pose=ModelPose()
        pose.transform(.2f,-.1f,1f,false)
        val yaw=pose.yaw
        assertNotEquals(-24f,yaw)
        assertEquals(0f,pose.panX,0f)
        pose.panning=true
        pose.transform(.2f,.25f,1f,false)
        assertEquals(.2f,pose.panX,.0001f)
        assertEquals(yaw,pose.yaw,0f)
        pose.transform(0f,0f,30f,true)
        assertEquals(12f,pose.zoom,0f)
        pose.transform(0f,0f,.001f,true)
        assertEquals(.35f,pose.zoom,0f)
        pose.reset()
        assertEquals(0f,pose.panY,0f)
        assertEquals(1f,pose.zoom,0f)
    }

    private fun parse(gcode: String) = readTrace(gcode.trimIndent().byteInputStream())

    private val ring = """
        G90
        M83
        ;outer_wall_line_width = 0.4
        ;TYPE:Skirt
        G0 X-20 Y-20 Z.2
        G1 X50 E1
        ;TYPE:Outer wall
        G0 X0 Y0
        G1 X20 E1
        G1 Y20 E1
        G1 X0 E1
        G1 Y0 E1
        G0 X5 Y5
        G1 X15 E1
        G1 Y15 E1
        G1 X5 E1
        G1 Y5 E1
    """

    private fun top(mesh: Mesh,x: Float,y: Float) =
        mesh.pick(floatArrayOf(x,200f,-y),floatArrayOf(0f,-1f,0f))

    @Test fun simplifiedSampleHasValidGeometry() {
        val result = File("src/main/assets/3dbenchy-model.bin").inputStream().use(::benchyModel)
        assertEquals(ModelSource.Demo,result.source)
        assertTrue(result.mesh.faces in 40000..41000)
        assertEquals(60f,result.mesh.bounds.span(0),.5f)
        assertEquals(48f,result.mesh.bounds.span(2),1f)
    }

    @Test fun nestedContoursKeepTheirHoleAndIgnoreTheSkirt() {
        val t=parse(ring)
        val result=reconstruct(t)
        val m=result.mesh
        assertEquals(ModelSource.Contours,result.source)
        assertEquals(20.4f,m.bounds.span(0),.25f)
        assertEquals(.2f,m.bounds.span(2),.01f)
        assertEquals(-1,top(m,10f,10f))
        assertEquals(0,top(m,3f,10f))
        assertEquals(-1,top(m,-5f,-20f))
        assertEquals(0,t.bytes.position())
        assertTrue(t.bounds.span(0)>60)
    }

    @Test fun openLinesRemainSeparateAndBridgesRemainVisible() {
        val t=parse("""
            M83
            ;TYPE:Bridge
            G0 X0 Y0 Z.25
            G1 X10 E1
            G0 Y5
            G1 X0 E1
            ;TYPE:Support
            G0 X-10 Y-10
            G1 X15 E1
        """)
        val m=reconstruct(t)
        assertEquals(ModelSource.Paths,m.source)
        assertEquals(0,top(m.mesh,4f,0f))
        assertEquals(-1,top(m.mesh,4f,2.5f))
        assertEquals(0,top(m.mesh,4f,5f))
        assertTrue(m.mesh.bounds.span(0)<11f)
    }

    @Test fun reconstructedCurvesHaveSharedVerticesAndUnitNormals() {
        val trace=File("src/main/assets/wave-lamp.gcode").inputStream().use(::readTrace)
        val mesh=reconstruct(trace).mesh
        val data=mesh.glb.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val start=28+data.getInt(12)
        val indices=data.limit()-mesh.faces*12
        val count=(indices-start)/28
        assertTrue(count in 1..mesh.faces)
        for(i in indices until data.limit() step 4) assertTrue(data.getInt(i) in 0 until count)
        for(i in start until indices step 28) {
            val x=data.getFloat(i+12); val y=data.getFloat(i+16); val z=data.getFloat(i+20)
            assertEquals(1f,x*x+y*y+z*z,.0001f)
        }
        val compact=reconstruct(trace,detailed=false).mesh
        assertTrue(compact.faces<=150000)
        assertTrue(mesh.faces>compact.faces)
        for(k in 0..2) assertEquals(compact.bounds.span(k),mesh.bounds.span(k),.001f)
    }

    @Test fun supportOnlyIsStillAViewableTrace() {
        val t=parse("M83\n;TYPE:Support\nG0 X0 Y0 Z.2\nG1 X10 E1")
        assertEquals(R.string.solid_unavailable,assertThrows(PreviewException::class.java) {reconstruct(t)}.reason)
        assertEquals(1,t.count)
    }

    @Test fun multiPlateSlicesReconstructIndependently() {
        val file=File("src/test/resources/two-plates.gcode.3mf")
        val a=readDocument(file,file.name)
        val b=readDocument(file,file.name,1)
        assertNull(ZipFile(file).use {embeddedModel(a,it)})
        val first=reconstruct(a.preview as Trace)
        val second=reconstruct(b.preview as Trace)
        assertTrue(first.mesh.bounds.span(0)>70)
        assertEquals(.6f,first.mesh.bounds.span(2),.001f)
        assertTrue(second.mesh.bounds.span(0)<22)
        assertEquals(.4f,second.mesh.bounds.span(2),.05f)
    }

    @Test fun embeddedGeometryMustMatchAllThreeDimensions() {
        val file=File.createTempFile("slice",".3mf")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("plate_1.gcode"))
                zip.write(ring.trimIndent().toByteArray())
                zip.putNextEntry(ZipEntry("3D/3dmodel.model"))
                zip.write("""<model><object id="1"><mesh><vertices>
                    <vertex x="0" y="0" z="0"/><vertex x="20" y="0" z="0"/>
                    <vertex x="0" y="20" z=".2"/></vertices><triangles>
                    <triangle v1="0" v2="1" v3="2"/></triangles></mesh></object><item objectid="1"/></model>""".toByteArray())
            }
            val doc=readDocument(file,file.name)
            ZipFile(file).use { zip ->
                assertEquals(ModelSource.Embedded,embeddedModel(doc,zip)?.source)
                assertNull(embeddedModel(doc.copy(plates=listOf("one","two")),zip))
                assertNull(embeddedModel(doc.copy(preview=parse(ring.replace("X20","X40"))),zip))
                assertNull(embeddedModel(doc.copy(preview=parse(ring+"\nG0 Z4\nG1 X12 E1")),zip))
            }
        } finally { file.delete() }
    }

    @Test fun largeSliceIsBoundedAndUsesCompletePlate() {
        val dir=System.getenv("LAYERTRACE_SAMPLES").orEmpty()
        assumeTrue(dir.isNotBlank())
        val t=File(dir).listFiles()!!.first { "Top_plate" in it.name }.inputStream().use(::readTrace)
        val start=System.nanoTime()
        val result=reconstruct(t)
        val m=result.mesh
        println("Top_plate: ${result.source} ${m.faces} faces, ${(0..2).map { m.bounds.span(it) }}, ${(System.nanoTime()-start)/1000000} ms")
        assertTrue(m.faces in 100..480000)
        assertEquals(ModelSource.Contours,result.source)
        assertTrue(m.bounds.span(2)>82f)
        assertEquals(0x46546c67,m.glb.duplicate().order(ByteOrder.LITTLE_ENDIAN).getInt(0))
        assertEquals(0,t.bytes.position())
    }
}
